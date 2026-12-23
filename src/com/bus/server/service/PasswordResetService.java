package com.bus.server.service;

import com.bus.common.dto.UserDTO;
import com.bus.common.security.BCrypt;
import com.bus.server.repository.PasswordResetRepository;
import com.bus.server.repository.UserRepository;
import com.bus.spring.email.EmailService;

/**
 * Nghiệp vụ quên mật khẩu.
 *
 * Bảo mật theo yêu cầu:
 *  - Token UUID ngẫu nhiên, có thời hạn, chỉ dùng một lần.
 *  - Mật khẩu mới được hash BCrypt trước khi lưu.
 *  - Không gửi mật khẩu qua email.
 *  - Không tiết lộ email tồn tại hay không (phản hồi giống nhau).
 *  - Giới hạn số lần yêu cầu trong 1 giờ.
 */
public class PasswordResetService {

    private final UserRepository userRepo = new UserRepository();
    private final PasswordResetRepository tokenRepo = new PasswordResetRepository();
    private EmailService emailService;

    private int tokenExpiryMinutes  = 30;
    private int maxRequestsPerHour  = 3;

    public void setEmailService(EmailService emailService) {
        this.emailService = emailService;
    }

    public void setTokenExpiryMinutes(int minutes) {
        this.tokenExpiryMinutes = minutes;
    }

    public void setMaxRequestsPerHour(int max) {
        this.maxRequestsPerHour = max;
    }

    // ================================================================
    // BƯỚC 1 — Yêu cầu đặt lại mật khẩu
    // ================================================================

    /**
     * Xử lý yêu cầu quên mật khẩu.
     * Luôn trả về true (không tiết lộ email tồn tại hay không).
     */
    public boolean requestReset(String email) {
        try {
            // Dọn token cũ
            tokenRepo.purgeExpired();

            // Tìm user theo email — KHÔNG phân biệt hoa/thường
            UserDTO user = userRepo.findByEmail(email);
            if (user == null) {
                // Trả về true để không tiết lộ email có tồn tại không
                return true;
            }

            // Tạo token
            String token = tokenRepo.createToken(user.getUserId(), tokenExpiryMinutes, maxRequestsPerHour);
            if (token == null) {
                // Vượt giới hạn — vẫn trả về true để không tiết lộ
                return true;
            }

            // Gửi email đặt lại mật khẩu (async)
            if (emailService != null) {
                String name = user.getFullName() != null ? user.getFullName() : user.getUsername();
                emailService.sendPasswordReset(user.getEmail(), name, token);
            }

        } catch (Exception e) {
            // Log lỗi nhưng không để lộ ra ngoài
            System.err.println("[PasswordReset] Lỗi requestReset: " + e.getMessage());
        }
        return true;
    }

    // ================================================================
    // BƯỚC 2 — Xác thực token
    // ================================================================

    /**
     * Kiểm tra token còn hiệu lực.
     * @return true nếu hợp lệ
     */
    public boolean validateToken(String token) {
        if (token == null || token.isBlank()) return false;
        return tokenRepo.isTokenValid(token);
    }

    // ================================================================
    // BƯỚC 3 — Đặt lại mật khẩu mới
    // ================================================================

    /**
     * Đặt lại mật khẩu mới bằng token hợp lệ.
     *
     * @param token       token từ email
     * @param newPassword mật khẩu mới (plain text, sẽ được hash)
     * @return true nếu thành công
     */
    public boolean resetPassword(String token, String newPassword) {
        if (token == null || token.isBlank()) return false;
        if (newPassword == null || newPassword.length() < 6) {
            throw new IllegalArgumentException("Mật khẩu mới phải có ít nhất 6 ký tự.");
        }

        // Lấy userId từ token
        long userId = tokenRepo.findValidUserId(token);
        if (userId <= 0) {
            return false; // token hết hạn hoặc không hợp lệ
        }

        // Hash mật khẩu mới
        String newHash = BCrypt.hashpw(newPassword, BCrypt.gensalt());

        // Cập nhật mật khẩu
        boolean updated = userRepo.updatePassword(userId, newHash);
        if (!updated) return false;

        // Đánh dấu token đã dùng (không dùng lại được)
        tokenRepo.markUsed(token);

        return true;
    }
}
