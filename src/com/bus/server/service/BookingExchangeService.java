package com.bus.server.service;

import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.BookingDetailDTO;
import com.bus.common.enums.BookingStatus;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.network.ClientManager;
import com.bus.server.repository.BookingRepository;
import com.bus.server.repository.UserRepository;
import com.bus.spring.email.EmailService;

import java.math.BigDecimal;
import java.sql.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * Nghiệp vụ đổi vé xe (thay chuyến / đổi ghế).
 *
 * Quy trình:
 *  1. Kiểm tra vé gốc hợp lệ (trạng thái CONFIRMED, thuộc khách hàng).
 *  2. Kiểm tra ghế mới còn AVAILABLE trên chuyến mới (chống đặt trùng).
 *  3. Trong một transaction:
 *     a. Hủy vé gốc (booking CANCELLED, ghế cũ trả về AVAILABLE).
 *     b. Tạo vé mới (booking mới CONFIRMED, ghế mới → BOOKED).
 *     c. Tạo payment cho vé mới (kế thừa phương thức thanh toán cũ).
 *  4. Tính chênh lệch giá (phụ thu hoặc hoàn trả).
 *  5. Trigger gửi email xác nhận đổi vé.
 */
public class BookingExchangeService {

    private final BookingRepository bookingRepository = new BookingRepository();
    private final UserRepository userRepository = new UserRepository();
    private EmailService emailService;

    public void setEmailService(EmailService emailService) {
        this.emailService = emailService;
    }

    /**
     * Thực hiện đổi vé.
     *
     * @param oldBookingId  ID vé cần đổi
     * @param customerId    customer_id (đã map từ user_id)
     * @param newTripId     ID chuyến mới
     * @param newSeatIds    Danh sách seat_id mới (phải bằng số ghế cũ)
     * @return              Vé mới đã xác nhận
     */
    public ExchangeResult exchange(long oldBookingId, long customerId,
                                   long newTripId, List<Long> newSeatIds) throws Exception {

        // ---- 1. Lấy và kiểm tra vé gốc ----
        BookingDTO old = bookingRepository.findById(oldBookingId);
        if (old == null) throw new IllegalArgumentException("Vé không tồn tại: #" + oldBookingId);
        if (old.getCustomerId() != customerId)
            throw new SecurityException("Bạn không có quyền đổi vé này.");
        if (old.getStatus() != BookingStatus.CONFIRMED)
            throw new IllegalStateException("Chỉ có thể đổi vé ở trạng thái CONFIRMED. Trạng thái hiện tại: " + old.getStatus());

        // Không cho đổi sang cùng chuyến + cùng ghế
        if (old.getTripId() == newTripId) {
            List<BookingDetailDTO> oldDetails = old.getDetails();
            if (oldDetails != null && !oldDetails.isEmpty()) {
                boolean sameSeats = newSeatIds.stream().allMatch(newId ->
                        oldDetails.stream().anyMatch(d -> d.getSeatId() == newId));
                if (sameSeats && newSeatIds.size() == oldDetails.size())
                    throw new IllegalArgumentException("Ghế mới giống ghế cũ — không cần đổi.");
            }
        }

        if (newSeatIds == null || newSeatIds.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất 1 ghế mới!");
        }
        List<Long> sortedNewSeats = new java.util.ArrayList<>(new java.util.TreeSet<>(newSeatIds));

        // ---- 2. Thực hiện TOÀN BỘ kiểm tra + đổi vé trong 1 transaction với FOR UPDATE ----
        BookingDTO newBooking;
        BigDecimal priceDiff;

        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            conn.setAutoCommit(false);
            try {
                // 2a. Khóa vé cũ chống đổi đồng thời
                try (PreparedStatement ps = conn.prepareStatement("SELECT status, customer_id FROM bookings WHERE booking_id = ? FOR UPDATE")) {
                    ps.setLong(1, oldBookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new IllegalArgumentException("Vé không tồn tại: #" + oldBookingId);
                        if (rs.getLong("customer_id") != customerId) throw new SecurityException("Bạn không có quyền đổi vé này.");
                        if (!"CONFIRMED".equals(rs.getString("status")))
                            throw new IllegalStateException("Vé không còn ở trạng thái CONFIRMED (đã hủy hoặc đã đổi).");
                    }
                }

                // 2b. Khóa và kiểm tra từng ghế mới theo thứ tự tăng dần (chống deadlock & race condition)
                for (Long seatId : sortedNewSeats) {
                    String chkSql = "SELECT status, hold_expires_at FROM trip_seat_status WHERE trip_id = ? AND seat_id = ? FOR UPDATE";
                    try (PreparedStatement ps = conn.prepareStatement(chkSql)) {
                        ps.setLong(1, newTripId);
                        ps.setLong(2, seatId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) throw new IllegalStateException("Ghế không tồn tại trong chuyến mới.");
                            String st = rs.getString("status");
                            Timestamp exp = rs.getTimestamp("hold_expires_at");
                            boolean expiredHold = "HELD".equalsIgnoreCase(st) && exp != null && exp.getTime() < System.currentTimeMillis();
                            if (!"AVAILABLE".equalsIgnoreCase(st) && !expiredHold)
                                throw new IllegalStateException("Ghế seat_id=" + seatId + " không còn trống (trạng thái: " + st + ").");
                        }
                    }
                }

                // 3a. Hủy vé cũ
                _cancelOld(conn, old);

                // 3b. Lấy giá vé chuyến mới
                BigDecimal newPrice = getTicketPrice(conn, newTripId);
                BigDecimal oldTotal = old.getTotalAmount() != null ? old.getTotalAmount() : BigDecimal.ZERO;
                BigDecimal newTotal = newPrice.multiply(BigDecimal.valueOf(sortedNewSeats.size()));
                priceDiff = newTotal.subtract(oldTotal); // > 0: phụ thu, < 0: hoàn trả

                // 3c. Tạo booking mới (trực tiếp CONFIRMED, mã chống trùng UUID)
                String suffix = java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
                String code = "VWN-" + new SimpleDateFormat("yyyyMMdd").format(new Date()) + "-" + suffix;
                long newBookingId = _insertBooking(conn, code, customerId, newTripId, newTotal);

                for (Long seatId : sortedNewSeats) {
                    long detailId = _insertDetail(conn, newBookingId, seatId, newPrice);
                    _insertBoarding(conn, detailId);
                    _markSeatBooked(conn, newTripId, seatId, customerId, detailId);
                }

                // 3d. Tạo payment kèm (CONFIRMED luôn)
                String txnCode = "EXC-" + System.currentTimeMillis();
                _insertPayment(conn, newBookingId, txnCode, newTotal);

                conn.commit();

                // Broadcast cập nhật ghế cả chuyến cũ và mới
                ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, old.getTripId());
                if (newTripId != old.getTripId())
                    ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, newTripId);

                // Load vé mới đầy đủ để gửi email
                newBooking = bookingRepository.findById(newBookingId);

            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }

        // ---- 4. Gửi email xác nhận đổi vé (ngoài transaction) ----
        if (emailService != null && newBooking != null) {
            String email = userRepository.getEmailByCustomerId(customerId);
            if (email != null && !email.isBlank()) {
                emailService.sendBookingExchange(old, newBooking, email, priceDiff);
            }
        }

        return new ExchangeResult(newBooking, priceDiff);
    }

    // ── private helpers ──────────────────────────────────────────────

    private void _cancelOld(Connection conn, BookingDTO old) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE bookings SET status='CANCELLED', cancelled_at=NOW() WHERE booking_id=?")) {
            ps.setLong(1, old.getBookingId()); ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE booking_details SET status='CANCELLED' WHERE booking_id=?")) {
            ps.setLong(1, old.getBookingId()); ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE trip_seat_status SET status='AVAILABLE', hold_customer_id=NULL, " +
                "hold_expires_at=NULL, booking_detail_id=NULL " +
                "WHERE booking_detail_id IN (SELECT detail_id FROM booking_details WHERE booking_id=?)")) {
            ps.setLong(1, old.getBookingId()); ps.executeUpdate();
        }
    }

    private BigDecimal getTicketPrice(Connection conn, long tripId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT ticket_price FROM trips WHERE trip_id=?")) {
            ps.setLong(1, tripId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getBigDecimal("ticket_price");
            }
        }
        return BigDecimal.ZERO;
    }

    private long _insertBooking(Connection conn, String code, long customerId,
                                long tripId, BigDecimal total) throws SQLException {
        String sql = "INSERT INTO bookings (booking_code,customer_id,trip_id,total_amount,status) " +
                     "VALUES (?,?,?,?,'CONFIRMED')";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, code); ps.setLong(2, customerId);
            ps.setLong(3, tripId); ps.setBigDecimal(4, total);
            ps.executeUpdate();
            try (ResultSet gk = ps.getGeneratedKeys()) {
                if (gk.next()) return gk.getLong(1);
            }
        }
        throw new SQLException("Không tạo được booking mới");
    }

    private long _insertDetail(Connection conn, long bookingId, long seatId,
                               BigDecimal price) throws SQLException {
        String sql = "INSERT INTO booking_details (booking_id,seat_id,price,status) VALUES (?,?,?,'CONFIRMED')";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, bookingId); ps.setLong(2, seatId); ps.setBigDecimal(3, price);
            ps.executeUpdate();
            try (ResultSet gk = ps.getGeneratedKeys()) { if (gk.next()) return gk.getLong(1); }
        }
        throw new SQLException("Không tạo được booking_detail");
    }

    private void _insertBoarding(Connection conn, long detailId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT IGNORE INTO boarding_records (booking_detail_id,status) VALUES (?,'NOT_BOARDED')")) {
            ps.setLong(1, detailId); ps.executeUpdate();
        }
    }

    private void _markSeatBooked(Connection conn, long tripId, long seatId,
                                  long customerId, long detailId) throws SQLException {
        String sql = "UPDATE trip_seat_status SET status='BOOKED', hold_customer_id=?, " +
                "hold_expires_at=NULL, booking_detail_id=? " +
                "WHERE trip_id=? AND seat_id=? AND (status='AVAILABLE' OR (status='HELD' AND hold_expires_at < NOW()))";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, customerId); ps.setLong(2, detailId);
            ps.setLong(3, tripId);    ps.setLong(4, seatId);
            if (ps.executeUpdate() != 1) {
                throw new IllegalStateException("Ghế mới đã bị người khác đặt trong lúc đổi vé!");
            }
        }
    }

    private void _insertPayment(Connection conn, long bookingId,
                                 String txnCode, BigDecimal amount) throws SQLException {
        String sql = "INSERT INTO payments (booking_id,transaction_code,provider,amount,status,paid_at) " +
                     "VALUES (?,?,'EXCHANGE_PAYMENT',?,'SUCCESS',NOW())";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, bookingId); ps.setString(2, txnCode); ps.setBigDecimal(3, amount);
            ps.executeUpdate();
        }
    }

    // ── Result DTO ────────────────────────────────────────────────────

    public static class ExchangeResult {
        public final BookingDTO newBooking;
        public final BigDecimal priceDiff;   // > 0 = phụ thu, < 0 = hoàn trả
        public ExchangeResult(BookingDTO b, BigDecimal d) { newBooking = b; priceDiff = d; }
    }
}
