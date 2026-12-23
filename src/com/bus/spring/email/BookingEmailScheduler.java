package com.bus.spring.email;

import com.bus.common.dto.BookingDTO;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.repository.BookingRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.logging.Logger;

/**
 * Lập lịch gửi email nhắc nhở tự động cho Vé xe nhanh (chạy mỗi 30 giây):
 *  1. Đơn QR PENDING còn <= 20 phút (> 5 phút) -> nhắc thanh toán lần 1 (QR_REMIND_20M_<id>)
 *  2. Đơn QR PENDING còn <= 5 phút (> 0 giây)  -> nhắc thanh toán khẩn (QR_REMIND_5M_<id>)
 *  3. Đơn CONFIRMED sắp xuất bến trong vòng 2 giờ (<= 120 phút, > 0 giây) -> nhắc lịch đi (TRIP_REMIND_2H_<id>)
 *
 * Dùng bảng email_logs (idempotency_key + status='SENT') để đảm bảo không bao giờ gửi trùng.
 */
@Component
public class BookingEmailScheduler {

    private static final Logger log = Logger.getLogger(BookingEmailScheduler.class.getName());

    private final EmailService emailService;
    private final BookingRepository bookingRepository = new BookingRepository();

    public BookingEmailScheduler(EmailService emailService) {
        this.emailService = emailService;
    }

    @Scheduled(fixedDelay = 30000, initialDelay = 10000)
    public void runReminders() {
        checkQrPaymentReminders();
        checkTripDepartureReminders();
    }

    private void checkQrPaymentReminders() {
        // Nhắc còn <= 5 phút (khẩn cấp) và còn (5, 20] phút (sau 10 phút đặt mà chưa trả)
        String sql = "SELECT b.booking_id, " +
                "COALESCE(NULLIF(b.notify_email, ''), u.email) AS target_email, " +
                "TIMESTAMPDIFF(SECOND, NOW(), b.expires_at) AS secs_left " +
                "FROM bookings b " +
                "JOIN customers c ON b.customer_id = c.customer_id " +
                "JOIN users u ON c.user_id = u.user_id " +
                "WHERE b.status = 'PENDING' " +
                "AND b.expires_at IS NOT NULL " +
                "AND b.expires_at > NOW() " +
                "AND TIMESTAMPDIFF(SECOND, NOW(), b.expires_at) <= 1200";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                long bookingId = rs.getLong("booking_id");
                String email = rs.getString("target_email");
                long secsLeft = rs.getLong("secs_left");
                if (email == null || email.isBlank() || secsLeft <= 0) continue;

                int bucket = secsLeft <= 300 ? 5 : 20;
                long minsLeft = Math.max(1, (secsLeft + 59) / 60);
                String key = "QR_REMIND_" + bucket + "M_" + bookingId;
                if (hasAlreadySent(conn, key)) continue;

                BookingDTO dto = bookingRepository.findById(bookingId);
                if (dto != null && dto.getStatus() == com.bus.common.enums.BookingStatus.PENDING) {
                    log.info("[EmailScheduler] Gửi nhắc thanh toán QR (" + bucket + "p) cho " + dto.getBookingCode() + " → " + email);
                    emailService.sendQrPaymentReminder(dto, email, bucket, minsLeft);
                }
            }
        } catch (Exception e) {
            log.warning("[EmailScheduler] Lỗi quét nhắc QR: " + e.getMessage());
        }
    }

    private void checkTripDepartureReminders() {
        // Nhắc lịch đi trước giờ xuất bến 2 giờ (0 < secs_to_depart <= 7200)
        String sql = "SELECT b.booking_id, " +
                "COALESCE(NULLIF(b.notify_email, ''), u.email) AS target_email, " +
                "TIMESTAMPDIFF(SECOND, NOW(), t.departure_time) AS secs_left " +
                "FROM bookings b " +
                "JOIN trips t ON b.trip_id = t.trip_id " +
                "JOIN customers c ON b.customer_id = c.customer_id " +
                "JOIN users u ON c.user_id = u.user_id " +
                "WHERE b.status = 'CONFIRMED' " +
                "AND t.status != 'CANCELLED' " +
                "AND t.departure_time > NOW() " +
                "AND TIMESTAMPDIFF(SECOND, NOW(), t.departure_time) <= 7200";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                long bookingId = rs.getLong("booking_id");
                String email = rs.getString("target_email");
                long secsLeft = rs.getLong("secs_left");
                if (email == null || email.isBlank() || secsLeft <= 0) continue;

                String key = "TRIP_REMIND_2H_" + bookingId;
                if (hasAlreadySent(conn, key)) continue;

                BookingDTO dto = bookingRepository.findById(bookingId);
                if (dto != null && dto.getStatus() == com.bus.common.enums.BookingStatus.CONFIRMED) {
                    long minsLeft = Math.max(1, (secsLeft + 59) / 60);
                    log.info("[EmailScheduler] Gửi nhắc lịch xuất bến 2h cho " + dto.getBookingCode() + " → " + email);
                    emailService.sendTripDepartureReminder(dto, email, minsLeft);
                }
            }
        } catch (Exception e) {
            log.warning("[EmailScheduler] Lỗi quét nhắc lịch đi: " + e.getMessage());
        }
    }

    private boolean hasAlreadySent(Connection conn, String idempKey) {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM email_logs WHERE idempotency_key = ? AND status = 'SENT' LIMIT 1")) {
            ps.setString(1, idempKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (Exception e) {
            return false;
        }
    }
}
