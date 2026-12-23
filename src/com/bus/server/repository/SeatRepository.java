package com.bus.server.repository;

import com.bus.common.dto.SeatDTO;
import com.bus.common.enums.SeatStatus;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.rmi.sync.RmiSyncClient;
import shared.SyncPayload;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class SeatRepository {

    public List<SeatDTO> getTripSeatStatus(long tripId) {
        List<SeatDTO> list = new ArrayList<>();
        String sql = "SELECT s.seat_id, s.bus_id, s.seat_number, s.seat_type, tss.status " +
                "FROM trip_seat_status tss " +
                "JOIN seats s ON tss.seat_id = s.seat_id " +
                "WHERE tss.trip_id = ? " +
                "ORDER BY s.seat_number ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, tripId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new SeatDTO(
                            rs.getLong("seat_id"),
                            rs.getLong("bus_id"),
                            rs.getString("seat_number"),
                            rs.getString("seat_type"),
                            SeatStatus.valueOf(rs.getString("status"))
                    ));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public void initTripSeats(Connection conn, long tripId, long busId) throws SQLException {
        String sql = "INSERT INTO trip_seat_status (trip_id, seat_id, status) " +
                "SELECT ?, seat_id, 'AVAILABLE' FROM seats WHERE bus_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, tripId);
            ps.setLong(2, busId);
            ps.executeUpdate();
        }
    }

    public void generateSeatsForBus(Connection conn, long busId, int totalSeats) throws SQLException {
        String sql = "INSERT INTO seats (bus_id, seat_number, seat_type) VALUES (?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 1; i <= totalSeats; i++) {
                String seatNum;
                String type = (i <= 4) ? "VIP" : "STANDARD";
                if (totalSeats >= 12) {
                    int half = (totalSeats + 1) / 2;
                    seatNum = (i <= half) ? String.format("A%02d", i) : String.format("B%02d", i - half);
                } else {
                    seatNum = String.format("%02d", i);
                }
                ps.setLong(1, busId);
                ps.setString(2, seatNum);
                ps.setString(3, type);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    public List<SeatDTO> findSeatsByBusId(Connection conn, long busId) throws SQLException {
        List<SeatDTO> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT seat_id, bus_id, seat_number, seat_type FROM seats WHERE bus_id = ?")) {
            ps.setLong(1, busId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    SeatDTO s = new SeatDTO();
                    s.setSeatId(rs.getLong("seat_id"));
                    s.setBusId(rs.getLong("bus_id"));
                    s.setSeatNumber(rs.getString("seat_number"));
                    s.setSeatType(rs.getString("seat_type"));
                    list.add(s);
                }
            }
        }
        return list;
    }

    /**
     * Khóa dòng ghế bằng SELECT ... FOR UPDATE trong transaction và dùng đồng hồ Database (NOW())
     * để chống xung đột đặt trùng giữa nhiều Server (Server A & Server B) dù lệch đồng hồ máy.
     * Lưu ý: Không đẩy sự kiện RMI ở đây để tránh gửi thông báo ảo nếu transaction bị rollback;
     * việc thông báo RMI sẽ được thực hiện sau conn.commit() tại tầng Service.
     */
    public boolean lockAndHoldSeat(Connection conn, long tripId, long seatId, long customerId, int holdSeconds) throws SQLException {
        String checkSql = "SELECT status, hold_customer_id, booking_detail_id, " +
                "(hold_expires_at IS NOT NULL AND hold_expires_at < NOW()) AS is_expired " +
                "FROM trip_seat_status WHERE trip_id = ? AND seat_id = ? FOR UPDATE";
        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            ps.setLong(1, tripId);
            ps.setLong(2, seatId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return false;
                String status = rs.getString("status");
                long holdCustId = rs.getLong("hold_customer_id");
                long bdId = rs.getLong("booking_detail_id");
                boolean noActiveBooking = rs.wasNull() || bdId <= 0;
                boolean isExpired = rs.getBoolean("is_expired");

                boolean isAvailable = "AVAILABLE".equals(status);
                boolean isMyUnbookedHold = "HELD".equals(status) && holdCustId == customerId && noActiveBooking;
                boolean isExpiredHold = "HELD".equals(status) && isExpired;

                if (!isAvailable && !isMyUnbookedHold && !isExpiredHold) {
                    return false;
                }
            }
        }

        // Cập nhật có điều kiện nguyên tử (Atomic Conditional Update) dùng đồng hồ DB chung
        String updateSql = "UPDATE trip_seat_status SET status = 'HELD', hold_customer_id = ?, " +
                "hold_expires_at = DATE_ADD(NOW(), INTERVAL ? SECOND), booking_detail_id = NULL " +
                "WHERE trip_id = ? AND seat_id = ? AND (" +
                "  status = 'AVAILABLE' OR " +
                "  (status = 'HELD' AND hold_expires_at IS NOT NULL AND hold_expires_at < NOW()) OR " +
                "  (status = 'HELD' AND hold_customer_id = ? AND booking_detail_id IS NULL)" +
                ")";
        try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
            ps.setLong(1, customerId);
            ps.setInt(2, holdSeconds);
            ps.setLong(3, tripId);
            ps.setLong(4, seatId);
            ps.setLong(5, customerId);
            if (ps.executeUpdate() != 1) {
                return false;
            }
        }

        // Lưu bản ghi vào seat_holds theo đồng hồ DB
        String holdRecordSql = "INSERT INTO seat_holds (trip_id, seat_id, customer_id, expires_at, status) " +
                "VALUES (?, ?, ?, DATE_ADD(NOW(), INTERVAL ? SECOND), 'ACTIVE')";
        try (PreparedStatement ps = conn.prepareStatement(holdRecordSql)) {
            ps.setLong(1, tripId);
            ps.setLong(2, seatId);
            ps.setLong(3, customerId);
            ps.setInt(4, holdSeconds);
            ps.executeUpdate();
        }

        return true;
    }

    public boolean releaseSeat(Connection conn, long tripId, long seatId, long customerId) throws SQLException {
        boolean changed = false;
        String sql = "UPDATE trip_seat_status SET status = 'AVAILABLE', hold_customer_id = NULL, hold_expires_at = NULL, booking_detail_id = NULL " +
                "WHERE trip_id = ? AND seat_id = ? AND status = 'HELD' AND hold_customer_id = ? AND booking_detail_id IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, tripId);
            ps.setLong(2, seatId);
            ps.setLong(3, customerId);
            changed = ps.executeUpdate() > 0;
        }

        String holdSql = "UPDATE seat_holds SET status = 'RELEASED' WHERE trip_id = ? AND seat_id = ? AND customer_id = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = conn.prepareStatement(holdSql)) {
            ps.setLong(1, tripId);
            ps.setLong(2, seatId);
            ps.setLong(3, customerId);
            ps.executeUpdate();
        }
        return changed;
    }
}
