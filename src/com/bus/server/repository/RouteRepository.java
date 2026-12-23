package com.bus.server.repository;

import com.bus.common.dto.RouteDTO;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.rmi.sync.RmiSyncClient;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class RouteRepository {

    public List<RouteDTO> findAllRoutes() {
        List<RouteDTO> list = new ArrayList<>();
        String sql = "SELECT * FROM routes ORDER BY route_id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new RouteDTO(
                        rs.getLong("route_id"),
                        rs.getString("departure"),
                        rs.getString("destination"),
                        rs.getDouble("distance_km"),
                        rs.getInt("estimated_duration")
                ));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public RouteDTO findById(long routeId) {
        String sql = "SELECT * FROM routes WHERE route_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, routeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new RouteDTO(
                            rs.getLong("route_id"),
                            rs.getString("departure"),
                            rs.getString("destination"),
                            rs.getDouble("distance_km"),
                            rs.getInt("estimated_duration")
                    );
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public long createRoute(String departure, String destination, double distanceKm, int estimatedDuration) {
        String sql = "INSERT INTO routes (departure, destination, distance_km, estimated_duration) VALUES (?, ?, ?, ?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, departure);
            ps.setString(2, destination);
            ps.setDouble(3, distanceKm);
            ps.setInt(4, estimatedDuration);
            ps.executeUpdate();
            try (ResultSet gk = ps.getGeneratedKeys()) {
                if (gk.next()) {
                    long routeId = gk.getLong(1);
                    RouteDTO dto = new RouteDTO();
                    dto.setRouteId(routeId);
                    dto.setDeparture(departure);
                    dto.setDestination(destination);
                    dto.setDistanceKm(distanceKm);
                    dto.setEstimatedDuration(estimatedDuration);
                    RmiSyncClient.pushAdd("ROUTE", dto);
                    return routeId;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public boolean updateRoute(long routeId, String departure, String destination, double distanceKm, int estimatedDuration) {
        String sql = "UPDATE routes SET departure = ?, destination = ?, distance_km = ?, estimated_duration = ? WHERE route_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, departure);
            ps.setString(2, destination);
            ps.setDouble(3, distanceKm);
            ps.setInt(4, estimatedDuration);
            ps.setLong(5, routeId);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                RouteDTO dto = new RouteDTO();
                dto.setRouteId(routeId);
                dto.setDeparture(departure);
                dto.setDestination(destination);
                dto.setDistanceKm(distanceKm);
                dto.setEstimatedDuration(estimatedDuration);
                RmiSyncClient.pushUpdate("ROUTE", dto);
            }
            return ok;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }
}
