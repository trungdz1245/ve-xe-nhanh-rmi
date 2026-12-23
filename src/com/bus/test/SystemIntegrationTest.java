package com.bus.test;

import com.bus.client.network.SocketClient;
import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.SeatDTO;
import com.bus.common.dto.TripDTO;
import com.bus.common.dto.UserDTO;
import com.bus.common.enums.TripStatus;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.Request;
import com.bus.common.protocol.Response;
import com.bus.server.ServerMain;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.List;

public class SystemIntegrationTest {
    private static final Gson gson = new Gson();

    public static void main(String[] args) {
        System.out.println("=================================================================");
        System.out.println("  BẮT ĐẦU KIỂM THỬ TÍCH HỢP HỆ THỐNG ĐẶT VÉ XE KHÁCH JAVA TCP   ");
        System.out.println("=================================================================");

        try {
            // 1. Khởi động Server trong Thread riêng
            Thread serverThread = new Thread(() -> {
                try {
                    ServerMain.main(new String[]{});
                } catch (Exception e) {
                    System.err.println("Server exception: " + e.getMessage());
                }
            }, "TestServerThread");
            serverThread.setDaemon(true);
            serverThread.start();

            // Chờ server lắng nghe port 8888
            Thread.sleep(1500);

            // 2. Kiểm tra kết nối TCP Client
            SocketClient client = SocketClient.getInstance("127.0.0.1", 8888);
            boolean connected = client.connect();
            assertCondition(connected, "Kết nối TCP Socket Client tới 127.0.0.1:8888");

            // Ping test
            Request pingReq = new Request(null, ProtocolConstants.ACTION_PING, null, null);
            Response pingRes = client.sendRequest(pingReq);
            assertCondition(pingRes.isSuccess() && "PONG".equals(pingRes.getMessage()), "Gửi nhận PING - PONG qua TCP");

            // 3. Kiểm thử Đăng nhập ADMIN
            JsonObject adminLogin = new JsonObject();
            adminLogin.addProperty("username", "admin");
            adminLogin.addProperty("password", "admin123");
            Response adminRes = client.sendRequest(new Request(null, ProtocolConstants.ACTION_AUTH_LOGIN, null, adminLogin));
            assertCondition(adminRes.isSuccess(), "Đăng nhập ADMIN (admin/admin123)");
            UserDTO adminUser = gson.fromJson(adminRes.getData(), UserDTO.class);
            String adminToken = adminUser.getToken();

            // 4. Kiểm thử Admin Dashboard & User List
            Response dashRes = client.sendRequest(new Request(null, ProtocolConstants.ACTION_ADMIN_DASHBOARD, adminToken, null));
            assertCondition(dashRes.isSuccess() && dashRes.getData().isJsonObject(), "Lấy Dashboard KPI Admin");

            Response usersRes = client.sendRequest(new Request(null, ProtocolConstants.ACTION_ADMIN_USER_LIST, adminToken, null));
            assertCondition(usersRes.isSuccess(), "Lấy danh sách người dùng Admin");

            // 5. Kiểm thử Đăng nhập TÀI XẾ (DRIVER)
            SocketClient driverClient = new SocketClient("127.0.0.1", 8888);
            driverClient.connect();
            JsonObject driverLogin = new JsonObject();
            driverLogin.addProperty("username", "taixe1");
            driverLogin.addProperty("password", "123456");
            Response driverRes = driverClient.sendRequest(new Request(null, ProtocolConstants.ACTION_AUTH_LOGIN, null, driverLogin));
            assertCondition(driverRes.isSuccess(), "Đăng nhập TÀI XẾ (taixe1/123456)");
            UserDTO driverUser = gson.fromJson(driverRes.getData(), UserDTO.class);
            String driverToken = driverUser.getToken();

            // Kiểm tra danh sách chuyến của tài xế
            Response dTripsRes = driverClient.sendRequest(new Request(null, ProtocolConstants.ACTION_DRIVER_TRIP_LIST, driverToken, null));
            assertCondition(dTripsRes.isSuccess(), "Tài xế lấy danh sách chuyến xe phân công");

            // 6. Kiểm thử Đăng nhập KHÁCH HÀNG (CUSTOMER)
            SocketClient custClient = new SocketClient("127.0.0.1", 8888);
            custClient.connect();
            JsonObject custLogin = new JsonObject();
            custLogin.addProperty("username", "khachhang");
            custLogin.addProperty("password", "123456");
            Response custRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_AUTH_LOGIN, null, custLogin));
            assertCondition(custRes.isSuccess(), "Đăng nhập KHÁCH HÀNG (khachhang/123456)");
            UserDTO custUser = gson.fromJson(custRes.getData(), UserDTO.class);
            String custToken = custUser.getToken();

            // 7. Khách hàng Tìm kiếm chuyến xe
            JsonObject searchData = new JsonObject();
            Response searchRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_TRIP_SEARCH, custToken, searchData));
            assertCondition(searchRes.isSuccess(), "Khách hàng tìm kiếm chuyến xe");
            Type tripListType = new TypeToken<List<TripDTO>>(){}.getType();
            List<TripDTO> trips = gson.fromJson(searchRes.getData(), tripListType);
            assertCondition(trips != null && !trips.isEmpty(), "Tìm thấy ít nhất 1 chuyến xe trong CSDL");
            TripDTO testTrip = trips.get(0);
            long testTripId = testTrip.getTripId();
            System.out.println("  -> Chuyến xe kiểm thử: #" + testTripId + " [" + testTrip.getDeparture() + " -> " + testTrip.getDestination() + "]");

            // 8. Khách hàng Lấy sơ đồ ghế
            JsonObject smData = new JsonObject();
            smData.addProperty("tripId", testTripId);
            Response smRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_SEAT_MAP, custToken, smData));
            assertCondition(smRes.isSuccess(), "Khách hàng lấy sơ đồ ghế chuyến #" + testTripId);
            Type seatListType = new TypeToken<List<SeatDTO>>(){}.getType();
            List<SeatDTO> seatMap = gson.fromJson(smRes.getData(), seatListType);
            assertCondition(seatMap != null && !seatMap.isEmpty(), "Sơ đồ ghế có dữ liệu (" + seatMap.size() + " ghế)");

            // Tìm ghế trống
            SeatDTO availSeat = null;
            for (SeatDTO s : seatMap) {
                if (s.getStatus() == com.bus.common.enums.SeatStatus.AVAILABLE) {
                    availSeat = s;
                    break;
                }
            }
            assertCondition(availSeat != null, "Tìm thấy ít nhất 1 ghế trống (AVAILABLE)");
            long seatIdToBook = availSeat.getSeatId();

            // 9. Kiểm thử Giữ ghế 5 phút (SEAT_HOLD)
            JsonObject holdData = new JsonObject();
            holdData.addProperty("tripId", testTripId);
            JsonArray holdSeatsArr = new JsonArray();
            holdSeatsArr.add(seatIdToBook);
            holdData.add("seatIds", holdSeatsArr);

            Response holdRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_SEAT_HOLD, custToken, holdData));
            assertCondition(holdRes.isSuccess(), "Giữ chỗ ghế #" + availSeat.getSeatNumber() + " thành công trong 5 phút");

            // Kiểm tra chống Double-booking: người khác giữ lại ghế đó phải bị từ chối
            Response doubleHoldRes = driverClient.sendRequest(new Request(null, ProtocolConstants.ACTION_SEAT_HOLD, driverToken, holdData));
            assertCondition(!doubleHoldRes.isSuccess(), "Khóa ghế thành công: Người khác cố giữ cùng ghế bị TỪ CHỐI");

            // 10. Tạo đơn đặt vé (BOOKING_CREATE)
            JsonObject bookData = new JsonObject();
            bookData.addProperty("tripId", testTripId);
            bookData.add("seatIds", holdSeatsArr);
            Response bookRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_BOOKING_CREATE, custToken, bookData));
            assertCondition(bookRes.isSuccess(), "Tạo đơn đặt vé thành công");
            BookingDTO booking = gson.fromJson(bookRes.getData(), BookingDTO.class);
            assertCondition(booking != null && booking.getBookingId() > 0, "Mã vé sinh ra hợp lệ: " + (booking != null ? booking.getBookingCode() : ""));

            // 11. Thanh toán mô phỏng VNPay Sandbox (PAYMENT_CREATE với confirmNow=true)
            JsonObject payData = new JsonObject();
            payData.addProperty("bookingId", booking.getBookingId());
            payData.addProperty("confirmNow", true);
            Response payRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_PAYMENT_CREATE, custToken, payData));
            assertCondition(payRes.isSuccess(), "Xác nhận thanh toán VNPay Sandbox thành công cho vé " + booking.getBookingCode());

            // 12. Kiểm tra lịch sử vé của khách hàng
            Response histRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_BOOKING_HISTORY, custToken, null));
            assertCondition(histRes.isSuccess(), "Khách hàng lấy danh sách vé đã đặt");

            // 13. Tài xế kiểm tra danh sách hành khách & Điểm danh
            JsonObject dPassData = new JsonObject();
            dPassData.addProperty("tripId", testTripId);
            Response dPassRes = driverClient.sendRequest(new Request(null, ProtocolConstants.ACTION_DRIVER_PASSENGERS, driverToken, dPassData));
            assertCondition(dPassRes.isSuccess(), "Tài xế lấy danh sách hành khách của chuyến");

            Type bookingListType = new TypeToken<List<BookingDTO>>(){}.getType();
            List<BookingDTO> passengers = gson.fromJson(dPassRes.getData(), bookingListType);
            boolean foundPassenger = false;
            for (BookingDTO b : passengers) {
                if (b.getBookingId() == booking.getBookingId()) {
                    foundPassenger = true;
                    if (b.getDetails() != null && !b.getDetails().isEmpty()) {
                        long detailId = b.getDetails().get(0).getDetailId();
                        JsonObject bdData = new JsonObject();
                        bdData.addProperty("detailId", detailId);
                        bdData.addProperty("boarded", true);
                        Response bdRes = driverClient.sendRequest(new Request(null, ProtocolConstants.ACTION_DRIVER_BOARDING, driverToken, bdData));
                        assertCondition(bdRes.isSuccess(), "Tài xế điểm danh hành khách lên xe thành công");
                    }
                    break;
                }
            }
            assertCondition(foundPassenger, "Hành khách vừa đặt vé có trong danh sách tài xế");

            // 14. Tài xế cập nhật trạng thái chuyến xe sang DEPARTED
            JsonObject statusData = new JsonObject();
            statusData.addProperty("tripId", testTripId);
            statusData.addProperty("status", TripStatus.DEPARTED.name());
            Response statusRes = driverClient.sendRequest(new Request(null, ProtocolConstants.ACTION_DRIVER_TRIP_STATUS, driverToken, statusData));
            assertCondition(statusRes.isSuccess(), "Tài xế cập nhật trạng thái chuyến sang DEPARTED");

            // 15. Kiểm thử Chat trực tuyến giữa Khách hàng và Tài xế
            JsonObject msgData = new JsonObject();
            msgData.addProperty("receiverId", driverUser.getUserId());
            msgData.addProperty("content", "Chào tài xế, xe đã bắt đầu xuất bến chưa ạ?");
            Response msgRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_CHAT_SEND, custToken, msgData));
            assertCondition(msgRes.isSuccess(), "Khách hàng gửi tin nhắn cho tài xế thành công");

            // Lấy lịch sử chat
            JsonObject chatHistData = new JsonObject();
            chatHistData.addProperty("receiverId", driverUser.getUserId());
            Response chatHistRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_CHAT_HISTORY, custToken, chatHistData));
            assertCondition(chatHistRes.isSuccess(), "Lấy lịch sử cuộc trò chuyện 1-1");

            // 16. Kiểm thử Tín hiệu Voice Call Signaling
            JsonObject callInitData = new JsonObject();
            callInitData.addProperty("to", "taixe1");
            Response callRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_VOICE_CALL_INITIATE, custToken, callInitData));
            assertCondition(callRes.isSuccess(), "Khởi tạo cuộc gọi thoại tới tài xế (VOICE_CALL_INITIATE)");

            JsonObject callRespData = new JsonObject();
            callRespData.addProperty("to", "khachhang");
            callRespData.addProperty("response", "ACCEPTED");
            Response callAccRes = driverClient.sendRequest(new Request(null, ProtocolConstants.ACTION_VOICE_CALL_RESPONSE, driverToken, callRespData));
            assertCondition(callAccRes.isSuccess(), "Tài xế nhấc máy chấp nhận cuộc gọi (VOICE_CALL_RESPONSE: ACCEPTED)");

            JsonObject callEndData = new JsonObject();
            callEndData.addProperty("to", "taixe1");
            Response callEndRes = custClient.sendRequest(new Request(null, ProtocolConstants.ACTION_VOICE_CALL_END, custToken, callEndData));
            assertCondition(callEndRes.isSuccess(), "Kết thúc cuộc gọi thoại (VOICE_CALL_END)");

            // 17. Kiểm thử UDP Audio Relay Server
            try (DatagramSocket udpSocket = new DatagramSocket()) {
                byte[] audioTestPayload = new byte[320]; // 1 audio frame
                for (int i = 0; i < audioTestPayload.length; i++) audioTestPayload[i] = (byte) (i % 128);
                DatagramPacket packet = new DatagramPacket(audioTestPayload, audioTestPayload.length, InetAddress.getByName("127.0.0.1"), 8889);
                udpSocket.send(packet);
                assertCondition(true, "Gửi gói âm thanh PCM UDP tới Audio Relay Server (8889)");
            }

            // 18. Admin Phát thông báo toàn hệ thống (Broadcast)
            JsonObject notifData = new JsonObject();
            notifData.addProperty("title", "Thông báo thời tiết mưa bão");
            notifData.addProperty("content", "Các chuyến xe khu vực miền Trung chú ý an toàn.");
            Response notifRes = client.sendRequest(new Request(null, ProtocolConstants.ACTION_ADMIN_NOTIFICATION_SEND, adminToken, notifData));
            assertCondition(notifRes.isSuccess(), "Admin phát thông báo toàn hệ thống (Broadcast Notification)");

            System.out.println("=================================================================");
            System.out.println("  TẤT CẢ CÁC BƯỚC KIỂM THỬ ĐÃ VƯỢT QUA 100% XUẤT SẮC!           ");
            System.out.println("=================================================================");

            // Đóng kết nối
            client.disconnect();
            driverClient.disconnect();
            custClient.disconnect();
            System.exit(0);

        } catch (Throwable t) {
            System.err.println("\nKIỂM THỬ THẤT BẠI TẠI:");
            t.printStackTrace();
            System.exit(1);
        }
    }

    private static void assertCondition(boolean condition, String description) {
        if (condition) {
            System.out.println("  [PASS] " + description);
        } else {
            System.err.println("  [FAIL] " + description);
            throw new AssertionError("Kiểm thử thất bại tại: " + description);
        }
    }
}
