package com.bus.test;

import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.SeatDTO;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.service.BookingExchangeService;
import com.bus.server.service.CustomerService;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Kiểm thử toàn diện 10 kịch bản CHỐNG TRÙNG VÉ & RACE CONDITION
 * chạy đa luồng thực tế trực tiếp trên XAMPP MySQL.
 *
 * Tất cả dữ liệu tạm sinh ra đều được dọn dẹp sạch sẽ sau khi hoàn tất.
 */
public class ConcurrencyBookingTest {

    private static final CustomerService customerService = new CustomerService();
    private static final BookingExchangeService exchangeService = new BookingExchangeService();
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        System.out.println("=========================================================================");
        System.out.println("  KIỂM THỬ 10 KỊCH BẢN CHỐNG TRÙNG VÉ — Vé xe nhanh (VÉ XE NHANH)  ");
        System.out.println("=========================================================================");

        long tripA = 4L; // HCM -> Nha Trang (34 ghế trống)
        long tripB = 5L; // HN -> HCM (34 ghế trống)
        List<SeatDTO> seatsA = customerService.getSeatMap(tripA);
        List<SeatDTO> seatsB = customerService.getSeatMap(tripB);
        if (seatsA.size() < 6 || seatsB.size() < 2) {
            throw new IllegalStateException("Chuyến xe test không đủ ghế trống!");
        }

        // Helper dọn dẹp ghế test về AVAILABLE sau từng test
        long s1 = findFreeSeat(tripA, 0);
        long s2 = findFreeSeat(tripA, 1);
        long s3 = findFreeSeat(tripA, 2);
        long s4 = findFreeSeat(tripA, 3);
        long s5 = findFreeSeat(tripA, 4);
        long s6 = findFreeSeat(tripA, 5);
        long sOtherTrip = findFreeSeat(tripB, 0);

        List<Long> createdBookingIds = Collections.synchronizedList(new ArrayList<>());

        try {
            // ── TC1: 2 người cùng đặt 1 ghế đồng thời ───────────────────────
            {
                ExecutorService pool = Executors.newFixedThreadPool(2);
                CountDownLatch start = new CountDownLatch(1);
                AtomicInteger ok = new AtomicInteger(), err = new AtomicInteger();
                Future<?> f1 = pool.submit(() -> {
                    await(start);
                    try { createdBookingIds.add(customerService.createBooking(1L, tripA, List.of(s1)).getBookingId()); ok.incrementAndGet(); }
                    catch (Exception e) { err.incrementAndGet(); }
                });
                Future<?> f2 = pool.submit(() -> {
                    await(start);
                    try { createdBookingIds.add(customerService.createBooking(2L, tripA, List.of(s1)).getBookingId()); ok.incrementAndGet(); }
                    catch (Exception e) { err.incrementAndGet(); }
                });
                start.countDown();
                f1.get(); f2.get(); pool.shutdown();
                check("TC1: 2 người đặt cùng 1 ghế đồng thời", ok.get() == 1 && err.get() == 1 && countActiveSeatBookings(tripA, s1) == 1,
                        "ok=" + ok.get() + ", rejected=" + err.get() + ", dbActive=" + countActiveSeatBookings(tripA, s1));
            }

            // ── TC2: 50 Client cùng đặt 1 ghế đồng thời ─────────────────────
            {
                int n = 50;
                ExecutorService pool = Executors.newFixedThreadPool(25);
                CountDownLatch start = new CountDownLatch(1);
                AtomicInteger ok = new AtomicInteger(), err = new AtomicInteger();
                List<Future<?>> futures = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    long cid = (i % 2 == 0) ? 1L : 2L;
                    futures.add(pool.submit(() -> {
                        await(start);
                        try { createdBookingIds.add(customerService.createBooking(cid, tripA, List.of(s2)).getBookingId()); ok.incrementAndGet(); }
                        catch (Exception e) { err.incrementAndGet(); }
                    }));
                }
                start.countDown();
                for (Future<?> f : futures) f.get();
                pool.shutdown();
                check("TC2: 50 Client đặt cùng 1 ghế đồng thời", ok.get() == 1 && err.get() == (n - 1) && countActiveSeatBookings(tripA, s2) == 1,
                        "ok=" + ok.get() + ", rejected=" + err.get() + ", dbActive=" + countActiveSeatBookings(tripA, s2));
            }

            // ── TC3: 2 người đặt 2 ghế khác nhau cùng lúc ───────────────────
            {
                ExecutorService pool = Executors.newFixedThreadPool(2);
                CountDownLatch start = new CountDownLatch(1);
                AtomicInteger ok = new AtomicInteger();
                Future<?> f1 = pool.submit(() -> {
                    await(start);
                    try { createdBookingIds.add(customerService.createBooking(1L, tripA, List.of(s3)).getBookingId()); ok.incrementAndGet(); } catch (Exception ignored) {}
                });
                Future<?> f2 = pool.submit(() -> {
                    await(start);
                    try { createdBookingIds.add(customerService.createBooking(2L, tripA, List.of(s4)).getBookingId()); ok.incrementAndGet(); } catch (Exception ignored) {}
                });
                start.countDown(); f1.get(); f2.get(); pool.shutdown();
                check("TC3: 2 người đặt 2 ghế khác nhau cùng lúc", ok.get() == 2,
                        "ok=" + ok.get() + " (cả 2 đều thành công)");
            }

            // ── TC4: Double-click / Idempotency key lặp lại ─────────────────
            {
                String idemKey = "TEST-IDEM-" + UUID.randomUUID();
                BookingDTO b1 = customerService.createBooking(1L, tripA, List.of(s5), idemKey);
                BookingDTO b2 = customerService.createBooking(1L, tripA, List.of(s5), idemKey);
                BookingDTO b3 = customerService.createBooking(1L, tripA, List.of(s5), idemKey);
                createdBookingIds.add(b1.getBookingId());
                // Also test duplicate payment idempotency
                var p1 = customerService.createPayment(b1.getBookingId(), 1L);
                customerService.confirmPayment(b1.getBookingId(), p1.getTransactionCode());
                var p2 = customerService.createPayment(b1.getBookingId(), 1L);
                boolean sameId = b1.getBookingId() == b2.getBookingId() && b2.getBookingId() == b3.getBookingId();
                boolean onePayment = countPayments(b1.getBookingId()) == 1;
                check("TC4: Double-click / Idempotency Key chống tạo trùng vé & thanh toán",
                        sameId && onePayment && "SUCCESS".equals(p2.getStatus()),
                        "sameBookingId=" + sameId + ", paymentRows=" + countPayments(b1.getBookingId()));
            }

            // ── TC5: 2 Client cùng 1 tài khoản đặt cùng 1 ghế ───────────────
            {
                ExecutorService pool = Executors.newFixedThreadPool(2);
                CountDownLatch start = new CountDownLatch(1);
                AtomicInteger ok = new AtomicInteger(), err = new AtomicInteger();
                Future<?> f1 = pool.submit(() -> {
                    await(start);
                    try { createdBookingIds.add(customerService.createBooking(1L, tripA, List.of(s6)).getBookingId()); ok.incrementAndGet(); }
                    catch (Exception e) { err.incrementAndGet(); }
                });
                Future<?> f2 = pool.submit(() -> {
                    await(start);
                    try { createdBookingIds.add(customerService.createBooking(1L, tripA, List.of(s6)).getBookingId()); ok.incrementAndGet(); }
                    catch (Exception e) { err.incrementAndGet(); }
                });
                start.countDown(); f1.get(); f2.get(); pool.shutdown();
                check("TC5: Cùng 1 tài khoản trên 2 máy đặt cùng ghế", ok.get() == 1 && err.get() == 1,
                        "ok=" + ok.get() + ", rejected=" + err.get());
            }

            // ── TC6: Hủy vé xong người khác đặt lại thành công ──────────────
            {
                long firstBid = findBookingIdForSeat(tripA, s1);
                boolean cancelled = customerService.cancelBooking(firstBid, findOwnerOfBooking(firstBid));
                BookingDTO rebooked = customerService.createBooking(2L, tripA, List.of(s1));
                createdBookingIds.add(rebooked.getBookingId());
                check("TC6: Hủy vé -> mở lại ghế -> người khác đặt lại OK",
                        cancelled && rebooked.getBookingId() > 0 && countActiveSeatBookings(tripA, s1) == 1,
                        "cancelled=" + cancelled + ", newBooking=" + rebooked.getBookingCode());
            }

            // ── TC7: Giả lập Client mất mạng gửi lại Idempotency Key ────────
            {
                long rebookedId = findBookingIdForSeat(tripA, s6);
                String lostKey = "LOST-NET-" + UUID.randomUUID();
                resetSeatAndDeleteBooking(tripA, s6, rebookedId);
                BookingDTO serverCreated = customerService.createBooking(1L, tripA, List.of(s6), lostKey);
                createdBookingIds.add(serverCreated.getBookingId());
                // Client reconnects and looks up by idempotency key or retries
                BookingDTO lookedUp = customerService.findBookingByIdempotencyKey(lostKey);
                BookingDTO retried = customerService.createBooking(1L, tripA, List.of(s6), lostKey);
                check("TC7: Mất mạng giữa chừng -> tra cứu & retry không tạo trùng",
                        lookedUp != null && lookedUp.getBookingId() == serverCreated.getBookingId()
                                && retried.getBookingId() == serverCreated.getBookingId(),
                        "recoveredCode=" + (lookedUp != null ? lookedUp.getBookingCode() : "null"));
            }

            // ── TC8: Đặt và Hủy diễn ra đồng thời ───────────────────────────
            {
                long activeBid = findBookingIdForSeat(tripA, s3);
                long owner = findOwnerOfBooking(activeBid);
                ExecutorService pool = Executors.newFixedThreadPool(2);
                CountDownLatch start = new CountDownLatch(1);
                Future<Boolean> cancelF = pool.submit(() -> {
                    await(start);
                    try { return customerService.cancelBooking(activeBid, owner); } catch (Exception e) { return false; }
                });
                Future<Boolean> bookF = pool.submit(() -> {
                    await(start);
                    try { createdBookingIds.add(customerService.createBooking(2L, tripA, List.of(s3)).getBookingId()); return true; }
                    catch (Exception e) { return false; }
                });
                start.countDown();
                boolean cOk = cancelF.get();
                boolean bOk = bookF.get();
                pool.shutdown();
                int activeCount = countActiveSeatBookings(tripA, s3);
                check("TC8: Đặt và Hủy đồng thời giữ nhất quán DB (<= 1 vé active)",
                        activeCount <= 1 && cOk,
                        "cancelled=" + cOk + ", concurrentBook=" + bOk + ", activeDBRows=" + activeCount);
            }

            // ── TC9: Đặt cùng mã ghế nhưng khác chuyến ──────────────────────
            {
                BookingDTO bOther = customerService.createBooking(1L, tripB, List.of(sOtherTrip));
                createdBookingIds.add(bOther.getBookingId());
                check("TC9: Đặt ghế ở chuyến khác (Trip #5) cùng thời điểm",
                        bOther.getBookingId() > 0,
                        "tripB bookingCode=" + bOther.getBookingCode());
            }

            // ── TC10: Không cho đặt ghế đã BOOKED & không cho trả tiền vé CANCELLED ─
            {
                long bookedId = findBookingIdForSeat(tripA, s5);
                boolean blockedBook = false;
                try { customerService.createBooking(2L, tripA, List.of(s5)); }
                catch (Exception e) { blockedBook = true; }

                long cancelledId = findAnyCancelledBooking(createdBookingIds);
                boolean blockedPay = false;
                try { customerService.createPayment(cancelledId, findOwnerOfBooking(cancelledId)); }
                catch (Exception e) { blockedPay = true; }

                // Test opposite-order hold deadlock safety (A: [s3,s4], B: [s4,s3])
                boolean noDeadlock = true;
                try {
                    long testHold1 = findFreeSeat(tripB, 1);
                    long testHold2 = findFreeSeat(tripB, 2);
                    ExecutorService pool = Executors.newFixedThreadPool(2);
                    CountDownLatch start = new CountDownLatch(1);
                    Future<Boolean> h1 = pool.submit(() -> { await(start); return customerService.holdSeats(tripB, List.of(testHold1, testHold2), 1L); });
                    Future<Boolean> h2 = pool.submit(() -> { await(start); return customerService.holdSeats(tripB, List.of(testHold2, testHold1), 2L); });
                    start.countDown();
                    boolean r1 = h1.get(), r2 = h2.get();
                    pool.shutdown();
                    customerService.releaseSeats(tripB, List.of(testHold1, testHold2), r1 ? 1L : 2L);
                    noDeadlock = (r1 ^ r2); // exactly one wins, zero deadlock!
                } catch (Exception e) { noDeadlock = false; }

                check("TC10: Chặn đặt ghế đã bán + Chặn trả tiền vé hủy + Chống deadlock giữ ngược thứ tự",
                        blockedBook && blockedPay && noDeadlock,
                        "blockedBook=" + blockedBook + ", blockedPay=" + blockedPay + ", noDeadlock=" + noDeadlock);
            }

        } finally {
            // Dọn sạch dữ liệu test trả lại trạng thái nguyên bản cho DB
            cleanupTestBookings(createdBookingIds);
        }

        System.out.println("=========================================================================");
        System.out.println("  KẾT QUẢ: " + passed + " PASS / " + failed + " FAIL");
        System.out.println("=========================================================================");
        if (failed > 0) System.exit(1);
    }

    private static void await(CountDownLatch l) { try { l.await(); } catch (InterruptedException ignored) {} }

    private static void check(String name, boolean ok, String detail) {
        if (ok) { passed++; System.out.println("  [PASS] " + name + " -> " + detail); }
        else    { failed++; System.err.println("  [FAIL] " + name + " -> " + detail); }
    }

    private static long findFreeSeat(long tripId, int skip) {
        int seen = 0;
        for (SeatDTO s : customerService.getSeatMap(tripId)) {
            if ("AVAILABLE".equals(s.getStatus().name())) {
                if (seen == skip) return s.getSeatId();
                seen++;
            }
        }
        throw new IllegalStateException("Không đủ ghế AVAILABLE trên chuyến " + tripId);
    }

    private static int countActiveSeatBookings(long tripId, long seatId) throws Exception {
        String sql = "SELECT COUNT(*) FROM booking_details bd JOIN bookings b ON bd.booking_id = b.booking_id " +
                "WHERE b.trip_id = ? AND bd.seat_id = ? AND b.status IN ('PENDING','CONFIRMED') AND bd.status != 'CANCELLED'";
        try (Connection c = DatabaseConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, tripId); ps.setLong(2, seatId);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : 0; }
        }
    }

    private static int countPayments(long bookingId) throws Exception {
        try (Connection c = DatabaseConnection.getConnection(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM payments WHERE booking_id = ?")) {
            ps.setLong(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : 0; }
        }
    }

    private static long findBookingIdForSeat(long tripId, long seatId) throws Exception {
        String sql = "SELECT b.booking_id FROM booking_details bd JOIN bookings b ON bd.booking_id = b.booking_id " +
                "WHERE b.trip_id = ? AND bd.seat_id = ? AND b.status IN ('PENDING','CONFIRMED') ORDER BY b.booking_id DESC LIMIT 1";
        try (Connection c = DatabaseConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, tripId); ps.setLong(2, seatId);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return rs.getLong(1); }
        }
        return -1;
    }

    private static long findOwnerOfBooking(long bookingId) throws Exception {
        try (Connection c = DatabaseConnection.getConnection(); PreparedStatement ps = c.prepareStatement("SELECT customer_id FROM bookings WHERE booking_id = ?")) {
            ps.setLong(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return rs.getLong(1); }
        }
        return -1;
    }

    private static long findAnyCancelledBooking(List<Long> ids) throws Exception {
        for (Long id : ids) {
            try (Connection c = DatabaseConnection.getConnection(); PreparedStatement ps = c.prepareStatement("SELECT status FROM bookings WHERE booking_id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) { if (rs.next() && "CANCELLED".equals(rs.getString(1))) return id; }
            }
        }
        return -1;
    }

    private static void resetSeatAndDeleteBooking(long tripId, long seatId, long bookingId) throws Exception {
        try (Connection c = DatabaseConnection.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("UPDATE trip_seat_status SET status='AVAILABLE', hold_customer_id=NULL, hold_expires_at=NULL, booking_detail_id=NULL WHERE trip_id=? AND seat_id=?")) {
                ps.setLong(1, tripId); ps.setLong(2, seatId); ps.executeUpdate();
            }
            if (bookingId > 0) {
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM boarding_records WHERE booking_detail_id IN (SELECT detail_id FROM booking_details WHERE booking_id=?)")) {
                    ps.setLong(1, bookingId); ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM payments WHERE booking_id=?")) { ps.setLong(1, bookingId); ps.executeUpdate(); }
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM bookings WHERE booking_id=?")) { ps.setLong(1, bookingId); ps.executeUpdate(); }
            }
        }
    }

    private static void cleanupTestBookings(List<Long> ids) {
        try (Connection c = DatabaseConnection.getConnection()) {
            for (Long id : new HashSet<>(ids)) {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE trip_seat_status SET status='AVAILABLE', hold_customer_id=NULL, hold_expires_at=NULL, booking_detail_id=NULL " +
                        "WHERE booking_detail_id IN (SELECT detail_id FROM booking_details WHERE booking_id=?)")) {
                    ps.setLong(1, id); ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM boarding_records WHERE booking_detail_id IN (SELECT detail_id FROM booking_details WHERE booking_id=?)")) {
                    ps.setLong(1, id); ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM payments WHERE booking_id=?")) { ps.setLong(1, id); ps.executeUpdate(); }
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM bookings WHERE booking_id=?")) { ps.setLong(1, id); ps.executeUpdate(); }
            }
        } catch (Exception e) {
            System.err.println("[Cleanup] " + e.getMessage());
        }
    }
}
