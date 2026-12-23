package com.bus.common.rmi;

import com.bus.common.dto.*;
import com.bus.common.enums.Role;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;
import java.util.Map;

/**
 * Giao diện RMI Remote Interface cho Hệ thống Đặt vé xe khách Vé xe nhanh.
 * Toàn bộ nghiệp vụ (Web Gateway, Desktop Client, RMI Console Client, Server Sync)
 * đều có thể gọi hàm từ xa trực tiếp trên Server thông qua Java RMI.
 */
public interface IBusBookingRmiService extends Remote {

    // ==========================================
    // 1. KIỂM TRA KẾT NỐI & THÔNG TIN HỆ THỐNG
    // ==========================================
    String ping() throws RemoteException;
    String getServerInfo() throws RemoteException;
    List<Map<String, Object>> getRecentActivityLogs(long afterId) throws RemoteException;
    void clearActivityLogs() throws RemoteException;

    // ==========================================
    // 2. XÁC THỰC NGƯỜI DÙNG (AUTHENTICATION)
    // ==========================================
    UserDTO login(String username, String password) throws RemoteException;
    UserDTO register(String username, String password, String email, String phone, String fullName) throws RemoteException;
    UserDTO register(String username, String password, String email, String phone, Role role, String fullName) throws RemoteException;

    // ==========================================
    // 3. NGHIỆP VỤ KHÁCH HÀNG (TRA CỨU & ĐẶT VÉ)
    // ==========================================
    List<TripDTO> searchTrips(String departure, String destination, String date) throws RemoteException;
    TripDTO getTripDetail(long tripId) throws RemoteException;
    List<SeatDTO> getSeatMap(long tripId) throws RemoteException;
    boolean holdSeats(long tripId, List<Long> seatIds, long customerId) throws RemoteException;
    void releaseSeats(long tripId, List<Long> seatIds, long customerId) throws RemoteException;
    BookingDTO createBooking(long customerId, long tripId, List<Long> seatIds) throws RemoteException;
    BookingDTO createBooking(long customerId, long tripId, List<Long> seatIds, String idempotencyKey) throws RemoteException;
    BookingDTO findBookingByCode(String code) throws RemoteException;
    BookingDTO findBookingById(long bookingId) throws RemoteException;
    BookingDTO findBookingByIdempotencyKey(String key) throws RemoteException;
    PaymentDTO createPayment(long bookingId, long customerId) throws RemoteException;
    PaymentDTO createPayment(long bookingId, long customerId, String method, String notifyEmail) throws RemoteException;
    boolean confirmPayment(long bookingId, String providerTxnNo) throws RemoteException;
    boolean confirmPayment(long bookingId, String providerTxnNo, String providerOverride, String notifyEmail) throws RemoteException;
    boolean confirmPaymentForCustomer(long bookingId, long customerId, String providerTxnNo, String providerOverride, String notifyEmail) throws RemoteException;
    String resolveNotifyEmail(long customerId, String notifyEmail) throws RemoteException;
    List<BookingDTO> getBookingHistory(long customerId) throws RemoteException;
    boolean cancelBooking(long bookingId, long customerId) throws RemoteException;

    // ==========================================
    // 4. NGHIỆP VỤ QUẢN TRỊ VIÊN (ADMIN DASHBOARD)
    // ==========================================
    Map<String, Object> getDashboardStats() throws RemoteException;
    List<RouteDTO> getAllRoutes() throws RemoteException;
    long createRoute(String departure, String destination, double distanceKm, int estimatedDuration) throws RemoteException;
    boolean updateRoute(long routeId, String departure, String destination, double distanceKm, int estimatedDuration) throws RemoteException;
    boolean deleteRoute(long routeId) throws RemoteException;
    List<BusDTO> getAllBuses() throws RemoteException;
    long createBus(String plateNumber, String busType, int totalSeats) throws RemoteException;
    boolean updateBus(long busId, String plateNumber, String busType, int totalSeats, String status) throws RemoteException;
    boolean deleteBus(long busId) throws RemoteException;
    List<TripDTO> getAllTrips() throws RemoteException;
    long createTrip(TripDTO trip) throws RemoteException;
    boolean cancelTrip(long tripId) throws RemoteException;
    List<BookingDTO> getAllBookings() throws RemoteException;
    boolean cancelBookingByAdmin(long bookingId) throws RemoteException;
    boolean markBookingPaidByAdmin(long bookingId, String refNote) throws RemoteException;
    List<UserDTO> getAllUsers() throws RemoteException;
    boolean lockUser(long userId, boolean lock) throws RemoteException;
    List<IncidentDTO> getAllIncidents() throws RemoteException;
    boolean updateIncidentStatus(long incidentId, String status) throws RemoteException;
}
