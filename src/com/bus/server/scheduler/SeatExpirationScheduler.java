package com.bus.server.scheduler;

import com.bus.common.protocol.ProtocolConstants;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.network.ClientManager;
import com.bus.server.rmi.sync.RmiSyncClient;
import shared.SyncPayload;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Định kỳ quét và giải phóng các ghế giữ chỗ / đơn vé PENDING chờ thanh toán QR đã hết hạn (30 phút).
 * Xử lý cả seat_holds, bookings PENDING trực tiếp và trip_seat_status.
 */
public class SeatExpirationScheduler extends Thread {
    private volatile boolean running = true;

    public SeatExpirationScheduler() {
        super("SeatExpirationScheduler");
        setDaemon(true);
    }

    @Override
    public void run() {
        System.out.println("[SeatExpirationScheduler] Bắt đầu quét đơn/ghế hết hạn giữ chỗ (chu kỳ 2s)...");
        while (running) {
            try {
                Thread.sleep(2000);
                checkAndReleaseExpiredHolds();
            } catch (InterruptedException e) {
                break;
            } catch (Exception e) {
                System.err.println("[SeatExpirationScheduler] Lỗi: " + e.getMessage());
            }
        }
    }

    private void checkAndReleaseExpiredHolds() {
        List<SyncPayload> expiredPayloads = new ArrayList<>();
        Set<Long> affectedTrips = new LinkedHashSet<>();
        boolean hasExpiredBookings = false;
        boolean hasExpiredSeats = false;

        try (Connection conn = DatabaseConnection.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT hold_id, trip_id, seat_id FROM seat_holds WHERE status = 'ACTIVE' AND expires_at < NOW()");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    expiredPayloads.add(new SyncPayload()
                            .put("holdId", rs.getLong("hold_id"))
                            .put("tripId", rs.getLong("trip_id"))
                            .put("seatId", rs.getLong("seat_id")));
                    affectedTrips.add(rs.getLong("trip_id"));
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT trip_id FROM bookings WHERE status = 'PENDING' AND expires_at IS NOT NULL AND expires_at < NOW()");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hasExpiredBookings = true;
                    affectedTrips.add(rs.getLong("trip_id"));
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT trip_id FROM trip_seat_status WHERE status = 'HELD' AND hold_expires_at IS NOT NULL AND hold_expires_at < NOW()");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hasExpiredSeats = true;
                    affectedTrips.add(rs.getLong("trip_id"));
                }
            }
        } catch (Exception e) {
            return;
        }

        if (expiredPayloads.isEmpty() && !hasExpiredBookings && !hasExpiredSeats) {
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // 1. Cập nhật seat_holds sang EXPIRED
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE seat_holds SET status = 'EXPIRED' WHERE status = 'ACTIVE' AND expires_at < NOW()")) {
                    ps.executeUpdate();
                }

                // 2. Cập nhật bookings PENDING quá hạn sang EXPIRED
                int expiredBookingCount;
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE bookings SET status = 'EXPIRED' WHERE status = 'PENDING' AND expires_at IS NOT NULL AND expires_at < NOW()")) {
                    expiredBookingCount = ps.executeUpdate();
                }

                // 3. Đánh dấu chi tiết vé & payment PENDING của đơn hết hạn sang CANCELLED / FAILED
                if (expiredBookingCount > 0 || hasExpiredBookings) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE booking_details bd JOIN bookings b ON bd.booking_id = b.booking_id " +
                            "SET bd.status = 'CANCELLED' WHERE b.status = 'EXPIRED' AND bd.status = 'HELD'")) {
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE payments p JOIN bookings b ON p.booking_id = b.booking_id " +
                            "SET p.status = 'FAILED' WHERE b.status = 'EXPIRED' AND p.status = 'PENDING'")) {
                        ps.executeUpdate();
                    }
                }

                // 4. Giải phóng ghế HELD quá hạn về AVAILABLE (không chạm ghế BOOKED của PAY_ON_BOARD / QR đã trả!)
                int freedSeats;
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE trip_seat_status SET status = 'AVAILABLE', hold_customer_id = NULL, hold_expires_at = NULL, booking_detail_id = NULL " +
                        "WHERE status = 'HELD' AND hold_expires_at IS NOT NULL AND hold_expires_at < NOW()")) {
                    freedSeats = ps.executeUpdate();
                }

                conn.commit();

                if (!expiredPayloads.isEmpty()) {
                    RmiSyncClient.pushUpdate("SEAT_EXPIRE_BATCH", new ArrayList<>(expiredPayloads));
                }
                for (Long tripId : affectedTrips) {
                    ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
                    RmiSyncClient.notifySeatChanged(tripId, "SEAT_EXPIRED");
                }
                if (expiredBookingCount > 0 || freedSeats > 0) {
                    System.out.println("[SeatExpirationScheduler] Hết hạn " + expiredBookingCount + " đơn PENDING, giải phóng " + freedSeats + " ghế về AVAILABLE.");
                }
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void shutdown() {
        running = false;
        interrupt();
    }
}
