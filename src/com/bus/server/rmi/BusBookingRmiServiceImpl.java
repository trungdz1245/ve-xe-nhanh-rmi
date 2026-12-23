package com.bus.server.rmi;

import com.bus.common.dto.*;
import com.bus.common.enums.Role;
import com.bus.common.rmi.IBusBookingRmiService;
import com.bus.common.rmi.RmiActivityLog;
import com.bus.server.service.AdminService;
import com.bus.server.service.AuthService;
import com.bus.server.service.CustomerService;
import com.bus.spring.email.EmailService;

import java.net.InetAddress;
import java.rmi.RemoteException;
import java.rmi.server.RemoteServer;
import java.rmi.server.UnicastRemoteObject;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Hiện thực hóa RMI Remote Service cho hệ thống đặt vé xe khách Vé xe nhanh.
 * Nhận lời gọi hàm từ xa thông qua giao thức Java Remote Method Protocol (JRMP)
 * và ghi nhật ký hoạt động an toàn (không chứa mật khẩu/SQL) cho màn hình Client.
 */
public class BusBookingRmiServiceImpl extends UnicastRemoteObject implements IBusBookingRmiService {
    private static final long serialVersionUID = 1L;

    private static volatile EmailService sharedEmailService;
    private static volatile BusBookingRmiServiceImpl activeInstance;

    private final AuthService authService;
    private final CustomerService customerService;
    private final AdminService adminService;
    private final LocalDateTime startTime;

    public BusBookingRmiServiceImpl() throws RemoteException {
        this(0);
    }

    public BusBookingRmiServiceImpl(int port) throws RemoteException {
        super(port);
        this.authService = new AuthService();
        this.customerService = new CustomerService();
        this.adminService = new AdminService();
        this.startTime = LocalDateTime.now();
        if (sharedEmailService != null) {
            this.customerService.setEmailService(sharedEmailService);
        }
        activeInstance = this;
        RmiActivityLog.server().record("serverStart", "Java RMI Server đã khởi động và sẵn sàng nhận yêu cầu", "Server", "OK", 0);
    }

    public static void setSharedEmailService(EmailService emailService) {
        sharedEmailService = emailService;
        BusBookingRmiServiceImpl inst = activeInstance;
        if (inst != null) {
            inst.customerService.setEmailService(emailService);
        }
    }

    private String callerHost() {
        try {
            String host = RemoteServer.getClientHost();
            return (host != null && !host.isBlank()) ? host : "local";
        } catch (Exception e) {
            return "local";
        }
    }

    private void logActivity(String action, String summary, String status, long t0) {
        RmiActivityLog.server().record(action, summary, callerHost(), status, System.currentTimeMillis() - t0);
    }

    // ==========================================
    // 1. KIỂM TRA KẾT NỐI & THÔNG TIN HỆ THỐNG
    // ==========================================
    @Override
    public String ping() throws RemoteException {
        return "PONG: RMI Server đang hoạt động tốt lúc " +
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/yyyy"));
    }

    @Override
    public String getServerInfo() throws RemoteException {
        try {
            String hostName = InetAddress.getLocalHost().getHostName();
            String hostIp = RmiServerManager.getServerLanIp();
            if (hostIp == null || hostIp.isBlank()) {
                hostIp = InetAddress.getLocalHost().getHostAddress();
            }
            return String.format(
                    "Vé xe nhanh RMI Server [Host: %s, IP: %s, Started: %s, Java: %s]",
                    hostName,
                    hostIp,
                    startTime.format(DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/yyyy")),
                    System.getProperty("java.version")
            );
        } catch (Exception e) {
            return "Vé xe nhanh RMI Server (Running)";
        }
    }

    @Override
    public List<Map<String, Object>> getRecentActivityLogs(long afterId) throws RemoteException {
        return RmiActivityLog.server().getSince(afterId);
    }

    @Override
    public void clearActivityLogs() throws RemoteException {
        RmiActivityLog.server().clear();
        logActivity("clearLogs", "Đã xóa lịch sử hiển thị nhật ký RMI", "OK", System.currentTimeMillis());
    }

    // ==========================================
    // 2. XÁC THỰC NGƯỜI DÙNG (AUTHENTICATION)
    // ==========================================
    @Override
    public UserDTO login(String username, String password) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            UserDTO user = authService.login(username, password);
            if (user != null) {
                System.out.println("[RMI] login thành công: " + username + " (" + user.getRole() + ")");
                logActivity("login", "Đăng nhập thành công: " + username + " (" + user.getRole() + ")", "OK", t0);
            } else {
                System.out.println("[RMI] login thất bại: " + username);
                logActivity("login", "Đăng nhập thất bại: " + username + " (sai tài khoản/mật khẩu)", "ERROR", t0);
            }
            return user;
        } catch (Exception e) {
            System.err.println("[RMI] Lỗi login: " + e.getMessage());
            logActivity("login", "Lỗi đăng nhập " + username + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public UserDTO register(String username, String password, String email, String phone, String fullName) throws RemoteException {
        return register(username, password, email, phone, Role.CUSTOMER, fullName);
    }

    @Override
    public UserDTO register(String username, String password, String email, String phone, Role role, String fullName) throws RemoteException {
        long t0 = System.currentTimeMillis();
        Role safeRole = role != null ? role : Role.CUSTOMER;
        try {
            UserDTO user = authService.register(username, password, email, phone, safeRole, fullName);
            System.out.println("[RMI] register thành công: " + username + " (" + safeRole + ")");
            logActivity("register", "Đăng ký tài khoản mới: " + username + " (" + safeRole + ")", "OK", t0);
            return user;
        } catch (Exception e) {
            System.err.println("[RMI] Lỗi register: " + e.getMessage());
            logActivity("register", "Đăng ký thất bại (" + username + "): " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    // ==========================================
    // 3. NGHIỆP VỤ KHÁCH HÀNG (TRA CỨU & ĐẶT VÉ)
    // ==========================================
    @Override
    public List<TripDTO> searchTrips(String departure, String destination, String date) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            List<TripDTO> list = customerService.searchTrips(departure, destination, date);
            int count = list != null ? list.size() : 0;
            String filter = (departure != null ? departure : "Tất cả") + " → " + (destination != null ? destination : "Tất cả");
            if (date != null && !date.isBlank()) filter += " (" + date + ")";
            System.out.println("[RMI] searchTrips(" + filter + ") => " + count + " chuyến");
            logActivity("searchTrips", "Tìm chuyến [" + filter + "] → trả về " + count + " chuyến", "OK", t0);
            return list;
        } catch (Exception e) {
            logActivity("searchTrips", "Lỗi tìm chuyến: " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public TripDTO getTripDetail(long tripId) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            TripDTO dto = customerService.getTripDetail(tripId);
            logActivity("getTripDetail", "Xem chi tiết chuyến #" + tripId, dto != null ? "OK" : "ERROR", t0);
            return dto;
        } catch (Exception e) {
            logActivity("getTripDetail", "Lỗi xem chuyến #" + tripId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public List<SeatDTO> getSeatMap(long tripId) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            List<SeatDTO> seats = customerService.getSeatMap(tripId);
            logActivity("getSeatMap", "Tải sơ đồ ghế chuyến #" + tripId + " (" + (seats != null ? seats.size() : 0) + " ghế)", "OK", t0);
            return seats;
        } catch (Exception e) {
            logActivity("getSeatMap", "Lỗi tải sơ đồ ghế chuyến #" + tripId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean holdSeats(long tripId, List<Long> seatIds, long customerId) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = customerService.holdSeats(tripId, seatIds, customerId);
            System.out.println("[RMI] holdSeats(trip=" + tripId + ", seats=" + seatIds + ", cust=" + customerId + ") => " + ok);
            logActivity("holdSeats",
                    (ok ? "Giữ ghế thành công" : "Giữ ghế thất bại (đã có người giữ/đặt)") + " · chuyến #" + tripId + " · ghế " + seatIds,
                    ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("holdSeats", "Lỗi giữ ghế chuyến #" + tripId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public void releaseSeats(long tripId, List<Long> seatIds, long customerId) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            customerService.releaseSeats(tripId, seatIds, customerId);
            System.out.println("[RMI] releaseSeats(trip=" + tripId + ", seats=" + seatIds + ", cust=" + customerId + ")");
            logActivity("releaseSeats", "Giải phóng ghế " + seatIds + " chuyến #" + tripId, "OK", t0);
        } catch (Exception e) {
            logActivity("releaseSeats", "Lỗi giải phóng ghế: " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public BookingDTO createBooking(long customerId, long tripId, List<Long> seatIds) throws RemoteException {
        return createBooking(customerId, tripId, seatIds, null);
    }

    @Override
    public BookingDTO createBooking(long customerId, long tripId, List<Long> seatIds, String idempotencyKey) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            BookingDTO b = customerService.createBooking(customerId, tripId, seatIds, idempotencyKey);
            String code = b != null ? b.getBookingCode() : "null";
            System.out.println("[RMI] createBooking(cust=" + customerId + ", trip=" + tripId + ", seats=" + seatIds + ") => " + code);
            logActivity("createBooking", "Đặt vé thành công mã " + code + " · chuyến #" + tripId + " · ghế " + seatIds, "OK", t0);
            return b;
        } catch (Exception e) {
            logActivity("createBooking", "Từ chối đặt vé trùng/lỗi (chuyến #" + tripId + ", ghế " + seatIds + "): " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public BookingDTO findBookingByCode(String code) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            BookingDTO b = customerService.findBookingByCode(code);
            logActivity("findBookingByCode", "Tra cứu mã vé " + code + (b != null ? " → tìm thấy" : " → không có"), b != null ? "OK" : "ERROR", t0);
            return b;
        } catch (Exception e) {
            logActivity("findBookingByCode", "Lỗi tra cứu mã vé " + code + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public BookingDTO findBookingById(long bookingId) throws RemoteException {
        try {
            return customerService.findBookingById(bookingId);
        } catch (Exception e) {
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public BookingDTO findBookingByIdempotencyKey(String key) throws RemoteException {
        try {
            return customerService.findBookingByIdempotencyKey(key);
        } catch (Exception e) {
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public PaymentDTO createPayment(long bookingId, long customerId) throws RemoteException {
        return createPayment(bookingId, customerId, "QR_DIRECT", null);
    }

    @Override
    public PaymentDTO createPayment(long bookingId, long customerId, String method, String notifyEmail) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            PaymentDTO pay = customerService.createPayment(bookingId, customerId, method, notifyEmail);
            String mLabel = "PAY_ON_BOARD".equalsIgnoreCase(method) ? "Trả khi lên xe" : "QR trực tiếp (giữ 30p)";
            System.out.println("[RMI] createPayment(booking=" + bookingId + ", method=" + method + ") => " + (pay != null ? pay.getTransactionCode() : "null"));
            logActivity("createPayment", "Khởi tạo thanh toán [" + mLabel + "] cho đơn #" + bookingId, "OK", t0);
            return pay;
        } catch (Exception e) {
            logActivity("createPayment", "Lỗi tạo thanh toán đơn #" + bookingId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean confirmPayment(long bookingId, String providerTxnNo) throws RemoteException {
        return confirmPayment(bookingId, providerTxnNo, null, null);
    }

    @Override
    public boolean confirmPayment(long bookingId, String providerTxnNo, String providerOverride, String notifyEmail) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = customerService.confirmPayment(bookingId, providerTxnNo, providerOverride, notifyEmail);
            System.out.println("[RMI] confirmPayment(booking=" + bookingId + ", txn=" + providerTxnNo + ") => " + ok);
            logActivity("confirmPayment", (ok ? "Xác nhận thanh toán thành công" : "Không thể xác nhận thanh toán") + " · đơn #" + bookingId, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("confirmPayment", "Lỗi xác nhận thanh toán đơn #" + bookingId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean confirmPaymentForCustomer(long bookingId, long customerId, String providerTxnNo, String providerOverride, String notifyEmail) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = customerService.confirmPaymentForCustomer(bookingId, customerId, providerTxnNo, providerOverride, notifyEmail);
            System.out.println("[RMI] confirmPaymentForCustomer(booking=" + bookingId + ", cust=" + customerId + ") => " + ok);
            logActivity("confirmPayment", (ok ? "Xác nhận thanh toán QR thành công" : "Xác nhận thanh toán QR thất bại") + " · đơn #" + bookingId, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("confirmPayment", "Lỗi xác nhận QR đơn #" + bookingId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public String resolveNotifyEmail(long customerId, String notifyEmail) throws RemoteException {
        try {
            return customerService.resolveNotifyEmail(customerId, notifyEmail);
        } catch (Exception e) {
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public List<BookingDTO> getBookingHistory(long customerId) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            List<BookingDTO> list = customerService.getBookingHistory(customerId);
            logActivity("getBookingHistory", "Xem lịch sử vé khách #" + customerId + " (" + (list != null ? list.size() : 0) + " đơn)", "OK", t0);
            return list;
        } catch (Exception e) {
            logActivity("getBookingHistory", "Lỗi tải lịch sử vé: " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean cancelBooking(long bookingId, long customerId) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = customerService.cancelBooking(bookingId, customerId);
            System.out.println("[RMI] cancelBooking(booking=" + bookingId + ", cust=" + customerId + ") => " + ok);
            logActivity("cancelBooking", (ok ? "Hủy vé & mở lại ghế thành công" : "Hủy vé thất bại") + " · đơn #" + bookingId, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("cancelBooking", "Lỗi hủy đơn #" + bookingId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    // ==========================================
    // 4. NGHIỆP VỤ QUẢN TRỊ VIÊN (ADMIN DASHBOARD)
    // ==========================================
    @Override
    public Map<String, Object> getDashboardStats() throws RemoteException {
        try {
            return adminService.getDashboardStats();
        } catch (Exception e) {
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public List<RouteDTO> getAllRoutes() throws RemoteException {
        try {
            return adminService.getAllRoutes();
        } catch (Exception e) {
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public long createRoute(String departure, String destination, double distanceKm, int estimatedDuration) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            long id = adminService.createRoute(departure, destination, distanceKm, estimatedDuration);
            logActivity("createRoute", "Thêm tuyến mới: " + departure + " → " + destination + " (#" + id + ")", id > 0 ? "OK" : "ERROR", t0);
            return id;
        } catch (Exception e) {
            logActivity("createRoute", "Lỗi thêm tuyến: " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean updateRoute(long routeId, String departure, String destination, double distanceKm, int estimatedDuration) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = adminService.updateRoute(routeId, departure, destination, distanceKm, estimatedDuration);
            logActivity("updateRoute", "Cập nhật tuyến #" + routeId + ": " + departure + " → " + destination, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("updateRoute", "Lỗi cập nhật tuyến #" + routeId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean deleteRoute(long routeId) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = adminService.deleteRoute(routeId);
            logActivity("deleteRoute", "Xóa tuyến #" + routeId, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("deleteRoute", "Lỗi xóa tuyến #" + routeId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public List<BusDTO> getAllBuses() throws RemoteException {
        try {
            return adminService.getAllBuses();
        } catch (Exception e) {
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public long createBus(String plateNumber, String busType, int totalSeats) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            long id = adminService.createBus(plateNumber, busType, totalSeats);
            logActivity("createBus", "Thêm xe " + plateNumber + " (" + busType + ", " + totalSeats + " ghế)", id > 0 ? "OK" : "ERROR", t0);
            return id;
        } catch (Exception e) {
            logActivity("createBus", "Lỗi thêm xe " + plateNumber + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean updateBus(long busId, String plateNumber, String busType, int totalSeats, String status) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = adminService.updateBus(busId, plateNumber, busType, totalSeats, status);
            logActivity("updateBus", "Cập nhật xe #" + busId + " (" + plateNumber + ")", ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("updateBus", "Lỗi cập nhật xe #" + busId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean deleteBus(long busId) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = adminService.deleteBus(busId);
            logActivity("deleteBus", "Ngừng hoạt động xe #" + busId, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("deleteBus", "Lỗi xóa xe #" + busId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public List<TripDTO> getAllTrips() throws RemoteException {
        try {
            return adminService.getAllTrips();
        } catch (Exception e) {
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public long createTrip(TripDTO trip) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            long id = adminService.createTrip(trip);
            logActivity("createTrip", "Tạo chuyến mới #" + id + " (" + (trip != null ? trip.getDeparture() + " → " + trip.getDestination() : "") + ")", id > 0 ? "OK" : "ERROR", t0);
            return id;
        } catch (Exception e) {
            logActivity("createTrip", "Lỗi tạo chuyến: " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean cancelTrip(long tripId) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = adminService.cancelTrip(tripId);
            logActivity("cancelTrip", "Admin hủy chuyến #" + tripId, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("cancelTrip", "Lỗi hủy chuyến #" + tripId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public List<BookingDTO> getAllBookings() throws RemoteException {
        try {
            return adminService.getAllBookings();
        } catch (Exception e) {
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean cancelBookingByAdmin(long bookingId) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = adminService.cancelBooking(bookingId);
            logActivity("cancelBookingByAdmin", "Admin hủy đơn vé #" + bookingId, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("cancelBookingByAdmin", "Lỗi Admin hủy đơn #" + bookingId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean markBookingPaidByAdmin(long bookingId, String refNote) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = adminService.markBookingPaidByAdmin(bookingId, refNote);
            logActivity("markBookingPaidByAdmin", "Admin xác nhận đã thu tiền đơn #" + bookingId, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("markBookingPaidByAdmin", "Lỗi thu tiền đơn #" + bookingId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public List<UserDTO> getAllUsers() throws RemoteException {
        try {
            return adminService.getAllUsers();
        } catch (Exception e) {
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean lockUser(long userId, boolean lock) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = adminService.lockUser(userId, lock);
            logActivity("lockUser", (lock ? "Khóa" : "Mở khóa") + " tài khoản #" + userId, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("lockUser", "Lỗi cập nhật khóa tài khoản #" + userId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public List<IncidentDTO> getAllIncidents() throws RemoteException {
        try {
            return adminService.getAllIncidents();
        } catch (Exception e) {
            throw new RemoteException(e.getMessage(), e);
        }
    }

    @Override
    public boolean updateIncidentStatus(long incidentId, String status) throws RemoteException {
        long t0 = System.currentTimeMillis();
        try {
            boolean ok = adminService.updateIncidentStatus(incidentId, status);
            logActivity("updateIncidentStatus", "Cập nhật sự cố #" + incidentId + " → " + status, ok ? "OK" : "ERROR", t0);
            return ok;
        } catch (Exception e) {
            logActivity("updateIncidentStatus", "Lỗi cập nhật sự cố #" + incidentId + ": " + e.getMessage(), "ERROR", t0);
            throw new RemoteException(e.getMessage(), e);
        }
    }
}
