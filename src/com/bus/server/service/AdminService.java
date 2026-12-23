package com.bus.server.service;

import com.bus.common.dto.*;
import com.bus.common.enums.Role;
import com.bus.common.enums.TripStatus;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.repository.*;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminService {
    private final UserRepository userRepository = new UserRepository();
    private final BusRepository busRepository = new BusRepository();
    private final RouteRepository routeRepository = new RouteRepository();
    private final TripRepository tripRepository = new TripRepository();
    private final BookingRepository bookingRepository = new BookingRepository();
    private final PaymentRepository paymentRepository = new PaymentRepository();

    public Map<String, Object> getDashboardStats() {
        Map<String, Object> stats = new HashMap<>();
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {

            // Tổng doanh thu thực thu (chỉ tính payment SUCCESS)
            try (ResultSet rs = stmt.executeQuery("SELECT COALESCE(SUM(amount), 0) FROM payments WHERE status = 'SUCCESS'")) {
                stats.put("totalRevenue", rs.next() ? rs.getBigDecimal(1) : BigDecimal.ZERO);
            }
            // Tiền chưa thu từ đơn "Thanh toán khi lên xe" (CONFIRMED + PENDING)
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT COUNT(*), COALESCE(SUM(p.amount), 0) FROM payments p " +
                    "JOIN bookings b ON p.booking_id = b.booking_id " +
                    "WHERE b.status = 'CONFIRMED' AND p.provider = 'PAY_ON_BOARD' AND p.status = 'PENDING'")) {
                if (rs.next()) {
                    stats.put("pendingOnBoardCount", rs.getLong(1));
                    stats.put("pendingOnBoardRevenue", rs.getBigDecimal(2));
                }
            }
            // Tổng vé đã bán
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM booking_details WHERE status = 'CONFIRMED'")) {
                stats.put("totalTickets", rs.next() ? rs.getLong(1) : 0);
            }
            // Tổng chuyến xe
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM trips WHERE status != 'CANCELLED'")) {
                stats.put("totalTrips", rs.next() ? rs.getLong(1) : 0);
            }
            // Tổng xe khách
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM buses WHERE status = 'ACTIVE'")) {
                stats.put("totalBuses", rs.next() ? rs.getLong(1) : 0);
            }
            // Tổng khách hàng
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM users WHERE role = 'CUSTOMER'")) {
                stats.put("totalCustomers", rs.next() ? rs.getLong(1) : 0);
            }
            // Tổng vé đã bán (đơn confirmed)
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM bookings WHERE status = 'CONFIRMED'")) {
                stats.put("totalConfirmedBookings", rs.next() ? rs.getLong(1) : 0);
            }
            // Tổng tuyến đường
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM routes")) {
                stats.put("totalRoutes", rs.next() ? rs.getLong(1) : 0);
            }
            // Tổng sự cố đang mở
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM incidents WHERE status != 'RESOLVED'")) {
                stats.put("openIncidents", rs.next() ? rs.getLong(1) : 0);
            }
            // Tổng tài xế
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM users WHERE role = 'DRIVER'")) {
                stats.put("totalDrivers", rs.next() ? rs.getLong(1) : 0);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return stats;
    }

    public List<UserDTO> getAllUsers() { return userRepository.findAllUsers(); }
    public boolean updateUser(long userId, String fullName, String email, String phone, Role role, String status) {
        return userRepository.updateUser(userId, fullName, email, phone, role, status);
    }
    public boolean lockUser(long userId, boolean lock) { return userRepository.lockUser(userId, lock); }

    public List<BusDTO> getAllBuses() { return busRepository.findAllBuses(); }
    public long createBus(String plate, String type, int seats) { return busRepository.createBus(plate, type, seats); }
    public boolean updateBus(long busId, String plate, String type, int seats, String status) {
        return busRepository.updateBus(busId, plate, type, seats, status);
    }
    public boolean deleteBus(long busId) { return busRepository.deleteBus(busId); }

    public List<RouteDTO> getAllRoutes() { return routeRepository.findAllRoutes(); }
    public long createRoute(String dep, String dest, double dist, int dur) {
        return routeRepository.createRoute(dep, dest, dist, dur);
    }
    public boolean updateRoute(long routeId, String dep, String dest, double dist, int dur) {
        return routeRepository.updateRoute(routeId, dep, dest, dist, dur);
    }

    public List<TripDTO> getAllTrips() { return tripRepository.findAllTrips(); }
    public long createTrip(TripDTO trip) { return tripRepository.createTrip(trip); }
    public boolean updateTrip(TripDTO trip) { return tripRepository.updateTrip(trip); }
    public boolean cancelTrip(long tripId) { return tripRepository.cancelTrip(tripId); }
    public boolean assignDriver(long tripId, long driverId) { return tripRepository.assignDriver(tripId, driverId); }

    public List<BookingDTO> getAllBookings() { return bookingRepository.findAllBookings(); }

    /**
     * Admin hủy vé bất kỳ (isAdmin=true → bỏ qua kiểm tra owner).
     * Broadcast cập nhật ghế sau khi hủy.
     */
    public boolean cancelBooking(long bookingId) throws Exception {
        BookingDTO b = bookingRepository.findById(bookingId);
        boolean ok = bookingRepository.cancelBooking(bookingId, 0L, true);
        if (ok && b != null) {
            com.bus.server.network.ClientManager.broadcastEvent(
                    com.bus.common.protocol.ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, b.getTripId());
        }
        return ok;
    }

    public List<PaymentDTO> getAllPayments() { return paymentRepository.findAllPayments(); }

    public boolean markBookingPaidByAdmin(long bookingId, String refNote) throws Exception {
        BookingDTO b = bookingRepository.findById(bookingId);
        boolean ok = paymentRepository.markOnBoardPaid(bookingId, refNote);
        if (ok && b != null) {
            com.bus.server.network.ClientManager.broadcastEvent(
                    com.bus.common.protocol.ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, b.getTripId());
        }
        return ok;
    }

    public List<IncidentDTO> getAllIncidents() { return new IncidentRepository().findAll(); }
    public boolean updateIncidentStatus(long incidentId, String status) {
        return new IncidentRepository().updateStatus(incidentId, status);
    }
    public boolean deleteRoute(long routeId) {
        try (Connection conn = DatabaseConnection.getConnection();
             java.sql.PreparedStatement ps = conn.prepareStatement("DELETE FROM routes WHERE route_id = ?")) {
            ps.setLong(1, routeId);
            return ps.executeUpdate() > 0;
        } catch (Exception e) {
            throw new IllegalStateException("Không thể xóa tuyến đang có chuyến xe liên kết!");
        }
    }
}
