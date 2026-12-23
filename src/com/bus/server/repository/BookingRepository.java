package com.bus.server.repository;

import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.BookingDetailDTO;
import com.bus.common.enums.BookingStatus;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.rmi.sync.RmiSyncClient;
import shared.SyncPayload;

import java.math.BigDecimal;
import java.sql.*;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class BookingRepository {

    public BookingDTO createBooking(long customerId, long tripId, List<Long> seatIds) throws Exception {
        return createBooking(customerId, tripId, seatIds, null);
    }

    public BookingDTO findByBookingCode(String code) {
        if (code == null || code.isBlank()) return null;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT booking_id FROM bookings WHERE booking_code = ?")) {
            ps.setString(1, code.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return findById(rs.getLong("booking_id"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public BookingDTO findByIdempotencyKey(String key) {
        if (key == null || key.isBlank()) return null;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT booking_id FROM bookings WHERE idempotency_key = ?")) {
            ps.setString(1, key.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return findById(rs.getLong("booking_id"));
            }
        } catch (SQLException ignored) {}
        return null;
    }

    public BookingDTO createBooking(long customerId, long tripId, List<Long> seatIds, String idempotencyKey) throws Exception {
        if (seatIds == null || seatIds.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất 1 ghế!");
        }
        // Chống gửi trùng ghế & sắp xếp tăng dần để loại bỏ deadlock khi đặt nhiều ghế ngược thứ tự
        List<Long> sortedSeatIds = new ArrayList<>(new java.util.TreeSet<>(seatIds));
        String cleanKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey.trim() : null;

        // Idempotency fast-path: nếu key đã xử lý trước đó (double-click hoặc retry sau mất mạng) -> trả lại đơn cũ
        if (cleanKey != null) {
            BookingDTO existing = findByIdempotencyKey(cleanKey);
            if (existing != null) return existing;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            conn.setAutoCommit(false);
            try {
                // 1. Khóa và lấy giá vé của chuyến
                BigDecimal ticketPrice = BigDecimal.ZERO;
                String tripSql = "SELECT ticket_price FROM trips WHERE trip_id = ? AND status != 'CANCELLED' FOR UPDATE";
                try (PreparedStatement ps = conn.prepareStatement(tripSql)) {
                    ps.setLong(1, tripId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new IllegalStateException("Chuyến xe không tồn tại hoặc đã bị hủy");
                        ticketPrice = rs.getBigDecimal("ticket_price");
                    }
                }

                // 2. PESSIMISTIC LOCK (SELECT ... FOR UPDATE) theo thứ tự seat_id tăng dần, dùng đồng hồ Database (NOW())
                for (Long seatId : sortedSeatIds) {
                    String checkSql = "SELECT status, hold_customer_id, booking_detail_id, " +
                            "(hold_expires_at IS NOT NULL AND hold_expires_at < NOW()) AS is_expired " +
                            "FROM trip_seat_status WHERE trip_id = ? AND seat_id = ? FOR UPDATE";
                    try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
                        ps.setLong(1, tripId);
                        ps.setLong(2, seatId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) throw new IllegalStateException("Ghế không hợp lệ trong chuyến xe này");
                            String st = rs.getString("status");
                            long hc = rs.getLong("hold_customer_id");
                            boolean isExpired = rs.getBoolean("is_expired");
                            long bdId = rs.getLong("booking_detail_id");
                            boolean noActiveBooking = rs.wasNull() || bdId <= 0;
                            boolean isAvailable = "AVAILABLE".equals(st);
                            boolean isExpiredHold = "HELD".equals(st) && isExpired;
                            // Chỉ cho phép chính chủ giữ ghế chuyển thành booking khi ghế CHƯA gắn vào booking nào khác!
                            boolean isMyUnbookedHold = "HELD".equals(st) && hc == customerId && noActiveBooking && !isExpired;
                            if (!isAvailable && !isExpiredHold && !isMyUnbookedHold) {
                                throw new IllegalStateException("Ghế đã có người giữ hoặc đặt! Vui lòng chọn ghế khác.");
                            }
                        }
                    }
                }

                // 3. Tính tổng tiền ở Server (không tin giá client gửi)
                BigDecimal totalAmount = ticketPrice.multiply(BigDecimal.valueOf(sortedSeatIds.size()));

                // Tạo mã đặt vé chống trùng tuyệt đối: VWN-yyyyMMdd-XXXXXXXX
                SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd");
                String suffix = java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
                String code = "VWN-" + sdf.format(new Date()) + "-" + suffix;

                // 4. Tạo booking PENDING kèm thời hạn giữ ghế 30 phút (1800 giây) & idempotency_key (UNIQUE constraint ở tầng MySQL)
                int holdSec = com.bus.common.protocol.ProtocolConstants.HOLD_TIMEOUT_SECONDS;
                String insertBookingSql = "INSERT INTO bookings (booking_code, customer_id, trip_id, total_amount, status, expires_at, idempotency_key) " +
                        "VALUES (?, ?, ?, ?, 'PENDING', DATE_ADD(NOW(), INTERVAL " + holdSec + " SECOND), ?)";
                long bookingId = 0;
                try (PreparedStatement ps = conn.prepareStatement(insertBookingSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, code);
                    ps.setLong(2, customerId);
                    ps.setLong(3, tripId);
                    ps.setBigDecimal(4, totalAmount);
                    if (cleanKey != null) ps.setString(5, cleanKey);
                    else ps.setNull(5, Types.VARCHAR);
                    ps.executeUpdate();
                    try (ResultSet gk = ps.getGeneratedKeys()) {
                        if (gk.next()) bookingId = gk.getLong(1);
                    }
                } catch (SQLIntegrityConstraintViolationException dupEx) {
                    conn.rollback();
                    if (cleanKey != null) {
                        BookingDTO existing = findByIdempotencyKey(cleanKey);
                        if (existing != null) return existing;
                    }
                    throw new IllegalStateException("Yêu cầu đặt vé trùng lặp, vui lòng thử lại!");
                }

                // 5. Tạo booking_details và cập nhật trip_seat_status có điều kiện nguyên tử
                List<BookingDetailDTO> details = new ArrayList<>();
                for (Long seatId : sortedSeatIds) {
                    String insertDetailSql = "INSERT INTO booking_details (booking_id, seat_id, price, status) VALUES (?, ?, ?, 'HELD')";
                    long detailId = 0;
                    try (PreparedStatement ps = conn.prepareStatement(insertDetailSql, Statement.RETURN_GENERATED_KEYS)) {
                        ps.setLong(1, bookingId);
                        ps.setLong(2, seatId);
                        ps.setBigDecimal(3, ticketPrice);
                        ps.executeUpdate();
                        try (ResultSet gk = ps.getGeneratedKeys()) {
                            if (gk.next()) detailId = gk.getLong(1);
                        }
                    }

                    // Tạo boarding_records
                    try (PreparedStatement ps = conn.prepareStatement("INSERT INTO boarding_records (booking_detail_id, status) VALUES (?, 'NOT_BOARDED')")) {
                        ps.setLong(1, detailId);
                        ps.executeUpdate();
                    }

                    // Atomic conditional UPDATE: chỉ cập nhật khi ghế thật sự trống, đã hết hạn giữ,
                    // hoặc do chính customer giữ tạm (CHƯA gắn vào đơn booking khác!)
                    String updTssSql = "UPDATE trip_seat_status SET status = 'HELD', booking_detail_id = ?, hold_customer_id = ?, " +
                            "hold_expires_at = DATE_ADD(NOW(), INTERVAL " + holdSec + " SECOND) " +
                            "WHERE trip_id = ? AND seat_id = ? AND (" +
                            "  status = 'AVAILABLE' OR " +
                            "  (status = 'HELD' AND hold_expires_at IS NOT NULL AND hold_expires_at < NOW()) OR " +
                            "  (status = 'HELD' AND hold_customer_id = ? AND booking_detail_id IS NULL)" +
                            ")";
                    try (PreparedStatement ps = conn.prepareStatement(updTssSql)) {
                        ps.setLong(1, detailId);
                        ps.setLong(2, customerId);
                        ps.setLong(3, tripId);
                        ps.setLong(4, seatId);
                        ps.setLong(5, customerId);
                        if (ps.executeUpdate() != 1) {
                            throw new IllegalStateException("Ghế đã bị người khác đặt trong lúc xử lý. Vui lòng chọn ghế khác!");
                        }
                    } catch (SQLIntegrityConstraintViolationException dupSeat) {
                        throw new IllegalStateException("Ghế đã được gán cho một đơn đặt vé khác! Vui lòng chọn ghế khác.");
                    }

                    BookingDetailDTO d = new BookingDetailDTO();
                    d.setDetailId(detailId);
                    d.setBookingId(bookingId);
                    d.setSeatId(seatId);
                    d.setPrice(ticketPrice);
                    d.setStatus("HELD");
                    details.add(d);
                }

                conn.commit();

                BookingDTO b = new BookingDTO();
                b.setBookingId(bookingId);
                b.setBookingCode(code);
                b.setCustomerId(customerId);
                b.setTripId(tripId);
                b.setTotalAmount(totalAmount);
                b.setStatus(BookingStatus.PENDING);
                b.setDetails(details);
                String holdExpiresAt = LocalDateTime.now().plusSeconds(holdSec).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                b.setExpiresAt(holdExpiresAt);
                RmiSyncClient.pushAdd("BOOKING", new SyncPayload()
                        .put("booking", b)
                        .put("holdExpiresAt", holdExpiresAt));
                return b;

            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    private static final String LATEST_PAYMENT_JOIN =
            "LEFT JOIN (SELECT p1.booking_id, p1.status, p1.provider FROM payments p1 " +
            "INNER JOIN (SELECT booking_id, MAX(payment_id) AS max_id FROM payments GROUP BY booking_id) pm " +
            "ON p1.payment_id = pm.max_id) p ON b.booking_id = p.booking_id ";

    public List<BookingDTO> findBookingsByCustomerId(long customerId) {
        String sql = "SELECT b.*, c.full_name as cust_name, u.phone as cust_phone, " +
                "r.departure, r.destination, t.departure_time, bs.plate_number, " +
                "dr.full_name as driver_name, du.phone as driver_phone, " +
                "p.status as payment_status, p.provider as payment_provider " +
                "FROM bookings b " +
                "JOIN customers c ON b.customer_id = c.customer_id " +
                "JOIN users u ON c.user_id = u.user_id " +
                "JOIN trips t ON b.trip_id = t.trip_id " +
                "JOIN routes r ON t.route_id = r.route_id " +
                "JOIN buses bs ON t.bus_id = bs.bus_id " +
                "LEFT JOIN drivers dr ON t.driver_id = dr.driver_id " +
                "LEFT JOIN users du ON dr.user_id = du.user_id " +
                LATEST_PAYMENT_JOIN +
                "WHERE b.customer_id = ? " +
                "ORDER BY b.booking_id DESC";
        return queryBookings(sql, customerId);
    }

    public List<BookingDTO> findAllBookings() {
        String sql = "SELECT b.*, c.full_name as cust_name, u.phone as cust_phone, " +
                "r.departure, r.destination, t.departure_time, bs.plate_number, " +
                "dr.full_name as driver_name, du.phone as driver_phone, " +
                "p.status as payment_status, p.provider as payment_provider " +
                "FROM bookings b " +
                "JOIN customers c ON b.customer_id = c.customer_id " +
                "JOIN users u ON c.user_id = u.user_id " +
                "JOIN trips t ON b.trip_id = t.trip_id " +
                "JOIN routes r ON t.route_id = r.route_id " +
                "JOIN buses bs ON t.bus_id = bs.bus_id " +
                "LEFT JOIN drivers dr ON t.driver_id = dr.driver_id " +
                "LEFT JOIN users du ON dr.user_id = du.user_id " +
                LATEST_PAYMENT_JOIN +
                "ORDER BY b.booking_id DESC";
        return queryBookings(sql, null);
    }

    public List<BookingDTO> findBookingsByTripId(long tripId) {
        String sql = "SELECT b.*, c.full_name as cust_name, u.phone as cust_phone, " +
                "r.departure, r.destination, t.departure_time, bs.plate_number, " +
                "dr.full_name as driver_name, du.phone as driver_phone, " +
                "p.status as payment_status, p.provider as payment_provider " +
                "FROM bookings b " +
                "JOIN customers c ON b.customer_id = c.customer_id " +
                "JOIN users u ON c.user_id = u.user_id " +
                "JOIN trips t ON b.trip_id = t.trip_id " +
                "JOIN routes r ON t.route_id = r.route_id " +
                "JOIN buses bs ON t.bus_id = bs.bus_id " +
                "LEFT JOIN drivers dr ON t.driver_id = dr.driver_id " +
                "LEFT JOIN users du ON dr.user_id = du.user_id " +
                LATEST_PAYMENT_JOIN +
                "WHERE b.trip_id = ? " +
                "ORDER BY b.booking_id ASC";
        return queryBookings(sql, tripId);
    }

    public BookingDTO findById(long bookingId) {
        String sql = "SELECT b.*, c.full_name as cust_name, u.phone as cust_phone, " +
                "r.departure, r.destination, t.departure_time, bs.plate_number, " +
                "dr.full_name as driver_name, du.phone as driver_phone, " +
                "p.status as payment_status, p.provider as payment_provider " +
                "FROM bookings b " +
                "JOIN customers c ON b.customer_id = c.customer_id " +
                "JOIN users u ON c.user_id = u.user_id " +
                "JOIN trips t ON b.trip_id = t.trip_id " +
                "JOIN routes r ON t.route_id = r.route_id " +
                "JOIN buses bs ON t.bus_id = bs.bus_id " +
                "LEFT JOIN drivers dr ON t.driver_id = dr.driver_id " +
                "LEFT JOIN users du ON dr.user_id = du.user_id " +
                LATEST_PAYMENT_JOIN +
                "WHERE b.booking_id = ?";
        List<BookingDTO> list = queryBookings(sql, bookingId);
        return list.isEmpty() ? null : list.get(0);
    }

    public boolean cancelBooking(long bookingId, long customerId, boolean isAdmin) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            conn.setAutoCommit(false);
            try {
                // Pessimistic lock trên đơn vé chống xung đột cancel-vs-cancel và cancel-vs-pay
                String selectSql = "SELECT customer_id, trip_id, status FROM bookings WHERE booking_id = ? FOR UPDATE";
                long tripId = 0;
                try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                    ps.setLong(1, bookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) return false;
                        long owner = rs.getLong("customer_id");
                        tripId = rs.getLong("trip_id");
                        String status = rs.getString("status");
                        if (!isAdmin && owner != customerId) return false;
                        if ("CANCELLED".equals(status) || "EXPIRED".equals(status)) return false;
                    }
                }

                // Khóa danh sách ghế của booking theo thứ tự tăng dần
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT seat_id FROM trip_seat_status WHERE booking_detail_id IN (SELECT detail_id FROM booking_details WHERE booking_id = ?) ORDER BY seat_id ASC FOR UPDATE")) {
                    ps.setLong(1, bookingId);
                    ps.executeQuery().close();
                }

                // Cập nhật booking sang CANCELLED
                try (PreparedStatement ps = conn.prepareStatement("UPDATE bookings SET status = 'CANCELLED', cancelled_at = NOW() WHERE booking_id = ?")) {
                    ps.setLong(1, bookingId);
                    ps.executeUpdate();
                }

                // Cập nhật booking_details sang CANCELLED
                try (PreparedStatement ps = conn.prepareStatement("UPDATE booking_details SET status = 'CANCELLED' WHERE booking_id = ?")) {
                    ps.setLong(1, bookingId);
                    ps.executeUpdate();
                }

                // Đánh dấu giao dịch chưa thu tiền (PENDING) sang FAILED khi hủy vé (chống thu nhầm vé đã hủy)
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE payments SET status = 'FAILED' WHERE booking_id = ? AND status = 'PENDING'")) {
                    ps.setLong(1, bookingId);
                    ps.executeUpdate();
                }

                // Giải phóng seat_holds liên quan
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE seat_holds SET status = 'RELEASED' WHERE trip_id = ? AND seat_id IN (SELECT seat_id FROM booking_details WHERE booking_id = ?) AND status = 'ACTIVE'")) {
                    ps.setLong(1, tripId);
                    ps.setLong(2, bookingId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}

                // Chỉ trả những ghế hiện đang trỏ tới booking_detail_id của đơn vé này
                String freeSeatsSql = "UPDATE trip_seat_status " +
                        "SET status = 'AVAILABLE', hold_customer_id = NULL, hold_expires_at = NULL, booking_detail_id = NULL " +
                        "WHERE booking_detail_id IN (SELECT detail_id FROM booking_details WHERE booking_id = ?)";
                try (PreparedStatement ps = conn.prepareStatement(freeSeatsSql)) {
                    ps.setLong(1, bookingId);
                    ps.executeUpdate();
                }

                conn.commit();
                RmiSyncClient.pushUpdate("BOOKING_CANCEL", bookingId);
                RmiSyncClient.notifySeatChanged(tripId, "BOOKING_CANCEL");
                return true;
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public boolean updateBoarding(long detailId, boolean boarded) {
        String sql = "UPDATE boarding_records SET status = ?, boarded_at = ? WHERE booking_detail_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, boarded ? "BOARDED" : "NOT_BOARDED");
            ps.setTimestamp(2, boarded ? new Timestamp(System.currentTimeMillis()) : null);
            ps.setLong(3, detailId);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                RmiSyncClient.pushUpdate("BOARDING", new SyncPayload()
                        .put("detailId", detailId)
                        .put("boarded", boarded));
            }
            return ok;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    private List<BookingDTO> queryBookings(String sql, Long param) {
        List<BookingDTO> list = new ArrayList<>();
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (param != null) ps.setLong(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BookingDTO b = new BookingDTO();
                    b.setBookingId(rs.getLong("booking_id"));
                    b.setBookingCode(rs.getString("booking_code"));
                    b.setCustomerId(rs.getLong("customer_id"));
                    b.setTripId(rs.getLong("trip_id"));
                    b.setTotalAmount(rs.getBigDecimal("total_amount"));
                    b.setStatus(BookingStatus.valueOf(rs.getString("status")));
                    b.setBookedAt(rs.getString("booked_at"));
                    b.setExpiresAt(rs.getString("expires_at"));

                    b.setCustomerName(rs.getString("cust_name"));
                    b.setCustomerPhone(rs.getString("cust_phone"));
                    b.setDeparture(rs.getString("departure"));
                    b.setDestination(rs.getString("destination"));
                    b.setDepartureTime(rs.getString("departure_time"));
                    b.setPlateNumber(rs.getString("plate_number"));
                    b.setDriverName(rs.getString("driver_name"));
                    b.setDriverPhone(rs.getString("driver_phone"));
                    b.setPaymentStatus(rs.getString("payment_status"));
                    b.setPaymentProvider(rs.getString("payment_provider"));

                    // Load seats info
                    loadSeatsForBooking(conn, b);
                    list.add(b);
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    private void loadSeatsForBooking(Connection conn, BookingDTO b) {
        String sql = "SELECT bd.*, s.seat_number, br.status as boarding_status " +
                "FROM booking_details bd " +
                "JOIN seats s ON bd.seat_id = s.seat_id " +
                "LEFT JOIN boarding_records br ON bd.detail_id = br.booking_detail_id " +
                "WHERE bd.booking_id = ?";
        List<String> seatNums = new ArrayList<>();
        List<BookingDetailDTO> details = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, b.getBookingId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String sn = rs.getString("seat_number");
                    seatNums.add(sn);

                    BookingDetailDTO d = new BookingDetailDTO();
                    d.setDetailId(rs.getLong("detail_id"));
                    d.setBookingId(b.getBookingId());
                    d.setSeatId(rs.getLong("seat_id"));
                    d.setSeatNumber(sn);
                    d.setPrice(rs.getBigDecimal("price"));
                    d.setStatus(rs.getString("status"));
                    d.setBoardingStatus(rs.getString("boarding_status"));
                    details.add(d);
                }
            }
        } catch (SQLException ignored) {}
        b.setSeats(String.join(", ", seatNums));
        b.setDetails(details);
    }
}
