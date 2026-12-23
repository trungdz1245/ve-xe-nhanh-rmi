package com.bus.spring.email;

import com.bus.common.dto.BookingDTO;
import com.bus.server.database.DatabaseConnection;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.math.BigDecimal;
import java.sql.*;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.logging.Logger;

/**
 * Dịch vụ gửi email tự động (async) cho BusTicketBooking.
 *
 * Thiết kế:
 *  - Toàn bộ phương thức gửi chạy bất đồng bộ (@Async) → không block luồng nghiệp vụ.
 *  - Mỗi lần gửi ghi log vào bảng email_logs (MySQL) → theo dõi trạng thái.
 *  - Chống gửi trùng: chỉ kiểm tra status='SENT' (FAILED được retry bình thường).
 *  - Nếu SMTP chưa cấu hình → log WARNING rõ, không ghi FAILED vào DB (sẽ retry lần sau).
 *  - Nếu gửi thất bại thật (lỗi mạng, timeout) → ghi FAILED + to_email đầy đủ.
 *  - app.mail.enabled=false → dry-run, chỉ log console, không thật sự gửi.
 */
@Service
public class EmailService {

    private static final Logger log = Logger.getLogger(EmailService.class.getName());
    private static final java.util.Set<String> IN_FLIGHT_KEYS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    @Value("${spring.mail.username:}")
    private String smtpUsername;

    @Value("${app.mail.from:noreply@vexenhanh.vn}")
    private String fromAddress;

    @Value("${app.mail.from-name:Vé xe nhanh}")
    private String fromName;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    @Value("${app.mail.enabled:true}")
    private boolean mailEnabled;

    public EmailService(JavaMailSender mailSender, TemplateEngine templateEngine) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
    }

    // =========================================================================
    // 1. EMAIL XÁC NHẬN VÉ SAU THANH TOÁN THÀNH CÔNG
    // =========================================================================

    @Async
    public void sendBookingConfirmation(BookingDTO booking, String customerEmail) {
        if (customerEmail == null || customerEmail.isBlank()) {
            log.warning("[Email] Bỏ qua gửi xác nhận vé #" + booking.getBookingCode()
                    + ": không có email khách hàng.");
            return;
        }

        boolean isPayOnBoard = "PAY_ON_BOARD".equalsIgnoreCase(booking.getPaymentProvider())
                && !"SUCCESS".equalsIgnoreCase(booking.getPaymentStatus());
        String idempKey = (isPayOnBoard ? "BOOKING_POB_" : "BOOKING_CONFIRM_") + booking.getBookingId();
        if (alreadySent(idempKey) || !IN_FLIGHT_KEYS.add(idempKey)) {
            log.info("[Email] Đã gửi hoặc đang gửi xác nhận vé trước đó, bỏ qua: " + idempKey);
            return;
        }

        try {
            Context ctx = new Context(new Locale("vi", "VN"));
            ctx.setVariable("booking",              booking);
            ctx.setVariable("customerEmail",        customerEmail);
            ctx.setVariable("totalAmountFormatted", formatVND(booking.getTotalAmount()));
            ctx.setVariable("isPayOnBoard",         isPayOnBoard);
            ctx.setVariable("paymentMethodText",    isPayOnBoard ? "Thanh toán khi lên xe" : "Thanh toán trực tiếp QR");
            ctx.setVariable("paymentStatusText",    isPayOnBoard ? "Chưa thu tiền (Trả khi lên xe)" : "✓ Đã thanh toán thành công");
            ctx.setVariable("baseUrl",              baseUrl);

            String subject = isPayOnBoard
                    ? "💵 Đặt vé thành công (Trả khi lên xe) – Mã vé: " + booking.getBookingCode()
                    : "✅ Xác nhận đặt vé & thanh toán thành công – Mã vé: " + booking.getBookingCode();
            String html    = templateEngine.process("email/booking-confirmation", ctx);
            send(customerEmail, subject, html, idempKey);

        } catch (Exception e) {
            log.severe("[Email] Lỗi gửi xác nhận vé #" + booking.getBookingCode() + ": " + e.getMessage());
            markFailed(idempKey, customerEmail, e.getMessage());
        } finally {
            IN_FLIGHT_KEYS.remove(idempKey);
        }
    }

    // =========================================================================
    // 1B. EMAIL THÔNG BÁO GIỮ GHẾ QR 30 PHÚT & NHẮC THANH TOÁN (CÒN 20P / 5P)
    // =========================================================================

    @Async
    public void sendQrPaymentCreated(BookingDTO booking, String customerEmail) {
        sendQrReminderInternal(
                booking, customerEmail,
                "QR_CREATED_" + booking.getBookingId(),
                "info",
                "⏱ Đang giữ ghế 30 phút",
                "Đơn vé đã được tạo – Vui lòng thanh toán QR",
                "Hệ thống đang giữ ghế riêng cho bạn trong 30 phút. Quét mã QR thanh toán để nhận vé điện tử chính thức.",
                "~30 phút",
                "⏱ Giữ ghế QR 30 phút – Mã vé: " + booking.getBookingCode()
        );
    }

    @Async
    public void sendQrPaymentReminder(BookingDTO booking, String customerEmail, int bucketMinutes, long actualMinutesLeft) {
        boolean urgent = bucketMinutes <= 5;
        String label = actualMinutesLeft <= 1 ? "< 1 phút" : ("~" + actualMinutesLeft + " phút");
        sendQrReminderInternal(
                booking, customerEmail,
                "QR_REMIND_" + bucketMinutes + "M_" + booking.getBookingId(),
                urgent ? "danger" : "warn",
                urgent ? "🚨 Sắp hết hạn giữ ghế" : "⏰ Nhắc thanh toán QR",
                urgent ? "Chỉ còn " + label + " để hoàn tất thanh toán!" : "Đơn vé của bạn còn khoảng " + label + " chờ thanh toán QR",
                urgent
                        ? "Đơn vé sẽ tự động hủy và mở bán lại ghế ngay khi hết hạn 30 phút. Vui lòng thanh toán QR ngay để giữ chỗ."
                        : "Bạn vẫn chưa hoàn tất thanh toán QR. Hãy thanh toán sớm hoặc chuyển sang 'Thanh toán khi lên xe' để giữ chắc ghế ngồi.",
                label,
                (urgent ? "🚨 Còn " + label + " hết hạn giữ ghế – " : "⏰ Nhắc thanh toán QR (còn " + label + ") – ") + booking.getBookingCode()
        );
    }

    private void sendQrReminderInternal(BookingDTO booking, String customerEmail, String idempKey,
                                        String urgencyLevel, String badgeText, String headline,
                                        String subText, String remainingLabel, String subject) {
        if (booking == null || customerEmail == null || customerEmail.isBlank()) return;
        if (alreadySent(idempKey) || !IN_FLIGHT_KEYS.add(idempKey)) return;
        try {
            Context ctx = new Context(new Locale("vi", "VN"));
            ctx.setVariable("booking",              booking);
            ctx.setVariable("customerEmail",        customerEmail);
            ctx.setVariable("totalAmountFormatted", formatVND(booking.getTotalAmount()));
            ctx.setVariable("urgencyLevel",         urgencyLevel);
            ctx.setVariable("badgeText",            badgeText);
            ctx.setVariable("headline",             headline);
            ctx.setVariable("subText",              subText);
            ctx.setVariable("remainingLabel",       remainingLabel);
            ctx.setVariable("payUrl",               baseUrl + "/booking.html?bookingId=" + booking.getBookingId());
            ctx.setVariable("baseUrl",              baseUrl);

            String html = templateEngine.process("email/qr-payment-reminder", ctx);
            send(customerEmail, subject, html, idempKey);
        } catch (Exception e) {
            log.severe("[Email] Lỗi gửi nhắc thanh toán QR #" + booking.getBookingCode() + ": " + e.getMessage());
            markFailed(idempKey, customerEmail, e.getMessage());
        } finally {
            IN_FLIGHT_KEYS.remove(idempKey);
        }
    }

    // =========================================================================
    // 1C. EMAIL NHẮC LỊCH KHỞI HÀNH TRƯỚC 2 GIỜ
    // =========================================================================

    @Async
    public void sendTripDepartureReminder(BookingDTO booking, String customerEmail, long minutesUntilDeparture) {
        if (booking == null || customerEmail == null || customerEmail.isBlank()) return;
        String idempKey = "TRIP_REMIND_2H_" + booking.getBookingId();
        if (alreadySent(idempKey) || !IN_FLIGHT_KEYS.add(idempKey)) return;

        try {
            boolean isPayOnBoard = "PAY_ON_BOARD".equalsIgnoreCase(booking.getPaymentProvider())
                    && !"SUCCESS".equalsIgnoreCase(booking.getPaymentStatus());
            String remText;
            if (minutesUntilDeparture >= 90) remText = "2 giờ";
            else if (minutesUntilDeparture >= 55) remText = "1 giờ";
            else remText = Math.max(1, minutesUntilDeparture) + " phút";

            Context ctx = new Context(new Locale("vi", "VN"));
            ctx.setVariable("booking",              booking);
            ctx.setVariable("customerEmail",        customerEmail);
            ctx.setVariable("totalAmountFormatted", formatVND(booking.getTotalAmount()));
            ctx.setVariable("isPayOnBoard",         isPayOnBoard);
            ctx.setVariable("remainingText",        remText);
            ctx.setVariable("baseUrl",              baseUrl);

            String subject = "🕒 Nhắc lịch đi: " + booking.getDeparture() + " → " + booking.getDestination()
                    + " khởi hành lúc " + booking.getDepartureTime() + " (" + booking.getBookingCode() + ")";
            String html = templateEngine.process("email/trip-departure-reminder", ctx);
            send(customerEmail, subject, html, idempKey);
        } catch (Exception e) {
            log.severe("[Email] Lỗi gửi nhắc lịch đi #" + booking.getBookingCode() + ": " + e.getMessage());
            markFailed(idempKey, customerEmail, e.getMessage());
        } finally {
            IN_FLIGHT_KEYS.remove(idempKey);
        }
    }

    // =========================================================================
    // 2. EMAIL XÁC NHẬN HỦY VÉ
    // =========================================================================

    @Async
    public void sendBookingCancellation(BookingDTO booking, String customerEmail) {
        if (customerEmail == null || customerEmail.isBlank()) {
            log.warning("[Email] Bỏ qua gửi thông báo hủy vé #" + booking.getBookingCode()
                    + ": không có email.");
            return;
        }

        String idempKey = "BOOKING_CANCEL_" + booking.getBookingId();
        if (alreadySent(idempKey)) return;

        try {
            Context ctx = new Context(new Locale("vi", "VN"));
            ctx.setVariable("booking",             booking);
            ctx.setVariable("totalAmountFormatted",formatVND(booking.getTotalAmount()));
            ctx.setVariable("baseUrl",             baseUrl);

            String subject = "🚫 Xác nhận hủy vé – Mã vé: " + booking.getBookingCode();
            String html    = templateEngine.process("email/booking-cancellation", ctx);
            send(customerEmail, subject, html, idempKey);

        } catch (Exception e) {
            log.severe("[Email] Lỗi gửi hủy vé #" + booking.getBookingCode() + ": " + e.getMessage());
            markFailed(idempKey, customerEmail, e.getMessage());
        }
    }

    // =========================================================================
    // 3. EMAIL XÁC NHẬN ĐỔI VÉ
    // =========================================================================

    @Async
    public void sendBookingExchange(BookingDTO oldBooking, BookingDTO newBooking,
                                    String customerEmail, BigDecimal priceDiff) {
        if (customerEmail == null || customerEmail.isBlank()) return;

        String idempKey = "BOOKING_EXCHANGE_" + oldBooking.getBookingId() + "_" + newBooking.getBookingId();
        if (alreadySent(idempKey)) return;

        try {
            Context ctx = new Context(new Locale("vi", "VN"));
            ctx.setVariable("oldBooking",          oldBooking);
            ctx.setVariable("newBooking",          newBooking);
            ctx.setVariable("priceDiff",           priceDiff != null ? priceDiff : BigDecimal.ZERO);
            ctx.setVariable("priceDiffFormatted",  formatVND(priceDiff != null ? priceDiff.abs() : BigDecimal.ZERO));
            ctx.setVariable("isExtraPay",          priceDiff != null && priceDiff.compareTo(BigDecimal.ZERO) > 0);
            ctx.setVariable("isRefund",            priceDiff != null && priceDiff.compareTo(BigDecimal.ZERO) < 0);
            ctx.setVariable("baseUrl",             baseUrl);

            String subject = "🔄 Xác nhận đổi vé thành công – Mã vé mới: " + newBooking.getBookingCode();
            String html    = templateEngine.process("email/booking-exchange", ctx);
            send(customerEmail, subject, html, idempKey);

        } catch (Exception e) {
            log.severe("[Email] Lỗi gửi xác nhận đổi vé: " + e.getMessage());
            markFailed(idempKey, customerEmail, e.getMessage());
        }
    }

    // =========================================================================
    // 4. EMAIL ĐẶT LẠI MẬT KHẨU
    // =========================================================================

    @Async
    public void sendPasswordReset(String toEmail, String fullName, String resetToken) {
        if (toEmail == null || toEmail.isBlank()) return;

        String idempKey = "PWD_RESET_" + resetToken;
        if (alreadySent(idempKey)) return;

        try {
            String resetUrl = baseUrl + "/reset-password.html?token=" + resetToken;

            Context ctx = new Context(new Locale("vi", "VN"));
            ctx.setVariable("fullName",   fullName);
            ctx.setVariable("resetUrl",   resetUrl);
            ctx.setVariable("resetToken", resetToken);
            ctx.setVariable("baseUrl",    baseUrl);

            String subject = "🔑 Yêu cầu đặt lại mật khẩu – Vé xe nhanh";
            String html    = templateEngine.process("email/password-reset", ctx);
            send(toEmail, subject, html, idempKey);

        } catch (Exception e) {
            log.severe("[Email] Lỗi gửi email đặt lại mật khẩu tới " + toEmail + ": " + e.getMessage());
            markFailed(idempKey, toEmail, e.getMessage());
        }
    }

    // =========================================================================
    // PRIVATE HELPERS
    // =========================================================================

    /**
     * Kiểm tra SMTP đã cấu hình (username không trống).
     */
    private boolean isSmtpConfigured() {
        return smtpUsername != null && !smtpUsername.isBlank();
    }

    /**
     * Gửi email HTML thực tế.
     *  - mailEnabled=false  → dry-run, ghi SENT, không gửi thật.
     *  - SMTP chưa cấu hình → chỉ log WARNING, KHÔNG ghi vào email_logs
     *                          (để retry được vào lần sau khi đã cấu hình SMTP).
     *  - Gửi thành công     → ghi SENT.
     *  - Lỗi thật           → ném exception để caller ghi FAILED.
     */
    private void send(String to, String subject, String htmlBody, String idempKey) throws Exception {
        if (!mailEnabled) {
            log.info("[Email][DRY-RUN] app.mail.enabled=false → không gửi thật."
                    + " To=" + to + " | Subject=" + subject);
            markSent(idempKey, to);
            return;
        }

        if (!isSmtpConfigured()) {
            // SMTP chưa cấu hình — đây là trạng thái bình thường khi dev/test
            // KHÔNG ghi FAILED vào DB để lần sau (khi đã set MAIL_USERNAME) có thể retry
            log.warning("[Email] SMTP chưa cấu hình (MAIL_USERNAME trống)."
                    + " Email CHƯA được gửi: " + subject
                    + " → To: " + to
                    + "\n         Để gửi email thật, đặt biến môi trường:"
                    + "\n           MAIL_USERNAME=your@gmail.com"
                    + "\n           MAIL_PASSWORD=your_app_password"
                    + "\n         (Gmail cần App Password, không phải mật khẩu thường)");
            return;
        }

        // Thực sự gửi
        MimeMessage msg = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
        helper.setFrom(fromAddress, fromName);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(htmlBody, true);
        mailSender.send(msg);

        log.info("[Email] ✅ Gửi thành công → " + to + " | " + subject);
        markSent(idempKey, to);
    }

    /**
     * Chỉ kiểm tra đã gửi THÀNH CÔNG chưa.
     * FAILED không chặn retry (SMTP có thể được cấu hình sau).
     */
    private boolean alreadySent(String idempKey) {
        String sql = "SELECT 1 FROM email_logs WHERE idempotency_key = ? AND status = 'SENT' LIMIT 1";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, idempKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (Exception e) {
            return false; // Bảng chưa tồn tại → cho phép gửi
        }
    }

    private void markSent(String idempKey, String toEmail) {
        writeLog(idempKey, toEmail, "SENT", null);
    }

    private void markFailed(String idempKey, String toEmail, String errorMsg) {
        // Dùng ON DUPLICATE KEY UPDATE để cập nhật nếu đã có bản ghi trước đó
        writeLog(idempKey, toEmail, "FAILED", errorMsg);
    }

    private void writeLog(String idempKey, String toEmail, String status, String errorMsg) {
        String sql = "INSERT INTO email_logs"
                   + " (idempotency_key, to_email, status, error_message, sent_at)"
                   + " VALUES (?, ?, ?, ?, NOW())"
                   + " ON DUPLICATE KEY UPDATE to_email=VALUES(to_email), status=VALUES(status),"
                   + " error_message=VALUES(error_message), sent_at=NOW()";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, idempKey);
            ps.setString(2, toEmail);
            ps.setString(3, status);
            ps.setString(4, errorMsg);
            ps.executeUpdate();
        } catch (Exception e) {
            log.warning("[Email] Không thể ghi email_logs: " + e.getMessage());
        }
    }

    private String formatVND(BigDecimal amount) {
        if (amount == null) return "0 ₫";
        NumberFormat nf = NumberFormat.getInstance(new Locale("vi", "VN"));
        return nf.format(amount) + " ₫";
    }
}
