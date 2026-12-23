package com.bus.server.repository;

import com.bus.common.dto.TripDTO;
import com.bus.common.enums.TripStatus;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.rmi.sync.RmiSyncClient;
import shared.SyncPayload;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class TripRepository {

    public List<TripDTO> findTrips(String departure, String destination, String date) {
        List<TripDTO> list = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT t.*, r.departure, r.destination, b.plate_number, b.bus_type, b.total_seats, " +
                        "d.full_name as driver_name, u.phone as driver_phone, " +
                        "(SELECT COUNT(*) FROM trip_seat_status tss WHERE tss.trip_id = t.trip_id AND tss.status = 'AVAILABLE') as available_seats " +
                        "FROM trips t " +
                        "JOIN routes r ON t.route_id = r.route_id " +
                        "JOIN buses b ON t.bus_id = b.bus_id " +
                        "LEFT JOIN drivers d ON t.driver_id = d.driver_id " +
                        "LEFT JOIN users u ON d.user_id = u.user_id " +
                        "WHERE t.status != 'CANCELLED' " +
                        "AND DATE(t.departure_time) >= CURDATE() ");
        List<Object> params = new ArrayList<>();

        if (departure != null && !departure.trim().isEmpty() && !departure.equalsIgnoreCase("Tất cả")) {
            sql.append(" AND r.departure LIKE ?");
            params.add("%" + departure.trim() + "%");
        }
        if (destination != null && !destination.trim().isEmpty() && !destination.equalsIgnoreCase("Tất cả")) {
            sql.append(" AND r.destination LIKE ?");
            params.add("%" + destination.trim() + "%");
        }
        if (date != null && !date.trim().isEmpty()) {
            sql.append(" AND DATE(t.departure_time) = DATE(?)");
            params.add(date.trim());
        }

        sql.append(" ORDER BY t.departure_time ASC");

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapTrip(rs));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public List<TripDTO> findAllTrips() {
        return findTrips(null, null, null);
    }

    public TripDTO findById(long tripId) {
        String sql = "SELECT t.*, r.departure, r.destination, b.plate_number, b.bus_type, b.total_seats, " +
                "d.full_name as driver_name, u.phone as driver_phone, " +
                "(SELECT COUNT(*) FROM trip_seat_status tss WHERE tss.trip_id = t.trip_id AND tss.status = 'AVAILABLE') as available_seats " +
                "FROM trips t " +
                "JOIN routes r ON t.route_id = r.route_id " +
                "JOIN buses b ON t.bus_id = b.bus_id " +
                "LEFT JOIN drivers d ON t.driver_id = d.driver_id " +
                "LEFT JOIN users u ON d.user_id = u.user_id " +
                "WHERE t.trip_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, tripId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapTrip(rs);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public List<TripDTO> findTripsByDriverId(long driverId) {
        List<TripDTO> list = new ArrayList<>();
        String sql = "SELECT t.*, r.departure, r.destination, b.plate_number, b.bus_type, b.total_seats, " +
                "d.full_name as driver_name, u.phone as driver_phone, " +
                "(SELECT COUNT(*) FROM trip_seat_status tss WHERE tss.trip_id = t.trip_id AND tss.status = 'AVAILABLE') as available_seats " +
                "FROM trips t " +
                "JOIN routes r ON t.route_id = r.route_id " +
                "JOIN buses b ON t.bus_id = b.bus_id " +
                "LEFT JOIN drivers d ON t.driver_id = d.driver_id " +
                "LEFT JOIN users u ON d.user_id = u.user_id " +
                "WHERE t.driver_id = ? " +
                "ORDER BY t.departure_time ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, driverId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapTrip(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public long createTrip(TripDTO trip) {
        String sql = "INSERT INTO trips (route_id, bus_id, driver_id, departure_time, arrival_time, ticket_price, status) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                long tripId = 0;
                try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, trip.getRouteId());
                    ps.setLong(2, trip.getBusId());
                    if (trip.getDriverId() != null && trip.getDriverId() > 0) ps.setLong(3, trip.getDriverId());
                    else ps.setNull(3, Types.BIGINT);
                    ps.setString(4, trip.getDepartureTime());
                    ps.setString(5, trip.getArrivalTime());
                    ps.setBigDecimal(6, trip.getTicketPrice());
                    ps.setString(7, trip.getStatus() != null ? trip.getStatus().name() : TripStatus.SCHEDULED.name());
                    ps.executeUpdate();
                    try (ResultSet gk = ps.getGeneratedKeys()) {
                        if (gk.next()) tripId = gk.getLong(1);
                    }
                }

                if (tripId > 0) {
                    // Khởi tạo các ghế trong trip_seat_status
                    new SeatRepository().initTripSeats(conn, tripId, trip.getBusId());
                }

                conn.commit();
                if (tripId > 0) {
                    trip.setTripId(tripId);
                    RmiSyncClient.pushAdd("TRIP", new SyncPayload().put("trip", trip));
                }
                return tripId;
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }

    public boolean updateTrip(TripDTO trip) {
        String sql = "UPDATE trips SET route_id = ?, bus_id = ?, driver_id = ?, departure_time = ?, arrival_time = ?, ticket_price = ?, status = ? WHERE trip_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, trip.getRouteId());
            ps.setLong(2, trip.getBusId());
            if (trip.getDriverId() != null && trip.getDriverId() > 0) ps.setLong(3, trip.getDriverId());
            else ps.setNull(3, Types.BIGINT);
            ps.setString(4, trip.getDepartureTime());
            ps.setString(5, trip.getArrivalTime());
            ps.setBigDecimal(6, trip.getTicketPrice());
            ps.setString(7, trip.getStatus().name());
            ps.setLong(8, trip.getTripId());
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                RmiSyncClient.pushUpdate("TRIP", trip);
            }
            return ok;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean updateTripStatus(long tripId, TripStatus status) {
        String sql = "UPDATE trips SET status = ? WHERE trip_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setLong(2, tripId);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                RmiSyncClient.pushUpdate("TRIP_STATUS", new SyncPayload()
                        .put("tripId", tripId)
                        .put("status", status.name()));
            }
            return ok;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean cancelTrip(long tripId) {
        return updateTripStatus(tripId, TripStatus.CANCELLED);
    }

    public boolean assignDriver(long tripId, long driverId) {
        String sql = "UPDATE trips SET driver_id = ? WHERE trip_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, driverId);
            ps.setLong(2, tripId);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                RmiSyncClient.pushUpdate("TRIP_DRIVER", new SyncPayload()
                        .put("tripId", tripId)
                        .put("driverId", driverId));
            }
            return ok;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    private TripDTO mapTrip(ResultSet rs) throws SQLException {
        TripDTO t = new TripDTO();
        t.setTripId(rs.getLong("trip_id"));
        t.setRouteId(rs.getLong("route_id"));
        t.setBusId(rs.getLong("bus_id"));
        long did = rs.getLong("driver_id");
        t.setDriverId(rs.wasNull() ? null : did);
        t.setDepartureTime(rs.getString("departure_time"));
        t.setArrivalTime(rs.getString("arrival_time"));
        t.setTicketPrice(rs.getBigDecimal("ticket_price"));
        t.setStatus(TripStatus.valueOf(rs.getString("status")));

        t.setDeparture(rs.getString("departure"));
        t.setDestination(rs.getString("destination"));
        t.setPlateNumber(rs.getString("plate_number"));
        t.setBusType(rs.getString("bus_type"));
        t.setDriverName(rs.getString("driver_name"));
        t.setDriverPhone(rs.getString("driver_phone"));
        t.setTotalSeats(rs.getInt("total_seats"));
        t.setAvailableSeats(rs.getInt("available_seats"));
        return t;
    }
}
