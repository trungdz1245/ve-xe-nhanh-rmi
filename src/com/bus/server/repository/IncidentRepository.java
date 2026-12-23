package com.bus.server.repository;

import com.bus.common.dto.IncidentDTO;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.rmi.sync.RmiSyncClient;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class IncidentRepository {

    public long createIncident(long tripId, long driverId, String description) {
        String sql = "INSERT INTO incidents (trip_id, driver_id, description, status) VALUES (?, ?, ?, 'OPEN')";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, tripId);
            ps.setLong(2, driverId);
            ps.setString(3, description);
            ps.executeUpdate();
            try (ResultSet gk = ps.getGeneratedKeys()) {
                if (gk.next()) {
                    long id = gk.getLong(1);
                    IncidentDTO dto = new IncidentDTO();
                    dto.setIncidentId(id);
                    dto.setTripId(tripId);
                    dto.setDriverId(driverId);
                    dto.setDescription(description);
                    RmiSyncClient.pushAdd("INCIDENT", dto);
                    return id;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public List<IncidentDTO> findAll() {
        List<IncidentDTO> list = new ArrayList<>();
        String sql = "SELECT i.*, d.full_name as driver_name, r.departure, r.destination, b.plate_number " +
                "FROM incidents i " +
                "JOIN drivers d ON i.driver_id = d.driver_id " +
                "JOIN trips t ON i.trip_id = t.trip_id " +
                "JOIN routes r ON t.route_id = r.route_id " +
                "JOIN buses b ON t.bus_id = b.bus_id " +
                "ORDER BY i.incident_id DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                IncidentDTO ic = new IncidentDTO();
                ic.setIncidentId(rs.getLong("incident_id"));
                ic.setTripId(rs.getLong("trip_id"));
                ic.setDriverId(rs.getLong("driver_id"));
                ic.setDriverName(rs.getString("driver_name"));
                ic.setTripInfo("[" + rs.getString("plate_number") + "] " + rs.getString("departure") + " ➔ " + rs.getString("destination"));
                ic.setDescription(rs.getString("description"));
                ic.setStatus(rs.getString("status"));
                ic.setCreatedAt(rs.getString("created_at"));
                ic.setResolvedAt(rs.getString("resolved_at"));
                list.add(ic);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public boolean updateStatus(long incidentId, String status) {
        String sql = "RESOLVED".equalsIgnoreCase(status)
                ? "UPDATE incidents SET status = ?, resolved_at = NOW() WHERE incident_id = ?"
                : "UPDATE incidents SET status = ? WHERE incident_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status.toUpperCase());
            ps.setLong(2, incidentId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }
}
