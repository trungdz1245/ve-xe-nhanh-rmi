package com.bus.server.network;

import com.bus.common.dto.*;
import com.bus.common.enums.Role;
import com.bus.common.enums.TripStatus;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.Request;
import com.bus.common.protocol.Response;
import com.bus.common.protocol.ResponseCode;
import com.bus.server.repository.UserRepository;
import com.bus.server.service.*;
import com.google.gson.*;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Xử lý kết nối TCP Socket cho từng Client theo mô hình Newline-Delimited JSON.
 * Mỗi kết nối có một reader loop và phương thức gửi đồng bộ an toàn luồng (Thread-safe).
 */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private BufferedReader in;
    private BufferedWriter out;
    private volatile boolean running = true;
    private UserDTO currentUser;
    private final Gson gson = new Gson();

    // Services
    private final AuthService authService = new AuthService();
    private final AdminService adminService = new AdminService();
    private final CustomerService customerService = new CustomerService();
    private final DriverService driverService = new DriverService();
    private final ChatService chatService = new ChatService();
    private final UserRepository userRepository = new UserRepository();

    public ClientHandler(Socket socket) {
        this.socket = socket;
    }

    public UserDTO getCurrentUser() {
        return currentUser;
    }

    @Override
    public void run() {
        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

            String line;
            while (running && (line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                try {
                    Request req = gson.fromJson(line, Request.class);
                    Response res = handleRequest(req);
                    if (res != null) {
                        sendResponse(res);
                    }
                } catch (JsonSyntaxException e) {
                    sendResponse(Response.error("UNKNOWN", ResponseCode.VALIDATION_ERROR, "Định dạng JSON không hợp lệ"));
                } catch (Exception e) {
                    sendResponse(Response.error("UNKNOWN", ResponseCode.SERVER_ERROR, "Lỗi xử lý server: " + e.getMessage()));
                }
            }
        } catch (IOException e) {
            // Client ngắt kết nối
        } finally {
            close();
        }
    }

    private Response handleRequest(Request req) {
        String action = req.getAction();
        String reqId = req.getRequestId();
        JsonObject data = req.getDataAsJsonObject();

        // 1. Action không cần xác thực
        if (ProtocolConstants.ACTION_AUTH_LOGIN.equals(action)) {
            String u = data.get("username").getAsString();
            String p = data.get("password").getAsString();
            try {
                UserDTO user = authService.login(u, p);
                if (user != null) {
                    this.currentUser = user;
                    ClientManager.registerClient(user.getUsername(), this);
                    ClientManager.broadcastEvent(ProtocolConstants.EVENT_USER_STATUS, ClientManager.getOnlineUsers());
                    return Response.success(reqId, "Đăng nhập thành công!", gson.toJsonTree(user));
                } else {
                    return Response.error(reqId, ResponseCode.UNAUTHORIZED, "Tên đăng nhập hoặc mật khẩu không chính xác!");
                }
            } catch (Exception e) {
                return Response.error(reqId, ResponseCode.UNAUTHORIZED, e.getMessage());
            }
        }

        if (ProtocolConstants.ACTION_AUTH_REGISTER.equals(action)) {
            String u = data.get("username").getAsString();
            String p = data.get("password").getAsString();
            String email = data.has("email") ? data.get("email").getAsString() : "";
            String phone = data.has("phone") ? data.get("phone").getAsString() : "";
            String fullName = data.has("fullName") ? data.get("fullName").getAsString() : u;
            Role role = data.has("role") ? Role.valueOf(data.get("role").getAsString()) : Role.CUSTOMER;

            try {
                UserDTO registered = authService.register(u, p, email, phone, role, fullName);
                return Response.success(reqId, "Đăng ký tài khoản thành công!", gson.toJsonTree(registered));
            } catch (Exception e) {
                return Response.error(reqId, ResponseCode.DUPLICATE, e.getMessage());
            }
        }

        if (ProtocolConstants.ACTION_PING.equals(action)) {
            return Response.success(reqId, "PONG", null);
        }

        if (ProtocolConstants.ACTION_HEARTBEAT.equals(action)) {
            return Response.success(reqId, "HEARTBEAT_ACK", null);
        }

        // 2. Kiểm tra xác thực qua Token
        UserDTO sessionUser = SessionManager.getUser(req.getToken());
        if (sessionUser == null && currentUser != null) {
            sessionUser = currentUser;
        }

        if (sessionUser == null) {
            return Response.error(reqId, ResponseCode.UNAUTHORIZED, "Phiên đăng nhập đã hết hạn hoặc không hợp lệ!");
        }

        // 3. Xử lý các Action đã xác thực
        try {
            switch (action) {
                case ProtocolConstants.ACTION_AUTH_LOGOUT:
                    SessionManager.removeSession(req.getToken());
                    if (currentUser != null) {
                        ClientManager.unregisterClient(currentUser.getUsername(), this);
                        currentUser = null;
                        ClientManager.broadcastEvent(ProtocolConstants.EVENT_USER_STATUS, ClientManager.getOnlineUsers());
                    }
                    return Response.success(reqId, "Đã đăng xuất", null);

                case ProtocolConstants.ACTION_AUTH_CHANGE_PASSWORD:
                    String oldPass = data.get("oldPassword").getAsString();
                    String newPass = data.get("newPassword").getAsString();
                    boolean cpOk = authService.changePassword(sessionUser.getUserId(), oldPass, newPass);
                    return cpOk ? Response.success(reqId, "Đổi mật khẩu thành công!", null)
                            : Response.error(reqId, ResponseCode.VALIDATION_ERROR, "Không thể đổi mật khẩu");

                // ========== CUSTOMER ACTIONS ==========
                case ProtocolConstants.ACTION_TRIP_SEARCH:
                    String dep = data.has("departure") ? data.get("departure").getAsString() : null;
                    String dest = data.has("destination") ? data.get("destination").getAsString() : null;
                    String date = data.has("date") ? data.get("date").getAsString() : null;
                    List<TripDTO> trips = customerService.searchTrips(dep, dest, date);
                    return Response.success(reqId, "Thành công", gson.toJsonTree(trips));

                case ProtocolConstants.ACTION_TRIP_DETAIL:
                    long tdId = data.get("tripId").getAsLong();
                    TripDTO tripDetail = customerService.getTripDetail(tdId);
                    return Response.success(reqId, "Thành công", gson.toJsonTree(tripDetail));

                case ProtocolConstants.ACTION_SEAT_MAP:
                    long smTripId = data.get("tripId").getAsLong();
                    List<SeatDTO> seatMap = customerService.getSeatMap(smTripId);
                    return Response.success(reqId, "Thành công", gson.toJsonTree(seatMap));

                case ProtocolConstants.ACTION_SEAT_HOLD:
                    long holdTripId = data.get("tripId").getAsLong();
                    JsonArray sArr = data.getAsJsonArray("seatIds");
                    List<Long> holdSeatIds = new ArrayList<>();
                    for (JsonElement el : sArr) holdSeatIds.add(el.getAsLong());

                    Long custId = userRepository.getCustomerIdByUserId(sessionUser.getUserId());
                    if (custId == null) custId = sessionUser.getUserId();

                    boolean holdOk = customerService.holdSeats(holdTripId, holdSeatIds, custId);
                    return holdOk ? Response.success(reqId, "Giữ ghế thành công trong 5 phút!", null)
                            : Response.error(reqId, ResponseCode.SEAT_UNAVAILABLE, "Một số ghế đã có người giữ hoặc đặt!");

                case ProtocolConstants.ACTION_SEAT_RELEASE:
                    long relTripId = data.get("tripId").getAsLong();
                    JsonArray relArr = data.getAsJsonArray("seatIds");
                    List<Long> relSeatIds = new ArrayList<>();
                    for (JsonElement el : relArr) relSeatIds.add(el.getAsLong());
                    Long relCustId = userRepository.getCustomerIdByUserId(sessionUser.getUserId());
                    if (relCustId == null) relCustId = sessionUser.getUserId();
                    customerService.releaseSeats(relTripId, relSeatIds, relCustId);
                    return Response.success(reqId, "Đã giải phóng ghế", null);

                case ProtocolConstants.ACTION_BOOKING_CREATE:
                    long bTripId = data.get("tripId").getAsLong();
                    JsonArray bArr = data.getAsJsonArray("seatIds");
                    List<Long> bSeatIds = new ArrayList<>();
                    for (JsonElement el : bArr) bSeatIds.add(el.getAsLong());

                    Long bookingCustId = userRepository.getCustomerIdByUserId(sessionUser.getUserId());
                    if (bookingCustId == null) bookingCustId = sessionUser.getUserId();

                    String idemKey = (data.has("idempotencyKey") && !data.get("idempotencyKey").isJsonNull())
                            ? data.get("idempotencyKey").getAsString() : null;
                    BookingDTO newBooking = customerService.createBooking(bookingCustId, bTripId, bSeatIds, idemKey);
                    return Response.success(reqId, "Tạo đơn đặt vé thành công!", gson.toJsonTree(newBooking));

                case ProtocolConstants.ACTION_PAYMENT_CREATE:
                    long payBookingId = data.get("bookingId").getAsLong();
                    Long payCustId = userRepository.getCustomerIdByUserId(sessionUser.getUserId());
                    if (payCustId == null) payCustId = sessionUser.getUserId();
                    PaymentDTO payment = customerService.createPayment(payBookingId, payCustId);
                    // Tự động xác nhận thanh toán mô phỏng nếu có cờ confirmNow
                    if (data.has("confirmNow") && data.get("confirmNow").getAsBoolean()) {
                        customerService.confirmPayment(payBookingId, payment.getTransactionCode());
                        payment.setStatus("SUCCESS");
                    }
                    return Response.success(reqId, "Tạo giao dịch thanh toán thành công!", gson.toJsonTree(payment));

                case ProtocolConstants.ACTION_BOOKING_HISTORY:
                    Long histCustId = userRepository.getCustomerIdByUserId(sessionUser.getUserId());
                    if (histCustId == null) histCustId = sessionUser.getUserId();
                    List<BookingDTO> history = customerService.getBookingHistory(histCustId);
                    return Response.success(reqId, "Thành công", gson.toJsonTree(history));

                case ProtocolConstants.ACTION_BOOKING_CANCEL:
                    long cancelBkgId = data.get("bookingId").getAsLong();
                    Long cancelCustId = userRepository.getCustomerIdByUserId(sessionUser.getUserId());
                    if (cancelCustId == null) cancelCustId = sessionUser.getUserId();
                    boolean cancelOk = customerService.cancelBooking(cancelBkgId, cancelCustId);
                    return cancelOk ? Response.success(reqId, "Hủy vé thành công!", null)
                            : Response.error(reqId, ResponseCode.INVALID_STATE, "Không thể hủy đơn vé này");

                // ========== DRIVER ACTIONS ==========
                case ProtocolConstants.ACTION_DRIVER_TRIP_LIST:
                    Long driverId = userRepository.getDriverIdByUserId(sessionUser.getUserId());
                    if (driverId == null) driverId = sessionUser.getUserId();
                    List<TripDTO> driverTrips = driverService.getDriverTrips(driverId);
                    return Response.success(reqId, "Thành công", gson.toJsonTree(driverTrips));

                case ProtocolConstants.ACTION_DRIVER_PASSENGERS:
                    long dpTripId = data.get("tripId").getAsLong();
                    Long dpDriverId = userRepository.getDriverIdByUserId(sessionUser.getUserId());
                    if (dpDriverId == null) dpDriverId = sessionUser.getUserId();
                    List<BookingDTO> passengers = driverService.getTripPassengers(dpTripId, dpDriverId);
                    return Response.success(reqId, "Thành công", gson.toJsonTree(passengers));

                case ProtocolConstants.ACTION_DRIVER_TRIP_STATUS:
                    long dtsTripId = data.get("tripId").getAsLong();
                    TripStatus newStatus = TripStatus.valueOf(data.get("status").getAsString());
                    Long dtsDriverId = userRepository.getDriverIdByUserId(sessionUser.getUserId());
                    if (dtsDriverId == null) dtsDriverId = sessionUser.getUserId();
                    boolean dtsOk = driverService.updateTripStatus(dtsTripId, dtsDriverId, newStatus);
                    return dtsOk ? Response.success(reqId, "Cập nhật trạng thái chuyến xe thành công!", null)
                            : Response.error(reqId, ResponseCode.INVALID_STATE, "Cập nhật thất bại");

                case ProtocolConstants.ACTION_DRIVER_BOARDING:
                    long detailId = data.get("detailId").getAsLong();
                    boolean boarded = data.get("boarded").getAsBoolean();
                    boolean bdOk = driverService.updateBoarding(detailId, boarded);
                    return bdOk ? Response.success(reqId, "Điểm danh khách thành công!", null)
                            : Response.error(reqId, ResponseCode.SERVER_ERROR, "Lỗi điểm danh");

                case ProtocolConstants.ACTION_DRIVER_INCIDENT_CREATE:
                    long incTripId = data.get("tripId").getAsLong();
                    String desc = data.get("description").getAsString();
                    Long incDriverId = userRepository.getDriverIdByUserId(sessionUser.getUserId());
                    if (incDriverId == null) incDriverId = sessionUser.getUserId();
                    long incId = driverService.reportIncident(incTripId, incDriverId, desc);
                    return Response.success(reqId, "Báo cáo sự cố thành công!", gson.toJsonTree(incId));

                // ========== ADMIN ACTIONS ==========
                case ProtocolConstants.ACTION_ADMIN_DASHBOARD:
                    ensureAdmin(sessionUser);
                    Map<String, Object> stats = adminService.getDashboardStats();
                    return Response.success(reqId, "Thành công", gson.toJsonTree(stats));

                case ProtocolConstants.ACTION_ADMIN_USER_LIST:
                    ensureAdmin(sessionUser);
                    return Response.success(reqId, "Thành công", gson.toJsonTree(adminService.getAllUsers()));

                case ProtocolConstants.ACTION_ADMIN_USER_UPDATE:
                    ensureAdmin(sessionUser);
                    long editUserId = data.get("userId").getAsLong();
                    String efn = data.get("fullName").getAsString();
                    String eem = data.get("email").getAsString();
                    String eph = data.get("phone").getAsString();
                    Role er = Role.valueOf(data.get("role").getAsString());
                    String est = data.get("status").getAsString();
                    boolean editOk = adminService.updateUser(editUserId, efn, eem, eph, er, est);
                    return editOk ? Response.success(reqId, "Cập nhật người dùng thành công", null)
                            : Response.error(reqId, ResponseCode.SERVER_ERROR, "Lỗi cập nhật");

                case ProtocolConstants.ACTION_ADMIN_USER_LOCK:
                    ensureAdmin(sessionUser);
                    long lockUserId = data.get("userId").getAsLong();
                    boolean lock = data.get("locked").getAsBoolean();
                    boolean lockOk = adminService.lockUser(lockUserId, lock);
                    return lockOk ? Response.success(reqId, "Đã cập nhật trạng thái khóa", null)
                            : Response.error(reqId, ResponseCode.SERVER_ERROR, "Lỗi khóa tài khoản");

                case ProtocolConstants.ACTION_ADMIN_BUS_LIST:
                    return Response.success(reqId, "Thành công", gson.toJsonTree(adminService.getAllBuses()));

                case ProtocolConstants.ACTION_ADMIN_BUS_CREATE:
                    ensureAdmin(sessionUser);
                    String plate = data.get("plateNumber").getAsString();
                    String bType = data.get("busType").getAsString();
                    int tSeats = data.get("totalSeats").getAsInt();
                    long bId = adminService.createBus(plate, bType, tSeats);
                    return Response.success(reqId, "Tạo xe mới thành công!", gson.toJsonTree(bId));

                case ProtocolConstants.ACTION_ADMIN_ROUTE_LIST:
                    return Response.success(reqId, "Thành công", gson.toJsonTree(adminService.getAllRoutes()));

                case ProtocolConstants.ACTION_ADMIN_ROUTE_CREATE:
                    ensureAdmin(sessionUser);
                    String rDep = data.get("departure").getAsString();
                    String rDest = data.get("destination").getAsString();
                    double rDist = data.get("distanceKm").getAsDouble();
                    int rDur = data.get("estimatedDuration").getAsInt();
                    long rId = adminService.createRoute(rDep, rDest, rDist, rDur);
                    return Response.success(reqId, "Tạo tuyến đường thành công!", gson.toJsonTree(rId));

                case ProtocolConstants.ACTION_ADMIN_TRIP_LIST:
                    return Response.success(reqId, "Thành công", gson.toJsonTree(adminService.getAllTrips()));

                case ProtocolConstants.ACTION_ADMIN_TRIP_CREATE:
                    ensureAdmin(sessionUser);
                    TripDTO newTrip = gson.fromJson(data, TripDTO.class);
                    long ctId = adminService.createTrip(newTrip);
                    return Response.success(reqId, "Tạo chuyến xe thành công!", gson.toJsonTree(ctId));

                case ProtocolConstants.ACTION_ADMIN_TRIP_CANCEL:
                    ensureAdmin(sessionUser);
                    long cTripId = data.get("tripId").getAsLong();
                    adminService.cancelTrip(cTripId);
                    return Response.success(reqId, "Hủy chuyến xe thành công!", null);

                case ProtocolConstants.ACTION_ADMIN_BOOKING_LIST:
                    ensureAdmin(sessionUser);
                    return Response.success(reqId, "Thành công", gson.toJsonTree(adminService.getAllBookings()));

                case ProtocolConstants.ACTION_ADMIN_PAYMENT_LIST:
                    ensureAdmin(sessionUser);
                    return Response.success(reqId, "Thành công", gson.toJsonTree(adminService.getAllPayments()));

                case ProtocolConstants.ACTION_ADMIN_NOTIFICATION_SEND:
                    ensureAdmin(sessionUser);
                    String notifTitle = data.get("title").getAsString();
                    String notifContent = data.get("content").getAsString();
                    chatService.sendNotification(0, notifTitle, notifContent);
                    return Response.success(reqId, "Đã phát thông báo toàn hệ thống!", null);

                // ========== CHAT & CALL ==========
                case ProtocolConstants.ACTION_CHAT_SEND:
                    MessageDTO msg = gson.fromJson(data, MessageDTO.class);
                    msg.setSenderId(sessionUser.getUserId());
                    msg.setSenderUsername(sessionUser.getUsername());
                    msg.setSenderName(sessionUser.getFullName());
                    msg.setSenderRole(sessionUser.getRole().name());
                    MessageDTO saved = chatService.sendMessage(msg);
                    return Response.success(reqId, "Đã gửi tin nhắn", gson.toJsonTree(saved));

                case ProtocolConstants.ACTION_CHAT_HISTORY:
                    long u1 = sessionUser.getUserId();
                    Long u2 = data.has("receiverId") ? data.get("receiverId").getAsLong() : null;
                    long tId = data.has("tripId") ? data.get("tripId").getAsLong() : 0;
                    int lim = data.has("limit") ? data.get("limit").getAsInt() : 50;
                    List<MessageDTO> historyMsgs = chatService.getHistory(u1, u2, tId, lim);
                    return Response.success(reqId, "Thành công", gson.toJsonTree(historyMsgs));

                case ProtocolConstants.ACTION_NOTIFICATION_LIST:
                    List<NotificationDTO> notifs = chatService.getNotifications(sessionUser.getUserId());
                    return Response.success(reqId, "Thành công", gson.toJsonTree(notifs));

                case ProtocolConstants.ACTION_GET_ONLINE_USERS:
                    return Response.success(reqId, "Thành công", gson.toJsonTree(ClientManager.getOnlineUsers()));

                case ProtocolConstants.ACTION_VOICE_CALL_INITIATE:
                    String targetUser = data.get("to").getAsString();
                    ClientHandler targetH = ClientManager.getHandler(targetUser);
                    if (targetH != null) {
                        JsonObject ev = new JsonObject();
                        ev.addProperty("from", sessionUser.getUsername());
                        ev.addProperty("callerName", sessionUser.getFullName());
                        ev.addProperty("callerRole", sessionUser.getRole().name());
                        targetH.sendMessage(gson.toJson(new com.bus.common.protocol.Event(ProtocolConstants.EVENT_VOICE_CALL_INCOMING, ev)));
                        return Response.success(reqId, "Đang đổ chuông tới " + targetUser, null);
                    } else {
                        return Response.error(reqId, ResponseCode.NOT_FOUND, "Người nhận hiện đang Offline!");
                    }

                case ProtocolConstants.ACTION_VOICE_CALL_RESPONSE:
                    String caller = data.get("to").getAsString();
                    String callResponse = data.get("response").getAsString();
                    ClientHandler callerH = ClientManager.getHandler(caller);
                    if (callerH != null) {
                        String evName = "ACCEPTED".equalsIgnoreCase(callResponse) ?
                                ProtocolConstants.EVENT_VOICE_CALL_ACCEPTED : ProtocolConstants.EVENT_VOICE_CALL_REJECTED;
                        JsonObject ev = new JsonObject();
                        ev.addProperty("from", sessionUser.getUsername());
                        ev.addProperty("calleeName", sessionUser.getFullName());
                        callerH.sendMessage(gson.toJson(new com.bus.common.protocol.Event(evName, ev)));
                    }
                    return Response.success(reqId, "Đã phản hồi", null);

                case ProtocolConstants.ACTION_VOICE_CALL_END:
                    String otherUser = data.get("to").getAsString();
                    ClientHandler otherH = ClientManager.getHandler(otherUser);
                    if (otherH != null) {
                        JsonObject ev = new JsonObject();
                        ev.addProperty("from", sessionUser.getUsername());
                        otherH.sendMessage(gson.toJson(new com.bus.common.protocol.Event(ProtocolConstants.EVENT_VOICE_CALL_ENDED, ev)));
                    }
                    return Response.success(reqId, "Đã kết thúc cuộc gọi", null);

                default:
                    return Response.error(reqId, ResponseCode.NOT_FOUND, "Action không được hỗ trợ: " + action);
            }
        } catch (SecurityException se) {
            return Response.error(reqId, ResponseCode.FORBIDDEN, se.getMessage());
        } catch (Exception ex) {
            ex.printStackTrace();
            return Response.error(reqId, ResponseCode.SERVER_ERROR, ex.getMessage());
        }
    }

    private void ensureAdmin(UserDTO user) {
        if (user == null || user.getRole() != Role.ADMIN) {
            throw new SecurityException("Yêu cầu quyền Quản Trị Viên (ADMIN)!");
        }
    }

    public synchronized void sendResponse(Response res) {
        sendMessage(gson.toJson(res));
    }

    public synchronized boolean sendMessage(String json) {
        try {
            if (!running || socket == null || socket.isClosed() || out == null) {
                return false;
            }
            out.write(json);
            out.write("\n");
            out.flush();
            return true;
        } catch (IOException e) {
            running = false;
            return false;
        }
    }

    public void close() {
        running = false;
        if (currentUser != null) {
            ClientManager.unregisterClient(currentUser.getUsername(), this);
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_USER_STATUS, ClientManager.getOnlineUsers());
        }
        try {
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException ignored) {}
    }
}
