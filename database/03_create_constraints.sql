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
