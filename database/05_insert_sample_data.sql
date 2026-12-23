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
