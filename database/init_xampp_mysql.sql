-- =====================================================================
-- init_xampp_mysql.sql — Vé xe nhanh · Vé xe nhanh
-- Script khoi tao TOAN BO database bus_booking cho XAMPP MySQL
-- =====================================================================
SET NAMES utf8mb4;


-- >>>>>>>>>>>>>>>>>>>> DA\database\01_create_database.sql >>>>>>>>>>>>>>>>>>>>

-- 01_create_database.sql
CREATE DATABASE IF NOT EXISTS `bus_booking` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE `bus_booking`;


-- >>>>>>>>>>>>>>>>>>>> DA\database\02_create_tables.sql >>>>>>>>>>>>>>>>>>>>

-- 02_create_tables.sql
USE `bus_booking`;

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS `boarding_records`;
DROP TABLE IF EXISTS `incidents`;
DROP TABLE IF EXISTS `reviews`;
DROP TABLE IF EXISTS `messages`;
DROP TABLE IF EXISTS `notifications`;
DROP TABLE IF EXISTS `payments`;
DROP TABLE IF EXISTS `seat_holds`;
DROP TABLE IF EXISTS `trip_seat_status`;
DROP TABLE IF EXISTS `booking_details`;
DROP TABLE IF EXISTS `bookings`;
DROP TABLE IF EXISTS `trips`;
DROP TABLE IF EXISTS `routes`;
DROP TABLE IF EXISTS `seats`;
DROP TABLE IF EXISTS `buses`;
DROP TABLE IF EXISTS `drivers`;
DROP TABLE IF EXISTS `customers`;
DROP TABLE IF EXISTS `users`;

-- 1. users
CREATE TABLE `users` (
    `user_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `username` VARCHAR(50) UNIQUE NOT NULL,
    `password_hash` VARCHAR(255) NOT NULL,
    `email` VARCHAR(100) UNIQUE,
    `phone` VARCHAR(20),
    `role` ENUM('ADMIN', 'CUSTOMER', 'DRIVER') NOT NULL,
    `status` ENUM('ACTIVE', 'LOCKED') DEFAULT 'ACTIVE',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. customers
CREATE TABLE `customers` (
    `customer_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id` BIGINT UNIQUE NOT NULL,
    `full_name` VARCHAR(100) NOT NULL,
    `date_of_birth` DATE NULL,
    `address` VARCHAR(255) NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. drivers
CREATE TABLE `drivers` (
    `driver_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id` BIGINT UNIQUE NOT NULL,
    `full_name` VARCHAR(100) NOT NULL,
    `license_number` VARCHAR(50) UNIQUE NOT NULL,
    `license_type` VARCHAR(20) DEFAULT 'D',
    `employment_status` ENUM('ACTIVE', 'INACTIVE') DEFAULT 'ACTIVE'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. buses
CREATE TABLE `buses` (
    `bus_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `plate_number` VARCHAR(20) UNIQUE NOT NULL,
    `bus_type` VARCHAR(50) NOT NULL,
    `total_seats` INT NOT NULL,
    `status` ENUM('ACTIVE', 'MAINTENANCE', 'INACTIVE') DEFAULT 'ACTIVE'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. seats
CREATE TABLE `seats` (
    `seat_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `bus_id` BIGINT NOT NULL,
    `seat_number` VARCHAR(10) NOT NULL,
    `seat_type` ENUM('STANDARD', 'VIP') DEFAULT 'STANDARD',
    UNIQUE KEY `uk_bus_seat` (`bus_id`, `seat_number`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. routes
CREATE TABLE `routes` (
    `route_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `departure` VARCHAR(150) NOT NULL,
    `destination` VARCHAR(150) NOT NULL,
    `distance_km` DECIMAL(10,2) DEFAULT 0,
    `estimated_duration` INT DEFAULT 0,
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. trips
CREATE TABLE `trips` (
    `trip_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `route_id` BIGINT NOT NULL,
    `bus_id` BIGINT NOT NULL,
    `driver_id` BIGINT NULL,
    `departure_time` DATETIME NOT NULL,
    `arrival_time` DATETIME NOT NULL,
    `ticket_price` DECIMAL(12,2) NOT NULL,
    `status` ENUM('SCHEDULED', 'PREPARING', 'DEPARTED', 'ARRIVED', 'COMPLETED', 'CANCELLED') DEFAULT 'SCHEDULED',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. bookings
CREATE TABLE `bookings` (
    `booking_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `booking_code` VARCHAR(30) UNIQUE NOT NULL,
    `customer_id` BIGINT NOT NULL,
    `trip_id` BIGINT NOT NULL,
    `total_amount` DECIMAL(12,2) NOT NULL,
    `status` ENUM('PENDING', 'CONFIRMED', 'CANCELLED', 'EXPIRED') DEFAULT 'PENDING',
    `booked_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    `expires_at` DATETIME NULL,
    `cancelled_at` DATETIME NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9. booking_details
CREATE TABLE `booking_details` (
    `detail_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `booking_id` BIGINT NOT NULL,
    `seat_id` BIGINT NOT NULL,
    `price` DECIMAL(12,2) NOT NULL,
    `status` ENUM('HELD', 'CONFIRMED', 'CANCELLED') DEFAULT 'CONFIRMED',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 10. trip_seat_status
CREATE TABLE `trip_seat_status` (
    `trip_id` BIGINT NOT NULL,
    `seat_id` BIGINT NOT NULL,
    `status` ENUM('AVAILABLE', 'HELD', 'BOOKED') DEFAULT 'AVAILABLE',
    `hold_customer_id` BIGINT NULL,
    `hold_expires_at` DATETIME NULL,
    `booking_detail_id` BIGINT NULL,
    `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`trip_id`, `seat_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 11. seat_holds
CREATE TABLE `seat_holds` (
    `hold_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `trip_id` BIGINT NOT NULL,
    `seat_id` BIGINT NOT NULL,
    `customer_id` BIGINT NOT NULL,
    `booking_id` BIGINT NULL,
    `expires_at` DATETIME NOT NULL,
    `status` ENUM('ACTIVE', 'CONVERTED', 'EXPIRED', 'RELEASED') DEFAULT 'ACTIVE',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 12. payments
CREATE TABLE `payments` (
    `payment_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `booking_id` BIGINT NOT NULL,
    `transaction_code` VARCHAR(100) UNIQUE NOT NULL,
    `provider` VARCHAR(30) NOT NULL,
    `amount` DECIMAL(12,2) NOT NULL,
    `status` ENUM('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED') DEFAULT 'PENDING',
    `provider_transaction_no` VARCHAR(100) NULL,
    `paid_at` DATETIME NULL,
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 13. notifications
CREATE TABLE `notifications` (
    `notification_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id` BIGINT NOT NULL,
    `title` VARCHAR(200) NOT NULL,
    `content` TEXT NOT NULL,
    `is_read` BOOLEAN DEFAULT FALSE,
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 14. messages
CREATE TABLE `messages` (
    `message_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `sender_id` BIGINT NOT NULL,
    `receiver_id` BIGINT NULL,
    `trip_id` BIGINT DEFAULT 0,
    `content` TEXT NOT NULL,
    `sent_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    `status` ENUM('SENT', 'DELIVERED', 'READ') DEFAULT 'SENT'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 15. reviews
CREATE TABLE `reviews` (
    `review_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `customer_id` BIGINT NOT NULL,
    `trip_id` BIGINT NOT NULL,
    `rating` INT NOT NULL,
    `comment` TEXT NULL,
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_customer_trip_review` (`customer_id`, `trip_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 16. incidents
CREATE TABLE `incidents` (
    `incident_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `trip_id` BIGINT NOT NULL,
    `driver_id` BIGINT NOT NULL,
    `description` TEXT NOT NULL,
    `status` ENUM('OPEN', 'PROCESSING', 'RESOLVED') DEFAULT 'OPEN',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    `resolved_at` DATETIME NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 17. boarding_records
CREATE TABLE `boarding_records` (
    `record_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `booking_detail_id` BIGINT UNIQUE NOT NULL,
    `boarded_at` DATETIME NULL,
    `status` ENUM('NOT_BOARDED', 'BOARDED') DEFAULT 'NOT_BOARDED'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET FOREIGN_KEY_CHECKS = 1;


-- >>>>>>>>>>>>>>>>>>>> DA\database\03_create_constraints.sql >>>>>>>>>>>>>>>>>>>>

-- 03_create_constraints.sql
USE `bus_booking`;

SET FOREIGN_KEY_CHECKS = 0;

ALTER TABLE `customers`
    ADD CONSTRAINT `fk_customers_user` FOREIGN KEY (`user_id`) REFERENCES `users`(`user_id`) ON DELETE CASCADE;

ALTER TABLE `drivers`
    ADD CONSTRAINT `fk_drivers_user` FOREIGN KEY (`user_id`) REFERENCES `users`(`user_id`) ON DELETE CASCADE;

ALTER TABLE `seats`
    ADD CONSTRAINT `fk_seats_bus` FOREIGN KEY (`bus_id`) REFERENCES `buses`(`bus_id`) ON DELETE CASCADE;

ALTER TABLE `trips`
    ADD CONSTRAINT `fk_trips_route` FOREIGN KEY (`route_id`) REFERENCES `routes`(`route_id`),
    ADD CONSTRAINT `fk_trips_bus` FOREIGN KEY (`bus_id`) REFERENCES `buses`(`bus_id`),
    ADD CONSTRAINT `fk_trips_driver` FOREIGN KEY (`driver_id`) REFERENCES `drivers`(`driver_id`);

ALTER TABLE `bookings`
    ADD CONSTRAINT `fk_bookings_customer` FOREIGN KEY (`customer_id`) REFERENCES `customers`(`customer_id`),
    ADD CONSTRAINT `fk_bookings_trip` FOREIGN KEY (`trip_id`) REFERENCES `trips`(`trip_id`);

ALTER TABLE `booking_details`
    ADD CONSTRAINT `fk_details_booking` FOREIGN KEY (`booking_id`) REFERENCES `bookings`(`booking_id`) ON DELETE CASCADE,
    ADD CONSTRAINT `fk_details_seat` FOREIGN KEY (`seat_id`) REFERENCES `seats`(`seat_id`);

ALTER TABLE `trip_seat_status`
    ADD CONSTRAINT `fk_tss_trip` FOREIGN KEY (`trip_id`) REFERENCES `trips`(`trip_id`) ON DELETE CASCADE,
    ADD CONSTRAINT `fk_tss_seat` FOREIGN KEY (`seat_id`) REFERENCES `seats`(`seat_id`) ON DELETE CASCADE;

ALTER TABLE `seat_holds`
    ADD CONSTRAINT `fk_holds_trip` FOREIGN KEY (`trip_id`) REFERENCES `trips`(`trip_id`),
    ADD CONSTRAINT `fk_holds_seat` FOREIGN KEY (`seat_id`) REFERENCES `seats`(`seat_id`),
    ADD CONSTRAINT `fk_holds_customer` FOREIGN KEY (`customer_id`) REFERENCES `customers`(`customer_id`);

ALTER TABLE `payments`
    ADD CONSTRAINT `fk_payments_booking` FOREIGN KEY (`booking_id`) REFERENCES `bookings`(`booking_id`);

ALTER TABLE `notifications`
    ADD CONSTRAINT `fk_notif_user` FOREIGN KEY (`user_id`) REFERENCES `users`(`user_id`) ON DELETE CASCADE;

ALTER TABLE `messages`
    ADD CONSTRAINT `fk_messages_sender` FOREIGN KEY (`sender_id`) REFERENCES `users`(`user_id`);

ALTER TABLE `reviews`
    ADD CONSTRAINT `fk_reviews_customer` FOREIGN KEY (`customer_id`) REFERENCES `customers`(`customer_id`),
    ADD CONSTRAINT `fk_reviews_trip` FOREIGN KEY (`trip_id`) REFERENCES `trips`(`trip_id`);

ALTER TABLE `incidents`
    ADD CONSTRAINT `fk_incidents_trip` FOREIGN KEY (`trip_id`) REFERENCES `trips`(`trip_id`),
    ADD CONSTRAINT `fk_incidents_driver` FOREIGN KEY (`driver_id`) REFERENCES `drivers`(`driver_id`);

ALTER TABLE `boarding_records`
    ADD CONSTRAINT `fk_boarding_detail` FOREIGN KEY (`booking_detail_id`) REFERENCES `booking_details`(`detail_id`);

SET FOREIGN_KEY_CHECKS = 1;


-- >>>>>>>>>>>>>>>>>>>> DA\database\04_create_indexes.sql >>>>>>>>>>>>>>>>>>>>

-- 04_create_indexes.sql
USE `bus_booking`;

CREATE INDEX `idx_trips_route_dept` ON `trips` (`route_id`, `departure_time`, `status`);
CREATE INDEX `idx_trips_departure` ON `trips` (`departure_time`);
CREATE INDEX `idx_bookings_customer` ON `bookings` (`customer_id`, `booked_at`);
CREATE INDEX `idx_bookings_trip_status` ON `bookings` (`trip_id`, `status`);
CREATE INDEX `idx_payments_booking` ON `payments` (`booking_id`, `status`);
CREATE INDEX `idx_notifications_user` ON `notifications` (`user_id`, `is_read`);
CREATE INDEX `idx_messages_sender_rec` ON `messages` (`sender_id`, `receiver_id`, `sent_at`);
CREATE INDEX `idx_tss_trip_status` ON `trip_seat_status` (`trip_id`, `status`);
CREATE INDEX `idx_holds_lookup` ON `seat_holds` (`trip_id`, `seat_id`, `status`, `expires_at`);


-- >>>>>>>>>>>>>>>>>>>> DA\database\05_insert_sample_data.sql >>>>>>>>>>>>>>>>>>>>

-- 05_insert_sample_data.sql
USE `bus_booking`;

SET FOREIGN_KEY_CHECKS = 0;

-- 1. Users (BCrypt hash của 'admin123' và '123456')
-- admin123: $2a$10$wE9mN5E9fR4Q1sI0Mv1eOuj0rW8P6x2qE6T/8Vj6z8uU9iM3kG0aG hoặc hash chuẩn
-- Để đảm bảo tương thích 100%, hệ thống hỗ trợ cả BCrypt và SHA-256 fallback
INSERT INTO `users` (`user_id`, `username`, `password_hash`, `email`, `phone`, `role`, `status`) VALUES
(1, 'admin', '$2a$10$7EqJtq98hPqEX7fNZaFWoO.8D/u6Xb6V34L0RcmgVp14D3qE9NqXq', 'admin@vexekhach.vn', '0909123456', 'ADMIN', 'ACTIVE'),
(2, 'khachhang', '$2a$10$7EqJtq98hPqEX7fNZaFWoO.8D/u6Xb6V34L0RcmgVp14D3qE9NqXq', 'vanan@gmail.com', '0987654321', 'CUSTOMER', 'ACTIVE'),
(3, 'khachhang2', '$2a$10$7EqJtq98hPqEX7fNZaFWoO.8D/u6Xb6V34L0RcmgVp14D3qE9NqXq', 'thimai@gmail.com', '0933445566', 'CUSTOMER', 'ACTIVE'),
(4, 'taixe1', '$2a$10$7EqJtq98hPqEX7fNZaFWoO.8D/u6Xb6V34L0RcmgVp14D3qE9NqXq', 'taixe1@vexekhach.vn', '0912345678', 'DRIVER', 'ACTIVE'),
(5, 'taixe2', '$2a$10$7EqJtq98hPqEX7fNZaFWoO.8D/u6Xb6V34L0RcmgVp14D3qE9NqXq', 'taixe2@vexekhach.vn', '0987112233', 'DRIVER', 'ACTIVE');

-- 2. Customers
INSERT INTO `customers` (`customer_id`, `user_id`, `full_name`, `date_of_birth`, `address`) VALUES
(1, 2, 'Nguyễn Văn An', '1995-05-15', '123 Cầu Giấy, Hà Nội'),
(2, 3, 'Trần Thị Mai', '1998-10-20', '456 Lê Lợi, TP. Hồ Chí Minh');

-- 3. Drivers
INSERT INTO `drivers` (`driver_id`, `user_id`, `full_name`, `license_number`, `license_type`, `employment_status`) VALUES
(1, 4, 'Tài Xế Nguyễn Văn Lái', 'GPLX-29-8888', 'FC', 'ACTIVE'),
(2, 5, 'Tài Xế Trần Hoàng Nam', 'GPLX-51-9999', 'E', 'ACTIVE');

-- 4. Buses
INSERT INTO `buses` (`bus_id`, `plate_number`, `bus_type`, `total_seats`, `status`) VALUES
(1, '29B-888.88', 'Giường nằm 34 phòng', 34, 'ACTIVE'),
(2, '51B-123.45', 'Limousine 24 phòng VIP', 24, 'ACTIVE'),
(3, '43B-567.89', 'Ghế ngồi cao cấp 29 chỗ', 29, 'ACTIVE'),
(4, '51B-999.99', 'Giường nằm 34 phòng', 34, 'ACTIVE');

-- 5. Seats cho từng xe
-- Xe 1: 34 ghế (A01..A17, B01..B17)
INSERT INTO `seats` (`bus_id`, `seat_number`, `seat_type`) VALUES
(1, 'A01', 'VIP'), (1, 'A02', 'VIP'), (1, 'A03', 'STANDARD'), (1, 'A04', 'STANDARD'), (1, 'A05', 'STANDARD'),
(1, 'A06', 'STANDARD'), (1, 'A07', 'STANDARD'), (1, 'A08', 'STANDARD'), (1, 'A09', 'STANDARD'), (1, 'A10', 'STANDARD'),
(1, 'A11', 'STANDARD'), (1, 'A12', 'STANDARD'), (1, 'A13', 'STANDARD'), (1, 'A14', 'STANDARD'), (1, 'A15', 'STANDARD'),
(1, 'A16', 'STANDARD'), (1, 'A17', 'STANDARD'),
(1, 'B01', 'VIP'), (1, 'B02', 'VIP'), (1, 'B03', 'STANDARD'), (1, 'B04', 'STANDARD'), (1, 'B05', 'STANDARD'),
(1, 'B06', 'STANDARD'), (1, 'B07', 'STANDARD'), (1, 'B08', 'STANDARD'), (1, 'B09', 'STANDARD'), (1, 'B10', 'STANDARD'),
(1, 'B11', 'STANDARD'), (1, 'B12', 'STANDARD'), (1, 'B13', 'STANDARD'), (1, 'B14', 'STANDARD'), (1, 'B15', 'STANDARD'),
(1, 'B16', 'STANDARD'), (1, 'B17', 'STANDARD');

-- Xe 2: 24 ghế
INSERT INTO `seats` (`bus_id`, `seat_number`, `seat_type`) VALUES
(2, 'VIP01', 'VIP'), (2, 'VIP02', 'VIP'), (2, 'VIP03', 'VIP'), (2, 'VIP04', 'VIP'),
(2, 'VIP05', 'VIP'), (2, 'VIP06', 'VIP'), (2, 'VIP07', 'VIP'), (2, 'VIP08', 'VIP'),
(2, 'VIP09', 'VIP'), (2, 'VIP10', 'VIP'), (2, 'VIP11', 'VIP'), (2, 'VIP12', 'VIP'),
(2, 'VIP13', 'VIP'), (2, 'VIP14', 'VIP'), (2, 'VIP15', 'VIP'), (2, 'VIP16', 'VIP'),
(2, 'VIP17', 'VIP'), (2, 'VIP18', 'VIP'), (2, 'VIP19', 'VIP'), (2, 'VIP20', 'VIP'),
(2, 'VIP21', 'VIP'), (2, 'VIP22', 'VIP'), (2, 'VIP23', 'VIP'), (2, 'VIP24', 'VIP');

-- Xe 3: 29 ghế
INSERT INTO `seats` (`bus_id`, `seat_number`, `seat_type`) VALUES
(3, '01', 'STANDARD'), (3, '02', 'STANDARD'), (3, '03', 'STANDARD'), (3, '04', 'STANDARD'), (3, '05', 'STANDARD'),
(3, '06', 'STANDARD'), (3, '07', 'STANDARD'), (3, '08', 'STANDARD'), (3, '09', 'STANDARD'), (3, '10', 'STANDARD'),
(3, '11', 'STANDARD'), (3, '12', 'STANDARD'), (3, '13', 'STANDARD'), (3, '14', 'STANDARD'), (3, '15', 'STANDARD'),
(3, '16', 'STANDARD'), (3, '17', 'STANDARD'), (3, '18', 'STANDARD'), (3, '19', 'STANDARD'), (3, '20', 'STANDARD'),
(3, '21', 'STANDARD'), (3, '22', 'STANDARD'), (3, '23', 'STANDARD'), (3, '24', 'STANDARD'), (3, '25', 'STANDARD'),
(3, '26', 'STANDARD'), (3, '27', 'STANDARD'), (3, '28', 'STANDARD'), (3, '29', 'STANDARD');

-- 6. Routes
INSERT INTO `routes` (`route_id`, `departure`, `destination`, `distance_km`, `estimated_duration`) VALUES
(1, 'Hà Nội', 'Đà Nẵng', 760.00, 840),
(2, 'Hồ Chí Minh', 'Đà Lạt', 305.00, 360),
(3, 'Đà Nẵng', 'Quy Nhơn', 320.00, 390),
(4, 'Hồ Chí Minh', 'Nha Trang', 430.00, 480),
(5, 'Hà Nội', 'Hồ Chí Minh', 1700.00, 1800),
(6, 'Đà Lạt', 'Hồ Chí Minh', 305.00, 360);

-- 7. Trips (tự động tính ngày trong tương lai để luôn hiển thị khi tra cứu)
INSERT INTO `trips` (`trip_id`, `route_id`, `bus_id`, `driver_id`, `departure_time`, `arrival_time`, `ticket_price`, `status`) VALUES
(1, 1, 1, 1, CONCAT(DATE_ADD(CURDATE(), INTERVAL 1 DAY), ' 19:00:00'), CONCAT(DATE_ADD(CURDATE(), INTERVAL 2 DAY), ' 09:00:00'), 350000.00, 'SCHEDULED'),
(2, 2, 2, 2, CONCAT(DATE_ADD(CURDATE(), INTERVAL 1 DAY), ' 22:30:00'), CONCAT(DATE_ADD(CURDATE(), INTERVAL 2 DAY), ' 05:00:00'), 420000.00, 'SCHEDULED'),
(3, 3, 3, 1, CONCAT(DATE_ADD(CURDATE(), INTERVAL 2 DAY), ' 08:00:00'), CONCAT(DATE_ADD(CURDATE(), INTERVAL 2 DAY), ' 14:30:00'), 220000.00, 'SCHEDULED'),
(4, 4, 1, 2, CONCAT(DATE_ADD(CURDATE(), INTERVAL 2 DAY), ' 21:00:00'), CONCAT(DATE_ADD(CURDATE(), INTERVAL 3 DAY), ' 05:00:00'), 380000.00, 'SCHEDULED'),
(5, 5, 1, 1, CONCAT(DATE_ADD(CURDATE(), INTERVAL 3 DAY), ' 14:00:00'), CONCAT(DATE_ADD(CURDATE(), INTERVAL 4 DAY), ' 20:00:00'), 850000.00, 'SCHEDULED'),
(6, 6, 2, 2, CONCAT(DATE_ADD(CURDATE(), INTERVAL 3 DAY), ' 13:00:00'), CONCAT(DATE_ADD(CURDATE(), INTERVAL 3 DAY), ' 19:00:00'), 420000.00, 'SCHEDULED');

-- 8. Khởi tạo trạng thái ghế ban đầu cho toàn bộ 6 chuyến (Trip 1..6)
INSERT INTO `trip_seat_status` (`trip_id`, `seat_id`, `status`)
SELECT 1, s.seat_id, 'AVAILABLE' FROM `seats` s WHERE s.bus_id = 1;
INSERT INTO `trip_seat_status` (`trip_id`, `seat_id`, `status`)
SELECT 2, s.seat_id, 'AVAILABLE' FROM `seats` s WHERE s.bus_id = 2;
INSERT INTO `trip_seat_status` (`trip_id`, `seat_id`, `status`)
SELECT 3, s.seat_id, 'AVAILABLE' FROM `seats` s WHERE s.bus_id = 3;
INSERT INTO `trip_seat_status` (`trip_id`, `seat_id`, `status`)
SELECT 4, s.seat_id, 'AVAILABLE' FROM `seats` s WHERE s.bus_id = 1;
INSERT INTO `trip_seat_status` (`trip_id`, `seat_id`, `status`)
SELECT 5, s.seat_id, 'AVAILABLE' FROM `seats` s WHERE s.bus_id = 1;
INSERT INTO `trip_seat_status` (`trip_id`, `seat_id`, `status`)
SELECT 6, s.seat_id, 'AVAILABLE' FROM `seats` s WHERE s.bus_id = 2;

-- 9. Mẫu 1 booking đã xác nhận cho Trip 1
INSERT INTO `bookings` (`booking_id`, `booking_code`, `customer_id`, `trip_id`, `total_amount`, `status`, `booked_at`) VALUES
(1, 'TKT-20261123-1001', 1, 1, 350000.00, 'CONFIRMED', '2026-11-23 10:00:00');

-- Ghế A01 của Trip 1 đã được book
INSERT INTO `booking_details` (`detail_id`, `booking_id`, `seat_id`, `price`, `status`)
SELECT 1, 1, s.seat_id, 350000.00, 'CONFIRMED' FROM `seats` s WHERE s.bus_id = 1 AND s.seat_number = 'A01';

UPDATE `trip_seat_status` tss
JOIN `seats` s ON tss.seat_id = s.seat_id
SET tss.status = 'BOOKED', tss.booking_detail_id = 1
WHERE tss.trip_id = 1 AND s.seat_number = 'A01';

-- Boarding record
INSERT INTO `boarding_records` (`record_id`, `booking_detail_id`, `status`) VALUES
(1, 1, 'NOT_BOARDED');

-- Payment record
INSERT INTO `payments` (`payment_id`, `booking_id`, `transaction_code`, `provider`, `amount`, `status`, `provider_transaction_no`, `paid_at`) VALUES
(1, 1, 'TXN-VNPAY-20261123-0001', 'VNPAY_SANDBOX', 350000.00, 'SUCCESS', 'VNP99887766', '2026-11-23 10:05:00');

-- 10. Sample Notifications
INSERT INTO `notifications` (`user_id`, `title`, `content`, `is_read`) VALUES
(2, 'Đặt vé thành công', 'Chúc mừng bạn đã đặt vé thành công mã TKT-20261123-1001 chuyến Hà Nội - Đà Nẵng', FALSE),
(4, 'Phân công chuyến mới', 'Bác tài Nguyễn Văn Lái đã được phân công chuyến 29B-888.88 Hà Nội - Đà Nẵng lúc 19:00', FALSE);

-- 11. Sample Messages
INSERT INTO `messages` (`sender_id`, `receiver_id`, `trip_id`, `content`, `sent_at`, `status`) VALUES
(1, 4, 0, 'Bác tài kiểm tra lịch trình xe 29B-888.88 tối nay nhé', '2026-11-23 09:30:00', 'DELIVERED'),
(4, 1, 0, 'Dạ vâng xe đã sẵn sàng đón khách tại bến ạ!', '2026-11-23 09:35:00', 'READ');

SET FOREIGN_KEY_CHECKS = 1;


-- >>>>>>>>>>>>>>>>>>>> DA\database\08_email_auth_extension.sql >>>>>>>>>>>>>>>>>>>>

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
