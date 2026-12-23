package com.bus.server.repository;

import com.bus.common.dto.BusDTO;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.rmi.sync.RmiSyncClient;
import shared.SyncPayload;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class BusRepository {

    public List<BusDTO> findAllBuses() {
        List<BusDTO> list = new ArrayList<>();
        String sql = "SELECT * FROM buses ORDER BY bus_id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new BusDTO(
                        rs.getLong("bus_id"),
                        rs.getString("plate_number"),
                        rs.getString("bus_type"),
                        rs.getInt("total_seats"),
                        rs.getString("status")
                ));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public BusDTO findById(long busId) {
        String sql = "SELECT * FROM buses WHERE bus_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, busId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new BusDTO(
                            rs.getLong("bus_id"),
                            rs.getString("plate_number"),
                            rs.getString("bus_type"),
                            rs.getInt("total_seats"),
                            rs.getString("status")
                    );
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public long createBus(String plateNumber, String busType, int totalSeats) {
        String sql = "INSERT INTO buses (plate_number, bus_type, total_seats, status) VALUES (?, ?, ?, 'ACTIVE')";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, plateNumber);
            ps.setString(2, busType);
            ps.setInt(3, totalSeats);
            ps.executeUpdate();
            try (ResultSet gk = ps.getGeneratedKeys()) {
                if (gk.next()) {
                    long busId = gk.getLong(1);
                    // Tự động tạo ghế cho xe
                    SeatRepository seatRepo = new SeatRepository();
                    seatRepo.generateSeatsForBus(conn, busId, totalSeats);
                    SyncPayload p = new SyncPayload()
                            .put("busId", busId)
                            .put("plateNumber", plateNumber)
                            .put("busType", busType)
                            .put("totalSeats", totalSeats)
                            .put("seats", seatRepo.findSeatsByBusId(conn, busId));
                    RmiSyncClient.pushAdd("BUS_WITH_SEATS", p);
                    return busId;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public boolean updateBus(long busId, String plateNumber, String busType, int totalSeats, String status) {
        String sql = "UPDATE buses SET plate_number = ?, bus_type = ?, total_seats = ?, status = ? WHERE bus_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, plateNumber);
            ps.setString(2, busType);
            ps.setInt(3, totalSeats);
            ps.setString(4, status);
            ps.setLong(5, busId);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                BusDTO dto = new BusDTO();
                dto.setBusId(busId);
                dto.setPlateNumber(plateNumber);
                dto.setBusType(busType);
                dto.setTotalSeats(totalSeats);
                dto.setStatus(status);
                RmiSyncClient.pushUpdate("BUS", dto);
            }
            return ok;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean deleteBus(long busId) {
        String sql = "UPDATE buses SET status = 'INACTIVE' WHERE bus_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, busId);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                RmiSyncClient.pushDelete("BUS", busId);
            }
            return ok;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }
}
