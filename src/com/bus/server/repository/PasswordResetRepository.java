package com.bus.server.repository;

import com.bus.server.database.DatabaseConnection;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Thao tác với bảng password_reset_tokens.
 *
 * Bảo mật:
 *  - Token là UUID ngẫu nhiên — không thể đoán.
 *  - Có thời hạn (mặc định 30 phút).
 *  - Chỉ dùng được một lần (cột used=1 sau khi đặt lại).
 *  - Giới hạn số lần yêu cầu trong 1 giờ (chống spam).
 */
public class PasswordResetRepository {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ── Tạo token mới ────────────────────────────────────────────────

    /**
     * Tạo token đặt lại mật khẩu cho user. Hủy các token cũ chưa dùng trước khi tạo mới.
     *
     * @param userId       ID người dùng
     * @param expiryMinutes số phút hiệu lực
     * @return token UUID, hoặc null nếu vượt giới hạn gửi
     */
    public String createToken(long userId, int expiryMinutes, int maxRequestsPerHour) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // 1. Kiểm tra giới hạn số lần yêu cầu trong 1 giờ
                String countSql = "SELECT COUNT(*) FROM password_reset_tokens " +
                                  "WHERE user_id = ? AND created_at >= DATE_SUB(NOW(), INTERVAL 1 HOUR)";
                try (PreparedStatement ps = conn.prepareStatement(countSql)) {
                    ps.setLong(1, userId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next() && rs.getInt(1) >= maxRequestsPerHour) {
                            conn.rollback();
                            return null; // null = đã vượt giới hạn
                        }
                    }
                }

                // 2. Hủy (đánh dấu used=1) các token cũ chưa dùng của user này
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE password_reset_tokens SET used=1 WHERE user_id=? AND used=0")) {
                    ps.setLong(1, userId);
                    ps.executeUpdate();
                }

                // 3. Tạo token mới
                String token = UUID.randomUUID().toString().replace("-", "");
                String expiresAt = LocalDateTime.now().plusMinutes(expiryMinutes).format(FMT);

                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO password_reset_tokens (user_id, token, expires_at, used) VALUES (?,?,?,0)")) {
                    ps.setLong(1, userId);
                    ps.setString(2, token);
                    ps.setString(3, expiresAt);
                    ps.executeUpdate();
                }

                conn.commit();
                return token;

            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    // ── Tra cứu token ────────────────────────────────────────────────

    /**
     * Tra cứu token hợp lệ: chưa dùng (used=0) và chưa hết hạn.
     * @return user_id tương ứng, hoặc -1 nếu token không hợp lệ.
     */
    public long findValidUserId(String token) {
        String sql = "SELECT user_id FROM password_reset_tokens " +
                     "WHERE token = ? AND used = 0 AND expires_at > NOW()";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, token);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getLong("user_id");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return -1L;
    }

    /**
     * Kiểm tra token còn hiệu lực mà không lấy user_id (dùng cho bước xác nhận form).
     */
    public boolean isTokenValid(String token) {
        return findValidUserId(token) > 0;
    }

    // ── Đánh dấu đã dùng ────────────────────────────────────────────

    /**
     * Đánh dấu token đã sử dụng (không thể dùng lại).
     */
    public boolean markUsed(String token) {
        String sql = "UPDATE password_reset_tokens SET used=1 WHERE token=? AND used=0";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, token);
            return ps.executeUpdate() > 0;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    // ── Dọn dẹp token hết hạn ────────────────────────────────────────

    /** Xóa các token hết hạn hoặc đã dùng (gọi định kỳ hoặc khi khởi động). */
    public void purgeExpired() {
        String sql = "DELETE FROM password_reset_tokens " +
                     "WHERE used=1 OR expires_at < DATE_SUB(NOW(), INTERVAL 1 DAY)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            int deleted = ps.executeUpdate();
            if (deleted > 0) {
                System.out.println("[PasswordReset] Đã xóa " + deleted + " token hết hạn.");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
