package com.bus.server.rmi.sync;

import com.bus.common.dto.*;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.network.ClientManager;
import shared.DataSyncService;
import shared.SyncPayload;
import shared.SyncSnapshot;

import java.io.Serializable;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.sql.*;
import java.util.List;
import java.util.Map;

/**
 * Triển khai DataSyncService nhận sự kiện đồng bộ từ Server RMI đối ứng.
 * Luôn bật SyncContext.beginRemoteApply() để chỉ cập nhật cục bộ và làm mới UI, tuyệt đối không gọi ngược lại.
 */
public class DataSyncServiceImpl extends UnicastRemoteObject implements DataSyncService {
    private static final long serialVersionUID = 1L;

    public DataSyncServiceImpl() throws RemoteException {
        super();
    }

    public DataSyncServiceImpl(int port) throws RemoteException {
        super(port);
    }

    private boolean shouldIgnore(String originNodeId) {
        return originNodeId != null && originNodeId.equals(SyncContext.getLocalNodeId());
    }

    @Override
    public void syncAdd(String entityType, Serializable data, String originNodeId) throws RemoteException {
        if (shouldIgnore(originNodeId) || data == null) return;
        SyncContext.beginRemoteApply();
        try (Connection conn = DatabaseConnection.getConnection()) {
            switch (entityType) {
                case "USER" -> applyAddUser(conn, (SyncPayload) data);
                case "BUS_WITH_SEATS" -> applyAddBusWithSeats(conn, (SyncPayload) data);
                case "ROUTE" -> applyAddRoute(conn, (RouteDTO) data);
                case "TRIP" -> applyAddTrip(conn, (SyncPayload) data);
                case "BOOKING" -> applyAddBooking(conn, (SyncPayload) data);
                case "PAYMENT" -> applyAddPayment(conn, (PaymentDTO) data);
                case "MESSAGE" -> applyAddMessage(conn, (MessageDTO) data);
                case "NOTIFICATION" -> applyAddNotification(conn, (NotificationDTO) data);
                case "INCIDENT" -> applyAddIncident(conn, (IncidentDTO) data);
                default -> System.err.println("[RmiSync] syncAdd không hỗ trợ entityType: " + entityType);
            }
        } catch (Exception e) {
            System.err.println("[RmiSync] Lỗi syncAdd(" + entityType + "): " + e.getMessage());
        } finally {
            SyncContext.endRemoteApply();
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void syncBatchAdd(String entityType, List<? extends Serializable> items, String originNodeId) throws RemoteException {
        if (shouldIgnore(originNodeId) || items == null || items.isEmpty()) return;
        SyncContext.beginRemoteApply();
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                if ("SEAT".equals(entityType)) {
                    String sql = "INSERT IGNORE INTO seats (seat_id, bus_id, seat_number, seat_type) VALUES (?, ?, ?, ?)";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        for (Serializable item : items) {
                            SeatDTO s = (SeatDTO) item;
                            ps.setLong(1, s.getSeatId());
                            ps.setLong(2, s.getBusId());
                            ps.setString(3, s.getSeatNumber());
                            ps.setString(4, s.getSeatType());
                            ps.addBatch();
                        }
                        ps.executeBatch();
                    }
                } else if ("TRIP_SEAT_STATUS".equals(entityType)) {
                    String sql = "INSERT IGNORE INTO trip_seat_status (trip_id, seat_id, status) VALUES (?, ?, 'AVAILABLE')";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        for (Serializable item : items) {
                            SyncPayload p = (SyncPayload) item;
                            ps.setLong(1, p.getLong("tripId"));
                            ps.setLong(2, p.getLong("seatId"));
                            ps.addBatch();
                        }
                        ps.executeBatch();
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (Exception e) {
            System.err.println("[RmiSync] Lỗi syncBatchAdd(" + entityType + "): " + e.getMessage());
        } finally {
            SyncContext.endRemoteApply();
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void syncUpdate(String entityType, Serializable data, String originNodeId) throws RemoteException {
        if (shouldIgnore(originNodeId) || data == null) return;
        SyncContext.beginRemoteApply();
        try (Connection conn = DatabaseConnection.getConnection()) {
            switch (entityType) {
                case "USER" -> applyUpdateUser(conn, (SyncPayload) data);
                case "USER_PASSWORD" -> applyUpdateUserPassword(conn, (SyncPayload) data);
                case "USER_STATUS" -> applyUpdateUserStatus(conn, (SyncPayload) data);
                case "BUS" -> applyUpdateBus(conn, (BusDTO) data);
                case "SEAT_HOLD" -> applySeatHold(conn, (SyncPayload) data);
                case "SEAT_RELEASE" -> applySeatRelease(conn, (SyncPayload) data);
                case "SEAT_EXPIRE_BATCH" -> applySeatExpireBatch(conn, (List<SyncPayload>) data);
                case "SEAT_REFRESH" -> applySeatRefresh((SyncPayload) data, originNodeId);
                case "ROUTE" -> applyUpdateRoute(conn, (RouteDTO) data);
                case "TRIP" -> applyUpdateTrip(conn, (TripDTO) data);
                case "TRIP_STATUS" -> applyUpdateTripStatus(conn, (SyncPayload) data);
                case "TRIP_DRIVER" -> applyAssignDriver(conn, (SyncPayload) data);
                case "BOOKING_CANCEL" -> applyCancelBooking(conn, (Long) data);
                case "BOARDING" -> applyUpdateBoarding(conn, (SyncPayload) data);
                case "PAYMENT_SUCCESS" -> applyPaymentSuccess(conn, (SyncPayload) data);
                case "PAYMENT_PAY_ON_BOARD" -> applyPaymentPayOnBoard(conn, (SyncPayload) data);
                case "NOTIFICATION_READ" -> applyNotificationRead(conn, (Long) data);
                default -> System.err.println("[RmiSync] syncUpdate không hỗ trợ entityType: " + entityType);
            }
        } catch (Exception e) {
            System.err.println("[RmiSync] Lỗi syncUpdate(" + entityType + "): " + e.getMessage());
        } finally {
            SyncContext.endRemoteApply();
        }
    }

    @Override
    public void syncDelete(String entityType, Serializable id, String originNodeId) throws RemoteException {
        if (shouldIgnore(originNodeId) || id == null) return;
        SyncContext.beginRemoteApply();
        try (Connection conn = DatabaseConnection.getConnection()) {
            if ("BUS".equals(entityType)) {
                try (PreparedStatement ps = conn.prepareStatement("UPDATE buses SET status = 'INACTIVE' WHERE bus_id = ?")) {
                    ps.setLong(1, ((Number) id).longValue());
                    ps.executeUpdate();
                }
            }
        } catch (Exception e) {
            System.err.println("[RmiSync] Lỗi syncDelete(" + entityType + "): " + e.getMessage());
        } finally {
            SyncContext.endRemoteApply();
        }
    }

    @Override
    public void syncBatchDelete(String entityType, List<? extends Serializable> ids, String originNodeId) throws RemoteException {
        if (shouldIgnore(originNodeId) || ids == null || ids.isEmpty()) return;
        for (Serializable id : ids) {
            syncDelete(entityType, id, originNodeId);
        }
    }

    @Override
    public void syncClearAll(String entityType, String originNodeId) throws RemoteException {
        if (shouldIgnore(originNodeId)) return;
        SyncContext.beginRemoteApply();
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("SET FOREIGN_KEY_CHECKS = 0;");
            if ("ALL".equalsIgnoreCase(entityType)) {
                String[] tables = {
                        "boarding_records", "incidents", "reviews", "messages", "notifications",
                        "payments", "seat_holds", "trip_seat_status", "booking_details", "bookings",
                        "trips", "routes", "seats", "buses", "drivers", "customers", "users"
                };
                for (String t : tables) {
                    stmt.execute("DELETE FROM " + t);
                }
            } else {
                stmt.execute("DELETE FROM " + entityType);
            }
            stmt.execute("SET FOREIGN_KEY_CHECKS = 1;");
        } catch (Exception e) {
            System.err.println("[RmiSync] Lỗi syncClearAll(" + entityType + "): " + e.getMessage());
        } finally {
            SyncContext.endRemoteApply();
        }
    }

    @Override
    public SyncSnapshot getFullData() throws RemoteException {
        return FullSyncMerger.exportSnapshot();
    }

    // ==================== APPLY HELPERS ====================

    private void applyAddUser(Connection conn, SyncPayload p) throws SQLException {
        conn.setAutoCommit(false);
        try {
            String userSql = "INSERT IGNORE INTO users (user_id, username, password_hash, email, phone, role, status, updated_at) " +
                    "VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?)";
            try (PreparedStatement ps = conn.prepareStatement(userSql)) {
                ps.setLong(1, p.getLong("userId"));
                ps.setString(2, p.getString("username"));
                ps.setString(3, p.getString("passwordHash"));
                ps.setString(4, p.getString("email"));
                ps.setString(5, p.getString("phone"));
                ps.setString(6, p.getString("role"));
                ps.setString(7, p.getUpdatedAt() != null ? p.getUpdatedAt() : SyncContext.nowStr());
                ps.executeUpdate();
            }
            if ("CUSTOMER".equals(p.getString("role")) && p.getLong("customerId") != null) {
                String custSql = "INSERT IGNORE INTO customers (customer_id, user_id, full_name) VALUES (?, ?, ?)";
                try (PreparedStatement ps = conn.prepareStatement(custSql)) {
                    ps.setLong(1, p.getLong("customerId"));
                    ps.setLong(2, p.getLong("userId"));
                    ps.setString(3, p.getString("fullName"));
                    ps.executeUpdate();
                }
            }
            conn.commit();
        } catch (Exception ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private void applyUpdateUser(Connection conn, SyncPayload p) throws SQLException {
        conn.setAutoCommit(false);
        try {
            String sql = "UPDATE users SET email = ?, phone = ?, role = ?, status = ?, updated_at = ? WHERE user_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, p.getString("email"));
                ps.setString(2, p.getString("phone"));
                ps.setString(3, p.getString("role"));
                ps.setString(4, p.getString("status"));
                ps.setString(5, p.getUpdatedAt() != null ? p.getUpdatedAt() : SyncContext.nowStr());
                ps.setLong(6, p.getLong("userId"));
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("UPDATE customers SET full_name = ? WHERE user_id = ?")) {
                ps.setString(1, p.getString("fullName"));
                ps.setLong(2, p.getLong("userId"));
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("UPDATE drivers SET full_name = ? WHERE user_id = ?")) {
                ps.setString(1, p.getString("fullName"));
                ps.setLong(2, p.getLong("userId"));
                ps.executeUpdate();
            }
            conn.commit();
        } catch (Exception ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private void applyUpdateUserPassword(Connection conn, SyncPayload p) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET password_hash = ?, updated_at = ? WHERE user_id = ?")) {
            ps.setString(1, p.getString("passwordHash"));
            ps.setString(2, p.getUpdatedAt() != null ? p.getUpdatedAt() : SyncContext.nowStr());
            ps.setLong(3, p.getLong("userId"));
            ps.executeUpdate();
        }
    }

    private void applyUpdateUserStatus(Connection conn, SyncPayload p) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET status = ?, updated_at = ? WHERE user_id = ?")) {
            ps.setString(1, p.getString("status"));
            ps.setString(2, p.getUpdatedAt() != null ? p.getUpdatedAt() : SyncContext.nowStr());
            ps.setLong(3, p.getLong("userId"));
            ps.executeUpdate();
        }
    }

    @SuppressWarnings("unchecked")
    private void applyAddBusWithSeats(Connection conn, SyncPayload p) throws SQLException {
        conn.setAutoCommit(false);
        try {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT IGNORE INTO buses (bus_id, plate_number, bus_type, total_seats, status) VALUES (?, ?, ?, ?, 'ACTIVE')")) {
                ps.setLong(1, p.getLong("busId"));
                ps.setString(2, p.getString("plateNumber"));
                ps.setString(3, p.getString("busType"));
                ps.setInt(4, p.getInt("totalSeats"));
                ps.executeUpdate();
            }
            List<SeatDTO> seats = (List<SeatDTO>) p.get("seats");
            if (seats != null && !seats.isEmpty()) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT IGNORE INTO seats (seat_id, bus_id, seat_number, seat_type) VALUES (?, ?, ?, ?)")) {
                    for (SeatDTO s : seats) {
                        ps.setLong(1, s.getSeatId());
                        ps.setLong(2, s.getBusId());
                        ps.setString(3, s.getSeatNumber());
                        ps.setString(4, s.getSeatType());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
            }
            conn.commit();
        } catch (Exception ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private void applyUpdateBus(Connection conn, BusDTO b) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE buses SET plate_number = ?, bus_type = ?, total_seats = ?, status = ? WHERE bus_id = ?")) {
            ps.setString(1, b.getPlateNumber());
            ps.setString(2, b.getBusType());
            ps.setInt(3, b.getTotalSeats());
            ps.setString(4, b.getStatus());
            ps.setLong(5, b.getBusId());
            ps.executeUpdate();
        }
    }

    private void applySeatRefresh(SyncPayload p, String originNodeId) {
        if (p == null) return;
        Long tripId = p.getLong("tripId");
        String reason = p.getString("reason");
        if (tripId != null && tripId > 0) {
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
            com.bus.common.rmi.RmiActivityLog.server().record(
                    "syncSeatRefresh",
                    "Nhận đồng bộ từ " + (originNodeId != null ? originNodeId : "Peer") + " · chuyến #" + tripId + " (" + (reason != null ? reason : "UPDATED") + ") → đã báo Client làm mới ghế",
                    originNodeId != null ? originNodeId : "Peer",
                    "OK",
                    0);
        }
    }

    private void applySeatHold(Connection conn, SyncPayload p) throws SQLException {
        long tripId = p.getLong("tripId");
        long seatId = p.getLong("seatId");
        long customerId = p.getLong("customerId");
        String expiresAt = p.getString("expiresAt");
        // Guarded update: KHÔNG BAO GIỜ ghi đè ghế đã BOOKED hoặc ghế đang thuộc đơn booking khác
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE trip_seat_status SET status = 'HELD', hold_customer_id = ?, hold_expires_at = ?, updated_at = ? " +
                        "WHERE trip_id = ? AND seat_id = ? AND (" +
                        "  status = 'AVAILABLE' OR " +
                        "  (status = 'HELD' AND hold_expires_at IS NOT NULL AND hold_expires_at < NOW()) OR " +
                        "  (status = 'HELD' AND hold_customer_id = ? AND booking_detail_id IS NULL)" +
                        ")")) {
            ps.setLong(1, customerId);
            ps.setString(2, expiresAt);
            ps.setString(3, SyncContext.nowStr());
            ps.setLong(4, tripId);
            ps.setLong(5, seatId);
            ps.setLong(6, customerId);
            ps.executeUpdate();
        }
        ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
    }

    private void applySeatRelease(Connection conn, SyncPayload p) throws SQLException {
        long tripId = p.getLong("tripId");
        long seatId = p.getLong("seatId");
        long customerId = p.getLong("customerId");
        // Chỉ giải phóng ghế giữ tạm chưa gắn booking của đúng chủ sở hữu
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE trip_seat_status SET status = 'AVAILABLE', hold_customer_id = NULL, hold_expires_at = NULL, updated_at = ? " +
                        "WHERE trip_id = ? AND seat_id = ? AND status = 'HELD' AND hold_customer_id = ? AND booking_detail_id IS NULL")) {
            ps.setString(1, SyncContext.nowStr());
            ps.setLong(2, tripId);
            ps.setLong(3, seatId);
            ps.setLong(4, customerId);
            ps.executeUpdate();
        }
        ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
    }

    private void applySeatExpireBatch(Connection conn, List<SyncPayload> list) throws SQLException {
        if (list == null || list.isEmpty()) return;
        for (SyncPayload p : list) {
            long holdId = p.getLong("holdId");
            long tripId = p.getLong("tripId");
            long seatId = p.getLong("seatId");
            try (PreparedStatement ps = conn.prepareStatement("UPDATE seat_holds SET status = 'EXPIRED' WHERE hold_id = ?")) {
                ps.setLong(1, holdId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE trip_seat_status SET status = 'AVAILABLE', hold_customer_id = NULL, hold_expires_at = NULL, updated_at = ? WHERE trip_id = ? AND seat_id = ? AND status = 'HELD'")) {
                ps.setString(1, SyncContext.nowStr());
                ps.setLong(2, tripId);
                ps.setLong(3, seatId);
                ps.executeUpdate();
            }
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
        }
    }

    private void applyAddRoute(Connection conn, RouteDTO r) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT IGNORE INTO routes (route_id, departure, destination, distance_km, estimated_duration) VALUES (?, ?, ?, ?, ?)")) {
            ps.setLong(1, r.getRouteId());
            ps.setString(2, r.getDeparture());
            ps.setString(3, r.getDestination());
            ps.setDouble(4, r.getDistanceKm());
            ps.setInt(5, r.getEstimatedDuration());
            ps.executeUpdate();
        }
    }

    private void applyUpdateRoute(Connection conn, RouteDTO r) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE routes SET departure = ?, destination = ?, distance_km = ?, estimated_duration = ? WHERE route_id = ?")) {
            ps.setString(1, r.getDeparture());
            ps.setString(2, r.getDestination());
            ps.setDouble(3, r.getDistanceKm());
            ps.setInt(4, r.getEstimatedDuration());
            ps.setLong(5, r.getRouteId());
            ps.executeUpdate();
        }
    }

    private void applyAddTrip(Connection conn, SyncPayload p) throws SQLException {
        TripDTO t = (TripDTO) p.get("trip");
        conn.setAutoCommit(false);
        try {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT IGNORE INTO trips (trip_id, route_id, bus_id, driver_id, departure_time, arrival_time, ticket_price, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setLong(1, t.getTripId());
                ps.setLong(2, t.getRouteId());
                ps.setLong(3, t.getBusId());
                if (t.getDriverId() != null) ps.setLong(4, t.getDriverId());
                else ps.setNull(4, Types.BIGINT);
                ps.setString(5, t.getDepartureTime());
                ps.setString(6, t.getArrivalTime());
                ps.setBigDecimal(7, t.getTicketPrice());
                ps.setString(8, t.getStatus() != null ? t.getStatus().name() : "SCHEDULED");
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT IGNORE INTO trip_seat_status (trip_id, seat_id, status) SELECT ?, seat_id, 'AVAILABLE' FROM seats WHERE bus_id = ?")) {
                ps.setLong(1, t.getTripId());
                ps.setLong(2, t.getBusId());
                ps.executeUpdate();
            }
            conn.commit();
        } catch (Exception ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private void applyUpdateTrip(Connection conn, TripDTO t) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE trips SET route_id = ?, bus_id = ?, driver_id = ?, departure_time = ?, arrival_time = ?, ticket_price = ?, status = ? WHERE trip_id = ?")) {
            ps.setLong(1, t.getRouteId());
            ps.setLong(2, t.getBusId());
            if (t.getDriverId() != null) ps.setLong(3, t.getDriverId());
            else ps.setNull(3, Types.BIGINT);
            ps.setString(4, t.getDepartureTime());
            ps.setString(5, t.getArrivalTime());
            ps.setBigDecimal(6, t.getTicketPrice());
            ps.setString(7, t.getStatus().name());
            ps.setLong(8, t.getTripId());
            ps.executeUpdate();
        }
    }

    private void applyUpdateTripStatus(Connection conn, SyncPayload p) throws SQLException {
        long tripId = p.getLong("tripId");
        String status = p.getString("status");
        try (PreparedStatement ps = conn.prepareStatement("UPDATE trips SET status = ? WHERE trip_id = ?")) {
            ps.setString(1, status);
            ps.setLong(2, tripId);
            ps.executeUpdate();
        }
        ClientManager.broadcastEvent(ProtocolConstants.EVENT_TRIP_UPDATED, tripId);
    }

    private void applyAssignDriver(Connection conn, SyncPayload p) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE trips SET driver_id = ? WHERE trip_id = ?")) {
            ps.setLong(1, p.getLong("driverId"));
            ps.setLong(2, p.getLong("tripId"));
            ps.executeUpdate();
        }
    }

    private long resolveLocalBookingId(Connection conn, SyncPayload p) throws SQLException {
        String code = p.getString("bookingCode");
        if (code != null && !code.isBlank()) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT booking_id FROM bookings WHERE booking_code = ?")) {
                ps.setString(1, code.trim());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return rs.getLong("booking_id");
                }
            }
        }
        Long id = p.getLong("bookingId");
        return id != null ? id : 0L;
    }

    private void applyAddBooking(Connection conn, SyncPayload p) throws SQLException {
        BookingDTO b = (BookingDTO) p.get("booking");
        String holdExpiresAt = p.getString("holdExpiresAt");
        conn.setAutoCommit(false);
        try {
            // Tìm theo booking_code (duy nhất toàn cục VWN-...) để tránh đụng AUTO_INCREMENT booking_id giữa 2 DB độc lập
            long localBookingId = 0;
            try (PreparedStatement ps = conn.prepareStatement("SELECT booking_id FROM bookings WHERE booking_code = ?")) {
                ps.setString(1, b.getBookingCode());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) localBookingId = rs.getLong("booking_id");
                }
            }
            if (localBookingId <= 0) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO bookings (booking_code, customer_id, trip_id, total_amount, status, expires_at) VALUES (?, ?, ?, ?, 'PENDING', ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, b.getBookingCode());
                    ps.setLong(2, b.getCustomerId());
                    ps.setLong(3, b.getTripId());
                    ps.setBigDecimal(4, b.getTotalAmount());
                    ps.setString(5, holdExpiresAt != null ? holdExpiresAt : SyncContext.nowStr());
                    ps.executeUpdate();
                    try (ResultSet gk = ps.getGeneratedKeys()) {
                        if (gk.next()) localBookingId = gk.getLong(1);
                    }
                }
            }
            if (localBookingId > 0 && b.getDetails() != null) {
                for (BookingDetailDTO d : b.getDetails()) {
                    long localDetailId = 0;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT detail_id FROM booking_details WHERE booking_id = ? AND seat_id = ?")) {
                        ps.setLong(1, localBookingId);
                        ps.setLong(2, d.getSeatId());
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) localDetailId = rs.getLong("detail_id");
                        }
                    }
                    if (localDetailId <= 0) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO booking_details (booking_id, seat_id, price, status) VALUES (?, ?, ?, 'HELD')",
                                Statement.RETURN_GENERATED_KEYS)) {
                            ps.setLong(1, localBookingId);
                            ps.setLong(2, d.getSeatId());
                            ps.setBigDecimal(3, d.getPrice());
                            ps.executeUpdate();
                            try (ResultSet gk = ps.getGeneratedKeys()) {
                                if (gk.next()) localDetailId = gk.getLong(1);
                            }
                        }
                    }
                    if (localDetailId > 0) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT IGNORE INTO boarding_records (booking_detail_id, status) VALUES (?, 'NOT_BOARDED')")) {
                            ps.setLong(1, localDetailId);
                            ps.executeUpdate();
                        }
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE trip_seat_status SET status = 'HELD', booking_detail_id = ?, hold_customer_id = ?, hold_expires_at = ?, updated_at = ? " +
                                        "WHERE trip_id = ? AND seat_id = ? AND (" +
                                        "  status = 'AVAILABLE' OR " +
                                        "  (status = 'HELD' AND hold_expires_at IS NOT NULL AND hold_expires_at < NOW()) OR " +
                                        "  (status = 'HELD' AND hold_customer_id = ? AND booking_detail_id IS NULL)" +
                                        ")")) {
                            ps.setLong(1, localDetailId);
                            ps.setLong(2, b.getCustomerId());
                            ps.setString(3, holdExpiresAt != null ? holdExpiresAt : SyncContext.nowStr());
                            ps.setString(4, SyncContext.nowStr());
                            ps.setLong(5, b.getTripId());
                            ps.setLong(6, d.getSeatId());
                            ps.setLong(7, b.getCustomerId());
                            ps.executeUpdate();
                        } catch (SQLIntegrityConstraintViolationException ignored) {}
                    }
                }
            }
            conn.commit();
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, b.getTripId());
            com.bus.common.rmi.RmiActivityLog.server().record(
                    "syncBooking",
                    "Đồng bộ đặt vé " + b.getBookingCode() + " (chuyến #" + b.getTripId() + ") → đã cập nhật DB & báo Client",
                    "Peer",
                    "OK",
                    0);
        } catch (Exception ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private void applyCancelBooking(Connection conn, long bookingId) throws SQLException {
        conn.setAutoCommit(false);
        try {
            long tripId = 0;
            try (PreparedStatement ps = conn.prepareStatement("SELECT trip_id FROM bookings WHERE booking_id = ?")) {
                ps.setLong(1, bookingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) tripId = rs.getLong("trip_id");
                }
            }
            try (PreparedStatement ps = conn.prepareStatement("UPDATE bookings SET status = 'CANCELLED', cancelled_at = ? WHERE booking_id = ?")) {
                ps.setString(1, SyncContext.nowStr());
                ps.setLong(2, bookingId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("UPDATE booking_details SET status = 'CANCELLED' WHERE booking_id = ?")) {
                ps.setLong(1, bookingId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE trip_seat_status SET status = 'AVAILABLE', hold_customer_id = NULL, hold_expires_at = NULL, booking_detail_id = NULL, updated_at = ? " +
                            "WHERE booking_detail_id IN (SELECT detail_id FROM booking_details WHERE booking_id = ?)")) {
                ps.setString(1, SyncContext.nowStr());
                ps.setLong(2, bookingId);
                ps.executeUpdate();
            }
            conn.commit();
            if (tripId > 0) ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
        } catch (Exception ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private void applyUpdateBoarding(Connection conn, SyncPayload p) throws SQLException {
        long detailId = p.getLong("detailId");
        boolean boarded = p.getBoolean("boarded");
        String status = boarded ? "BOARDED" : "NOT_BOARDED";
        try (PreparedStatement ps = conn.prepareStatement("UPDATE boarding_records SET status = ?, boarded_at = ? WHERE booking_detail_id = ?")) {
            ps.setString(1, status);
            ps.setString(2, boarded ? SyncContext.nowStr() : null);
            ps.setLong(3, detailId);
            ps.executeUpdate();
        }
    }

    private void applyAddPayment(Connection conn, PaymentDTO p) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT IGNORE INTO payments (payment_id, booking_id, transaction_code, provider, amount, status) VALUES (?, ?, ?, ?, ?, ?)")) {
            ps.setLong(1, p.getPaymentId());
            ps.setLong(2, p.getBookingId());
            ps.setString(3, p.getTransactionCode());
            ps.setString(4, p.getProvider());
            ps.setBigDecimal(5, p.getAmount());
            ps.setString(6, p.getStatus());
            ps.executeUpdate();
        }
    }

    private void applyPaymentPayOnBoard(Connection conn, SyncPayload p) throws SQLException {
        long bookingId = resolveLocalBookingId(conn, p);
        if (bookingId <= 0) return;
        conn.setAutoCommit(false);
        try {
            try (PreparedStatement ps = conn.prepareStatement("UPDATE bookings SET status = 'CONFIRMED', expires_at = NULL WHERE booking_id = ?")) {
                ps.setLong(1, bookingId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("UPDATE booking_details SET status = 'CONFIRMED' WHERE booking_id = ?")) {
                ps.setLong(1, bookingId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE trip_seat_status SET status = 'BOOKED', hold_customer_id = NULL, hold_expires_at = NULL, updated_at = ? " +
                    "WHERE booking_detail_id IN (SELECT detail_id FROM booking_details WHERE booking_id = ?)")) {
                ps.setString(1, SyncContext.nowStr());
                ps.setLong(2, bookingId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE seat_holds SET status = 'CONVERTED' " +
                    "WHERE trip_id = (SELECT trip_id FROM bookings WHERE booking_id = ?) " +
                    "AND seat_id IN (SELECT seat_id FROM booking_details WHERE booking_id = ?)")) {
                ps.setLong(1, bookingId);
                ps.setLong(2, bookingId);
                ps.executeUpdate();
            } catch (Exception ignored) {}
            conn.commit();
            long tripId = getTripIdByBooking(conn, bookingId);
            if (tripId > 0) {
                ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
                com.bus.common.rmi.RmiActivityLog.server().record(
                        "syncPayOnBoard",
                        "Đồng bộ xác nhận trả khi lên xe đơn #" + bookingId + " (chuyến #" + tripId + ") → đã báo Client",
                        "Peer",
                        "OK",
                        0);
            }
        } catch (Exception ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private long getTripIdByBooking(Connection conn, long bookingId) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT trip_id FROM bookings WHERE booking_id = ?")) {
            ps.setLong(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getLong("trip_id");
            }
        } catch (SQLException ignored) {}
        return 0;
    }

    private void applyPaymentSuccess(Connection conn, SyncPayload p) throws SQLException {
        long bookingId = resolveLocalBookingId(conn, p);
        if (bookingId <= 0) return;
        String txnNo = p.getString("providerTxnNo");
        conn.setAutoCommit(false);
        try {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE payments SET status = 'SUCCESS', provider_transaction_no = ?, paid_at = ? WHERE booking_id = ?")) {
                ps.setString(1, txnNo);
                ps.setString(2, SyncContext.nowStr());
                ps.setLong(3, bookingId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("UPDATE bookings SET status = 'CONFIRMED' WHERE booking_id = ?")) {
                ps.setLong(1, bookingId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("UPDATE booking_details SET status = 'CONFIRMED' WHERE booking_id = ?")) {
                ps.setLong(1, bookingId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE trip_seat_status SET status = 'BOOKED', hold_customer_id = NULL, hold_expires_at = NULL, updated_at = ? " +
                            "WHERE booking_detail_id IN (SELECT detail_id FROM booking_details WHERE booking_id = ?)")) {
                ps.setString(1, SyncContext.nowStr());
                ps.setLong(2, bookingId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE seat_holds SET status = 'CONVERTED' " +
                            "WHERE trip_id = (SELECT trip_id FROM bookings WHERE booking_id = ?) " +
                            "AND seat_id IN (SELECT seat_id FROM booking_details WHERE booking_id = ?)")) {
                ps.setLong(1, bookingId);
                ps.setLong(2, bookingId);
                ps.executeUpdate();
            }
            conn.commit();
            long tripId = getTripIdByBooking(conn, bookingId);
            if (tripId > 0) {
                ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
                com.bus.common.rmi.RmiActivityLog.server().record(
                        "syncPayment",
                        "Đồng bộ thanh toán thành công đơn #" + bookingId + " (chuyến #" + tripId + ") → đã báo Client",
                        "Peer",
                        "OK",
                        0);
            }
        } catch (Exception ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private void applyAddMessage(Connection conn, MessageDTO m) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT IGNORE INTO messages (message_id, sender_id, receiver_id, trip_id, content, sent_at, status) VALUES (?, ?, ?, ?, ?, ?, 'SENT')")) {
            ps.setLong(1, m.getMessageId());
            ps.setLong(2, m.getSenderId());
            if (m.getReceiverId() != null && m.getReceiverId() > 0) ps.setLong(3, m.getReceiverId());
            else ps.setNull(3, Types.BIGINT);
            ps.setLong(4, m.getTripId());
            ps.setString(5, m.getContent());
            ps.setString(6, m.getSentAt() != null ? m.getSentAt() : SyncContext.nowStr());
            ps.executeUpdate();
        }
        // Đẩy sự kiện realtime cho các Swing TCP Client đang kết nối vào server này
        if (m.getTripId() > 0) {
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_NEW_MESSAGE, m);
        } else if (m.getReceiverUsername() != null && !m.getReceiverUsername().isBlank()) {
            ClientManager.sendEventToUser(m.getReceiverUsername(), ProtocolConstants.EVENT_NEW_MESSAGE, m);
        }
    }

    private void applyAddNotification(Connection conn, NotificationDTO n) throws SQLException {
        String createdAt = (n.getCreatedAt() != null && !n.getCreatedAt().isBlank())
                ? n.getCreatedAt()
                : SyncContext.nowStr();
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT IGNORE INTO notifications (notification_id, user_id, title, content, is_read, created_at) VALUES (?, ?, ?, ?, ?, ?)")) {
            ps.setLong(1, n.getNotificationId());
            ps.setLong(2, n.getUserId());
            ps.setString(3, n.getTitle());
            ps.setString(4, n.getContent());
            ps.setInt(5, n.isRead() ? 1 : 0);
            ps.setString(6, createdAt);
            ps.executeUpdate();
        }
    }

    private void applyNotificationRead(Connection conn, long notificationId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE notifications SET is_read = 1 WHERE notification_id = ?")) {
            ps.setLong(1, notificationId);
            ps.executeUpdate();
        }
    }

    private void applyAddIncident(Connection conn, IncidentDTO inc) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT IGNORE INTO incidents (incident_id, trip_id, driver_id, description, status) VALUES (?, ?, ?, ?, 'OPEN')")) {
            ps.setLong(1, inc.getIncidentId());
            ps.setLong(2, inc.getTripId());
            ps.setLong(3, inc.getDriverId());
            ps.setString(4, inc.getDescription());
            ps.executeUpdate();
        }
    }
}
