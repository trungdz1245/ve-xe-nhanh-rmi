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
