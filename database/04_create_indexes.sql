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
