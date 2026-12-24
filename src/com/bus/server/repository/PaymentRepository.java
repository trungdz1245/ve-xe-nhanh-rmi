package com.bus.server.repository;

import com.bus.common.dto.PaymentDTO;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.rmi.sync.RmiSyncClient;
import shared.SyncPayload;

import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class PaymentRepository {

    public long createPayment(long bookingId, String transactionCode, String provider, BigDecimal amount, String status) {
        String sql = "INSERT INTO payments (booking_id, transaction_code, provider, amount, status) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, bookingId);
            ps.setString(2, transactionCode);
            ps.setString(3, provider);
            ps.setBigDecimal(4, amount);
            ps.setString(5, status);
            ps.executeUpdate();
            try (ResultSet gk = ps.getGeneratedKeys()) {
                if (gk.next()) {
                    long paymentId = gk.getLong(1);
                    PaymentDTO dto = new PaymentDTO();
                    dto.setPaymentId(paymentId);
                    dto.setBookingId(bookingId);
                    dto.setTransactionCode(transactionCode);
                    dto.setProvider(provider);
                    dto.setAmount(amount);
                    dto.setStatus(status);
                    RmiSyncClient.pushAdd("PAYMENT", dto);
                    return paymentId;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public PaymentDTO findLatestByBookingId(long bookingId) {
        String sql = "SELECT * FROM payments WHERE booking_id = ? ORDER BY payment_id DESC LIMIT 1";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    /**
     * Tái sử dụng dòng payment PENDING nếu đã tồn tại để tránh tạo nhiều bản ghi rác khi người dùng đổi phương thức hoặc bấm nhiều lần.
     */
    public PaymentDTO findOrCreatePendingPayment(long bookingId, String txnCode, String provider, BigDecimal amount) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement("SELECT status FROM bookings WHERE booking_id = ? FOR UPDATE")) {
                    ps.setLong(1, bookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new IllegalArgumentException("Đơn đặt vé không tồn tại!");
                        String bStatus = rs.getString("status");
                        if ("CANCELLED".equals(bStatus) || "EXPIRED".equals(bStatus)) {
                            throw new IllegalStateException("Không thể thanh toán đơn vé đã ở trạng thái " + bStatus + "!");
                        }
                    }
                }

                // Nếu đã thanh toán thành công -> trả về bản ghi SUCCESS (idempotent)
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT * FROM payments WHERE booking_id = ? AND status = 'SUCCESS' ORDER BY payment_id DESC LIMIT 1 FOR UPDATE")) {
                    ps.setLong(1, bookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            PaymentDTO paid = mapRow(rs);
                            conn.commit();
                            return paid;
                        }
                    }
                }

                // Nếu đang có bản ghi PENDING -> tái sử dụng (giữ nguyên txnCode nếu cùng provider, hoặc cập nhật provider mới)
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT * FROM payments WHERE booking_id = ? AND status = 'PENDING' ORDER BY payment_id DESC LIMIT 1 FOR UPDATE")) {
                    ps.setLong(1, bookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            PaymentDTO existing = mapRow(rs);
                            if (provider != null && !provider.equalsIgnoreCase(existing.getProvider())) {
                                try (PreparedStatement ups = conn.prepareStatement(
                                        "UPDATE payments SET provider = ?, transaction_code = ?, amount = ? WHERE payment_id = ?")) {
                                    ups.setString(1, provider);
                                    ups.setString(2, txnCode);
                                    ups.setBigDecimal(3, amount);
                                    ups.setLong(4, existing.getPaymentId());
                                    ups.executeUpdate();
                                }
                                existing.setProvider(provider);
                                existing.setTransactionCode(txnCode);
                                existing.setAmount(amount);
                            }
                            conn.commit();
                            return existing;
                        }
                    }
                }

                // Tạo mới bản ghi PENDING
                long paymentId = 0;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO payments (booking_id, transaction_code, provider, amount, status) VALUES (?, ?, ?, ?, 'PENDING')",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, bookingId);
                    ps.setString(2, txnCode);
                    ps.setString(3, provider);
                    ps.setBigDecimal(4, amount);
                    ps.executeUpdate();
                    try (ResultSet gk = ps.getGeneratedKeys()) {
                        if (gk.next()) paymentId = gk.getLong(1);
                    }
                }
                conn.commit();

                PaymentDTO dto = new PaymentDTO();
                dto.setPaymentId(paymentId);
                dto.setBookingId(bookingId);
                dto.setTransactionCode(txnCode);
                dto.setProvider(provider);
                dto.setAmount(amount);
                dto.setStatus("PENDING");
                RmiSyncClient.pushAdd("PAYMENT", dto);
                return dto;
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public boolean updatePaymentSuccess(long bookingId, String providerTxnNo) throws Exception {
        return updatePaymentSuccess(bookingId, providerTxnNo, null);
    }

    public boolean updatePaymentSuccess(long bookingId, String providerTxnNo, String providerOverride) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            conn.setAutoCommit(false);
            try {
                // 0. Khóa dòng booking và kiểm tra trạng thái hợp lệ (chống trả tiền cho vé đã hủy/hết hạn)
                String curStatus;
                BigDecimal totalAmount;
                try (PreparedStatement ps = conn.prepareStatement("SELECT status, total_amount FROM bookings WHERE booking_id = ? FOR UPDATE")) {
                    ps.setLong(1, bookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            throw new IllegalStateException("Đơn đặt vé không tồn tại!");
                        }
                        curStatus = rs.getString("status");
                        totalAmount = rs.getBigDecimal("total_amount");
                    }
                }
                if ("CANCELLED".equals(curStatus) || "EXPIRED".equals(curStatus)) {
                    conn.rollback();
                    throw new IllegalStateException("Không thể thanh toán đơn vé đã ở trạng thái " + curStatus + "!");
                }

                // Kiểm tra bản ghi payment hiện tại
                Long existingPayId = null;
                String existingPayStatus = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT payment_id, status FROM payments WHERE booking_id = ? ORDER BY payment_id DESC LIMIT 1 FOR UPDATE")) {
                    ps.setLong(1, bookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            existingPayId = rs.getLong("payment_id");
                            existingPayStatus = rs.getString("status");
                        }
                    }
                }

                // Nếu booking đã CONFIRMED:
                // - Nếu payment đã SUCCESS -> idempotent return true
                // - Nếu payment đang PENDING (PAY_ON_BOARD) -> cho phép thanh toán online QR trước khi lên xe!
                if ("CONFIRMED".equals(curStatus)) {
                    if ("SUCCESS".equals(existingPayStatus)) {
                        conn.commit();
                        return true;
                    }
                    if (existingPayId != null && "PENDING".equals(existingPayStatus)) {
                        String sql = providerOverride != null
                                ? "UPDATE payments SET status = 'SUCCESS', provider = ?, provider_transaction_no = ?, paid_at = NOW() WHERE payment_id = ?"
                                : "UPDATE payments SET status = 'SUCCESS', provider_transaction_no = ?, paid_at = NOW() WHERE payment_id = ?";
                        try (PreparedStatement ps = conn.prepareStatement(sql)) {
                            int idx = 1;
                            if (providerOverride != null) ps.setString(idx++, providerOverride);
                            ps.setString(idx++, providerTxnNo);
                            ps.setLong(idx, existingPayId);
                            ps.executeUpdate();
                        }
                    } else {
                        String prov = providerOverride != null ? providerOverride : "QR_DIRECT";
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO payments (booking_id, transaction_code, provider, amount, status, provider_transaction_no, paid_at) " +
                                "VALUES (?, ?, ?, ?, 'SUCCESS', ?, NOW())")) {
                            ps.setLong(1, bookingId);
                            ps.setString(2, providerTxnNo != null ? providerTxnNo : ("QR-" + bookingId));
                            ps.setString(3, prov);
                            ps.setBigDecimal(4, totalAmount);
                            ps.setString(5, providerTxnNo);
                            ps.executeUpdate();
                        }
                    }
                    conn.commit();
                    RmiSyncClient.pushUpdate("PAYMENT_SUCCESS", new SyncPayload()
                            .put("bookingId", bookingId)
                            .put("bookingCode", findBookingCodeById(bookingId))
                            .put("providerTxnNo", providerTxnNo));
                    return true;
                }

                // Với booking PENDING: kiểm tra các ghế vẫn thuộc về đơn này (chưa bị hết hạn và người khác đặt mất)
                lockAndVerifyBookingSeats(conn, bookingId);

                // 1. Cập nhật hoặc thêm mới payment sang SUCCESS
                if (existingPayId != null && !"FAILED".equals(existingPayStatus)) {
                    String paySql = providerOverride != null
                            ? "UPDATE payments SET status = 'SUCCESS', provider = ?, provider_transaction_no = ?, paid_at = NOW() WHERE payment_id = ? AND status != 'SUCCESS'"
                            : "UPDATE payments SET status = 'SUCCESS', provider_transaction_no = ?, paid_at = NOW() WHERE payment_id = ? AND status != 'SUCCESS'";
                    try (PreparedStatement ps = conn.prepareStatement(paySql)) {
                        int idx = 1;
                        if (providerOverride != null) ps.setString(idx++, providerOverride);
                        ps.setString(idx++, providerTxnNo);
                        ps.setLong(idx, existingPayId);
                        ps.executeUpdate();
                    }
                } else {
                    String prov = providerOverride != null ? providerOverride : "QR_DIRECT";
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO payments (booking_id, transaction_code, provider, amount, status, provider_transaction_no, paid_at) " +
                            "VALUES (?, ?, ?, ?, 'SUCCESS', ?, NOW())")) {
                        ps.setLong(1, bookingId);
                        ps.setString(2, providerTxnNo != null ? providerTxnNo : ("QR-" + bookingId));
                        ps.setString(3, prov);
                        ps.setBigDecimal(4, totalAmount);
                        ps.setString(5, providerTxnNo);
                        ps.executeUpdate();
                    }
                }

                // 2. Xác nhận booking, booking_details, trip_seat_status, seat_holds
                confirmBookingAndSeats(conn, bookingId);

                conn.commit();
                RmiSyncClient.pushUpdate("PAYMENT_SUCCESS", new SyncPayload()
                        .put("bookingId", bookingId)
                        .put("bookingCode", findBookingCodeById(bookingId))
                        .put("providerTxnNo", providerTxnNo));
                return true;
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    /**
     * Trường hợp 2: Thanh toán khi lên xe (PAY_ON_BOARD).
     * Xác nhận giữ ghế vĩnh viễn cho đơn vé (bookings=CONFIRMED, expires_at=NULL, trip_seat_status=BOOKED),
     * nhưng payment ở trạng thái PENDING để tài xế/quản trị thu tiền khi hành khách lên xe.
     */
    public PaymentDTO confirmPayOnBoard(long bookingId, String txnCode) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            conn.setAutoCommit(false);
            try {
                String curStatus;
                BigDecimal totalAmount;
                try (PreparedStatement ps = conn.prepareStatement("SELECT status, total_amount FROM bookings WHERE booking_id = ? FOR UPDATE")) {
                    ps.setLong(1, bookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException("Đơn đặt vé không tồn tại!");
                        }
                        curStatus = rs.getString("status");
                        totalAmount = rs.getBigDecimal("total_amount");
                    }
                }

                if ("CANCELLED".equals(curStatus) || "EXPIRED".equals(curStatus)) {
                    throw new IllegalStateException("Không thể chọn thanh toán khi lên xe cho đơn vé đã ở trạng thái " + curStatus + "!");
                }

                PaymentDTO existing = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT * FROM payments WHERE booking_id = ? ORDER BY payment_id DESC LIMIT 1 FOR UPDATE")) {
                    ps.setLong(1, bookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) existing = mapRow(rs);
                    }
                }

                if ("CONFIRMED".equals(curStatus)) {
                    if (existing != null && "SUCCESS".equals(existing.getStatus())) {
                        throw new IllegalStateException("Đơn vé này đã được thanh toán trực tuyến rồi!");
                    }
                    if (existing != null && "PAY_ON_BOARD".equals(existing.getProvider()) && "PENDING".equals(existing.getStatus())) {
                        // Idempotent: bấm lặp lại vẫn trả về đúng 1 bản ghi duy nhất
                        conn.commit();
                        return existing;
                    }
                    // Nếu đơn đã CONFIRMED nhưng chưa có bản ghi PAY_ON_BOARD hợp lệ -> cập nhật về PAY_ON_BOARD PENDING
                    if (existing != null && "PENDING".equals(existing.getStatus())) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE payments SET provider = 'PAY_ON_BOARD', transaction_code = ? WHERE payment_id = ?")) {
                            ps.setString(1, txnCode);
                            ps.setLong(2, existing.getPaymentId());
                            ps.executeUpdate();
                        }
                        existing.setProvider("PAY_ON_BOARD");
                        existing.setTransactionCode(txnCode);
                        conn.commit();
                        return existing;
                    }
                }

                // Với booking PENDING: khóa ghế và xác nhận ghế còn thuộc đơn này
                lockAndVerifyBookingSeats(conn, bookingId);

                PaymentDTO result;
                if (existing != null && "PENDING".equals(existing.getStatus())) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE payments SET provider = 'PAY_ON_BOARD', transaction_code = ?, amount = ? WHERE payment_id = ?")) {
                        ps.setString(1, txnCode);
                        ps.setBigDecimal(2, totalAmount);
                        ps.setLong(3, existing.getPaymentId());
                        ps.executeUpdate();
                    }
                    existing.setProvider("PAY_ON_BOARD");
                    existing.setTransactionCode(txnCode);
                    existing.setAmount(totalAmount);
                    result = existing;
                } else {
                    long paymentId = 0;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO payments (booking_id, transaction_code, provider, amount, status) VALUES (?, ?, 'PAY_ON_BOARD', ?, 'PENDING')",
                            Statement.RETURN_GENERATED_KEYS)) {
                        ps.setLong(1, bookingId);
                        ps.setString(2, txnCode);
                        ps.setBigDecimal(3, totalAmount);
                        ps.executeUpdate();
                        try (ResultSet gk = ps.getGeneratedKeys()) {
                            if (gk.next()) paymentId = gk.getLong(1);
                        }
                    }
                    result = new PaymentDTO();
                    result.setPaymentId(paymentId);
                    result.setBookingId(bookingId);
                    result.setTransactionCode(txnCode);
                    result.setProvider("PAY_ON_BOARD");
                    result.setAmount(totalAmount);
                    result.setStatus("PENDING");
                }

                // Xác nhận booking & khóa ghế thành BOOKED (xóa expires_at để scheduler không tự hủy!)
                confirmBookingAndSeats(conn, bookingId);

                conn.commit();
                RmiSyncClient.pushUpdate("PAYMENT_PAY_ON_BOARD", new SyncPayload()
                        .put("bookingId", bookingId)
                        .put("bookingCode", findBookingCodeById(bookingId))
                        .put("transactionCode", result.getTransactionCode()));
                return result;
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    /**
     * Tài xế / Quản trị xác nhận đã thu tiền mặt khi hành khách lên xe.
     */
    public boolean markOnBoardPaid(long bookingId, String collectorTxnNo) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            conn.setAutoCommit(false);
            try {
                String curStatus;
                BigDecimal totalAmount;
                try (PreparedStatement ps = conn.prepareStatement("SELECT status, total_amount FROM bookings WHERE booking_id = ? FOR UPDATE")) {
                    ps.setLong(1, bookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException("Đơn đặt vé không tồn tại!");
                        }
                        curStatus = rs.getString("status");
                        totalAmount = rs.getBigDecimal("total_amount");
                    }
                }
                if ("CANCELLED".equals(curStatus) || "EXPIRED".equals(curStatus)) {
                    throw new IllegalStateException("Không thể xác nhận thu tiền cho đơn vé đã ở trạng thái " + curStatus + "!");
                }
                if (!"CONFIRMED".equals(curStatus)) {
                    throw new IllegalStateException("Đơn vé chưa được xác nhận đặt chỗ!");
                }

                Long payId = null;
                String payStatus = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT payment_id, status FROM payments WHERE booking_id = ? ORDER BY payment_id DESC LIMIT 1 FOR UPDATE")) {
                    ps.setLong(1, bookingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            payId = rs.getLong("payment_id");
                            payStatus = rs.getString("status");
                        }
                    }
                }

                if ("SUCCESS".equals(payStatus)) {
                    // Idempotent
                    conn.commit();
                    return true;
                }
                if ("FAILED".equals(payStatus)) {
                    throw new IllegalStateException("Giao dịch của đơn vé này đã bị hủy!");
                }

                String ref = (collectorTxnNo != null && !collectorTxnNo.isBlank())
                        ? collectorTxnNo
                        : ("CASH-" + System.currentTimeMillis() + "-" + bookingId);

                if (payId != null) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE payments SET status = 'SUCCESS', provider_transaction_no = ?, paid_at = NOW() WHERE payment_id = ? AND status = 'PENDING'")) {
                        ps.setString(1, ref);
                        ps.setLong(2, payId);
                        ps.executeUpdate();
                    }
                } else {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO payments (booking_id, transaction_code, provider, amount, status, provider_transaction_no, paid_at) " +
                            "VALUES (?, ?, 'PAY_ON_BOARD', ?, 'SUCCESS', ?, NOW())")) {
                        ps.setLong(1, bookingId);
                        ps.setString(2, ref);
                        ps.setBigDecimal(3, totalAmount);
                        ps.setString(4, ref);
                        ps.executeUpdate();
                    }
                }

                conn.commit();
                RmiSyncClient.pushUpdate("PAYMENT_SUCCESS", new SyncPayload()
                        .put("bookingId", bookingId)
                        .put("bookingCode", findBookingCodeById(bookingId))
                        .put("providerTxnNo", ref));
                return true;
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    private void lockAndVerifyBookingSeats(Connection conn, long bookingId) throws SQLException {
        String checkSeatsSql = "SELECT bd.detail_id, bd.seat_id, tss.status AS seat_status, tss.booking_detail_id " +
                "FROM booking_details bd " +
                "JOIN bookings b ON bd.booking_id = b.booking_id " +
                "JOIN trip_seat_status tss ON tss.trip_id = b.trip_id AND tss.seat_id = bd.seat_id " +
                "WHERE bd.booking_id = ? ORDER BY bd.seat_id ASC FOR UPDATE";
        int seatCount = 0;
        try (PreparedStatement ps = conn.prepareStatement(checkSeatsSql)) {
            ps.setLong(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    seatCount++;
                    long detailId = rs.getLong("detail_id");
                    long linkedDetailId = rs.getLong("booking_detail_id");
                    if (rs.wasNull() || linkedDetailId != detailId) {
                        throw new IllegalStateException("Thời gian giữ ghế đã hết hạn hoặc ghế đã được người khác đặt!");
                    }
                }
            }
        }
        if (seatCount == 0) {
            throw new IllegalStateException("Đơn đặt vé không có ghế hợp lệ!");
        }
    }

    private void confirmBookingAndSeats(Connection conn, long bookingId) throws SQLException {
        String bookSql = "UPDATE bookings SET status = 'CONFIRMED', expires_at = NULL WHERE booking_id = ? AND status = 'PENDING'";
        try (PreparedStatement ps = conn.prepareStatement(bookSql)) {
            ps.setLong(1, bookingId);
            if (ps.executeUpdate() != 1) {
                throw new IllegalStateException("Không thể xác nhận đơn vé (trạng thái đã thay đổi).");
            }
        }
        try (PreparedStatement ps = conn.prepareStatement("UPDATE booking_details SET status = 'CONFIRMED' WHERE booking_id = ?")) {
            ps.setLong(1, bookingId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE trip_seat_status " +
                "SET status = 'BOOKED', hold_customer_id = NULL, hold_expires_at = NULL " +
                "WHERE booking_detail_id IN (SELECT detail_id FROM booking_details WHERE booking_id = ?)")) {
            ps.setLong(1, bookingId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE seat_holds SET status = 'CONVERTED' " +
                "WHERE trip_id = (SELECT trip_id FROM bookings WHERE booking_id = ?) " +
                "AND seat_id IN (SELECT seat_id FROM booking_details WHERE booking_id = ?)")) {
            ps.setLong(1, bookingId);
            ps.setLong(2, bookingId);
            ps.executeUpdate();
        } catch (Exception ignored) {}
    }

    public List<PaymentDTO> findAllPayments() {
        List<PaymentDTO> list = new ArrayList<>();
        String sql = "SELECT * FROM payments ORDER BY payment_id DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    private PaymentDTO mapRow(ResultSet rs) throws SQLException {
        PaymentDTO p = new PaymentDTO();
        p.setPaymentId(rs.getLong("payment_id"));
        p.setBookingId(rs.getLong("booking_id"));
        p.setTransactionCode(rs.getString("transaction_code"));
        p.setProvider(rs.getString("provider"));
        p.setAmount(rs.getBigDecimal("amount"));
        p.setStatus(rs.getString("status"));
        p.setProviderTransactionNo(rs.getString("provider_transaction_no"));
        p.setPaidAt(rs.getString("paid_at"));
        return p;
    }

    private String findBookingCodeById(long bookingId) {
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT booking_code FROM bookings WHERE booking_id = ?")) {
            ps.setLong(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString("booking_code");
            }
        } catch (SQLException ignored) {}
        return null;
    }
}
