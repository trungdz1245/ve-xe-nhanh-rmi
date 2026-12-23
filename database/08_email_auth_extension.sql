-- 08_email_auth_extension.sql
-- Bổ sung bảng email_logs và password_reset_tokens cho MySQL / XAMPP
USE `bus_booking`;

CREATE TABLE IF NOT EXISTS `email_logs` (
    `log_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `idempotency_key` VARCHAR(150) UNIQUE NOT NULL,
    `to_email` VARCHAR(150),
    `status` ENUM('PENDING', 'SENT', 'FAILED') NOT NULL DEFAULT 'PENDING',
    `error_message` TEXT,
    `sent_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX `idx_email_logs_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `password_reset_tokens` (
    `token_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id` BIGINT NOT NULL,
    `token` VARCHAR(128) UNIQUE NOT NULL,
    `expires_at` DATETIME NOT NULL,
    `used` TINYINT(1) NOT NULL DEFAULT 0,
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX `idx_prt_user` (`user_id`),
    INDEX `idx_prt_expires` (`expires_at`),
    CONSTRAINT `fk_prt_user` FOREIGN KEY (`user_id`) REFERENCES `users`(`user_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Bổ sung cột idempotency_key & ràng buộc UNIQUE chống trùng vé ở tầng DB
ALTER TABLE `bookings` ADD COLUMN `idempotency_key` VARCHAR(120) NULL UNIQUE;
ALTER TABLE `booking_details` ADD UNIQUE KEY `uk_bd_booking_seat` (`booking_id`, `seat_id`);
CREATE INDEX `idx_tss_hold_exp` ON `trip_seat_status` (`status`, `hold_expires_at`);
