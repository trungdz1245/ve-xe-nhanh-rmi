package com.bus.client.rmi;

import com.bus.common.dto.*;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.rmi.IBusBookingRmiService;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * Ứng dụng RMI Client chạy trên máy trạm (cùng máy hoặc máy khác cùng mạng LAN).
 * Kết nối tới RMI Registry của máy chủ và gọi hàm từ xa thông qua giao diện IBusBookingRmiService.
 */
public class RmiClientMain {
    private static IBusBookingRmiService rmiService;
    private static UserDTO currentUser = null;
    private static final Scanner scanner = new Scanner(System.in);

    public static void main(String[] args) {
        System.out.println("==========================================================");
        System.out.println("   HỆ THỐNG ĐẶT VÉ XE KHÁCH - JAVA RMI CLIENT (LAN APP)   ");
        System.out.println("==========================================================");

        String serverHost = "127.0.0.1";
        int serverPort = ProtocolConstants.RMI_REGISTRY_PORT;

        // Nếu người dùng truyền IP qua tham số dòng lệnh: java ... RmiClientMain 192.168.1.50
        if (args.length > 0 && !args[0].trim().isEmpty()) {
            serverHost = args[0].trim();
        } else {
            System.out.print("Nhập địa chỉ IP của Máy chủ RMI (Nhấn Enter để dùng mặc định " + serverHost + "): ");
            String input = scanner.nextLine().trim();
            if (!input.isEmpty()) {
                serverHost = input;
            }
        }

        if (args.length > 1) {
            try {
                serverPort = Integer.parseInt(args[1].trim());
            } catch (NumberFormatException ignored) {}
        }

        // Kết nối tới RMI Server
        boolean connected = connectToServer(serverHost, serverPort);
        if (!connected) {
            System.err.println("\n[!] Không thể kết nối tới RMI Server tại " + serverHost + ":" + serverPort);
            System.err.println("[!] Hãy đảm bảo:");
            System.err.println("    1. Máy chủ đã khởi động RMI Server.");
            System.err.println("    2. Hai máy cùng kết nối chung một mạng Wi-Fi/LAN.");
            System.err.println("    3. Tường lửa (Firewall) trên máy chủ đã mở cổng " + serverPort + ".");
            System.err.println("    4. Máy chủ đã đặt -Djava.rmi.server.hostname=" + serverHost + "\n");
            return;
        }

        // Vòng lặp menu nghiệp vụ
        runInteractiveMenu();
    }

    private static boolean connectToServer(String host, int port) {
        try {
            System.out.println("\n[*] Đang tìm kiếm RMI Registry tại " + host + ":" + port + "...");
            Registry registry = LocateRegistry.getRegistry(host, port);

            System.out.println("[*] Đang tra cứu dịch vụ '" + ProtocolConstants.RMI_SERVICE_NAME + "'...");
            rmiService = (IBusBookingRmiService) registry.lookup(ProtocolConstants.RMI_SERVICE_NAME);

            // Kiểm tra ping kết nối
            String pingResult = rmiService.ping();
            String serverInfo = rmiService.getServerInfo();

            System.out.println("[+] Kết nối RMI thành công!");
            System.out.println("    => " + pingResult);
            System.out.println("    => " + serverInfo);
            return true;
        } catch (Exception e) {
            System.err.println("[X] Lỗi kết nối RMI: " + e.getMessage());
            return false;
        }
    }

    private static void runInteractiveMenu() {
        while (true) {
            System.out.println("\n----------------------------------------------------------");
            if (currentUser != null) {
                System.out.println("👤 Đăng nhập: " + currentUser.getFullName() +
                        " | Vai trò: " + currentUser.getRole() +
                        " | SĐT: " + currentUser.getPhone());
            } else {
                System.out.println("👤 Trạng thái: Chưa đăng nhập (Khách vãng lai)");
            }
            System.out.println("----------------------------------------------------------");
            System.out.println("1. Đăng nhập hệ thống");
            System.out.println("2. Đăng ký tài khoản mới");
            System.out.println("3. Tra cứu chuyến xe liên tỉnh");
            System.out.println("4. Xem chi tiết chuyến xe & Sơ đồ ghế");
            System.out.println("5. Giữ chỗ ghế (Hold Seats - 5 phút)");
            System.out.println("6. Đặt vé & Thanh toán (Book Tickets)");
            System.out.println("7. Lịch sử đặt vé của tôi");
            System.out.println("8. Hủy đơn đặt vé");
            System.out.println("9. Thống kê Dashboard (Dành cho Quản trị viên)");
            System.out.println("10. Kiểm tra kết nối Ping tới Máy chủ");
            System.out.println("11. Đăng xuất");
            System.out.println("0. Thoát chương trình");
            System.out.print("Chọn chức năng [0-11]: ");

            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "1": handleLogin(); break;
                case "2": handleRegister(); break;
                case "3": handleSearchTrips(); break;
                case "4": handleViewTripDetail(); break;
                case "5": handleHoldSeats(); break;
                case "6": handleBookTickets(); break;
                case "7": handleViewMyBookings(); break;
                case "8": handleCancelBooking(); break;
                case "9": handleAdminDashboard(); break;
                case "10": handlePingServer(); break;
                case "11":
                    currentUser = null;
                    System.out.println("[+] Đã đăng xuất thành công.");
                    break;
                case "0":
                    System.out.println("Tạm biệt! Cảm ơn bạn đã sử dụng dịch vụ RMI.");
                    return;
                default:
                    System.out.println("[!] Lựa chọn không hợp lệ, vui lòng chọn lại!");
            }
        }
    }

    private static void handleLogin() {
        System.out.println("\n--- ĐĂNG NHẬP HỆ THỐNG QUA RMI ---");
        System.out.print("Tên đăng nhập: ");
        String username = scanner.nextLine().trim();
        System.out.print("Mật khẩu: ");
        String password = scanner.nextLine().trim();

        try {
            UserDTO user = rmiService.login(username, password);
            if (user != null) {
                currentUser = user;
                System.out.println("[+] Đăng nhập thành công! Xin chào " + user.getFullName() + " (" + user.getRole() + ")");
            } else {
                System.out.println("[-] Sai tên đăng nhập hoặc mật khẩu.");
            }
        } catch (Exception e) {
            System.err.println("[X] Lỗi RMI khi đăng nhập: " + e.getMessage());
        }
    }

    private static void handleRegister() {
        System.out.println("\n--- ĐĂNG KÝ TÀI KHOẢN MỚI QUA RMI ---");
        System.out.print("Tên đăng nhập: ");
        String username = scanner.nextLine().trim();
        System.out.print("Mật khẩu: ");
        String password = scanner.nextLine().trim();
        System.out.print("Họ và tên: ");
        String fullName = scanner.nextLine().trim();
        System.out.print("Email: ");
        String email = scanner.nextLine().trim();
        System.out.print("Số điện thoại: ");
        String phone = scanner.nextLine().trim();

        try {
            UserDTO user = rmiService.register(username, password, email, phone, fullName);
            if (user != null) {
                System.out.println("[+] Đăng ký tài khoản thành công! Bạn có thể dùng tài khoản này để đăng nhập.");
            } else {
                System.out.println("[-] Đăng ký thất bại. Tên đăng nhập có thể đã tồn tại.");
            }
        } catch (Exception e) {
            System.err.println("[X] Lỗi RMI khi đăng ký: " + e.getMessage());
        }
    }

    private static void handleSearchTrips() {
        System.out.println("\n--- TRA CỨU CHUYẾN XE LIÊN TỈNH ---");
        System.out.print("Điểm đi (Bỏ trống để tìm tất cả): ");
        String dep = scanner.nextLine().trim();
        System.out.print("Điểm đến (Bỏ trống để tìm tất cả): ");
        String des = scanner.nextLine().trim();
        System.out.print("Ngày đi (yyyy-MM-dd, bỏ trống để bỏ qua): ");
        String date = scanner.nextLine().trim();

        try {
            List<TripDTO> trips = rmiService.searchTrips(dep.isEmpty() ? null : dep,
                    des.isEmpty() ? null : des,
                    date.isEmpty() ? null : date);

            if (trips == null || trips.isEmpty()) {
                System.out.println("[-] Không tìm thấy chuyến xe nào phù hợp.");
                return;
            }

            System.out.printf("\n%-6s %-18s %-18s %-16s %-16s %-12s %-12s\n",
                    "Mã", "Điểm đi", "Điểm đến", "Khởi hành", "Đến nơi", "Giá vé", "Trạng thái");
            System.out.println("--------------------------------------------------------------------------------------------------");
            for (TripDTO t : trips) {
                System.out.printf("%-6d %-18s %-18s %-16s %-16s %,10.0f đ %-12s\n",
                        t.getTripId(),
                        t.getDeparture(),
                        t.getDestination(),
                        t.getDepartureTime(),
                        t.getArrivalTime(),
                        t.getTicketPrice() != null ? t.getTicketPrice().doubleValue() : 0,
                        t.getStatus());
            }
        } catch (Exception e) {
            System.err.println("[X] Lỗi RMI khi tra cứu chuyến: " + e.getMessage());
        }
    }

    private static void handleViewTripDetail() {
        System.out.print("\nNhập Mã chuyến xe (Trip ID) cần xem: ");
        String input = scanner.nextLine().trim();
        try {
            long tripId = Long.parseLong(input);
            TripDTO trip = rmiService.getTripDetail(tripId);
            if (trip == null) {
                System.out.println("[-] Không tìm thấy chuyến xe có mã: " + tripId);
                return;
            }

            System.out.println("\n=== THÔNG TIN CHI TIẾT CHUYẾN XE ===");
            System.out.println("Mã chuyến:    " + trip.getTripId());
            System.out.println("Tuyến đường:  " + trip.getDeparture() + " ➔ " + trip.getDestination());
            System.out.println("Khởi hành:    " + trip.getDepartureTime());
            System.out.println("Đến nơi:      " + trip.getArrivalTime());
            System.out.println("Biển số xe:   " + trip.getPlateNumber() + " (" + trip.getBusType() + ")");
            System.out.println("Giá vé chuẩn: " + String.format("%,.0f VNĐ", trip.getTicketPrice()));
            System.out.println("Trạng thái:   " + trip.getStatus());

            // Tải sơ đồ ghế
            List<SeatDTO> seats = rmiService.getSeatMap(tripId);
            System.out.println("\n--- SƠ ĐỒ VÀ TRẠNG THÁI GHẾ (" + seats.size() + " ghế) ---");
            int count = 0;
            for (SeatDTO s : seats) {
                String colorTag = "[" + s.getSeatNumber() + ":" + s.getStatus() + "]";
                System.out.printf("%-18s", colorTag);
                count++;
                if (count % 4 == 0) System.out.println();
            }
            if (count % 4 != 0) System.out.println();

        } catch (NumberFormatException e) {
            System.out.println("[!] Mã chuyến phải là số nguyên!");
        } catch (Exception e) {
            System.err.println("[X] Lỗi RMI: " + e.getMessage());
        }
    }

    private static void handleHoldSeats() {
        if (currentUser == null) {
            System.out.println("[!] Vui lòng đăng nhập trước khi giữ chỗ ghế!");
            return;
        }

        System.out.print("\nNhập Mã chuyến xe: ");
        try {
            long tripId = Long.parseLong(scanner.nextLine().trim());
            System.out.print("Nhập danh sách Mã ghế (Seat ID) cần giữ (cách nhau bởi dấu phẩy, vd: 1,2): ");
            String seatStr = scanner.nextLine().trim();
            List<Long> seatIds = new ArrayList<>();
            for (String s : seatStr.split(",")) {
                if (!s.trim().isEmpty()) {
                    seatIds.add(Long.parseLong(s.trim()));
                }
            }

            if (seatIds.isEmpty()) {
                System.out.println("[!] Danh sách ghế trống!");
                return;
            }

            boolean ok = rmiService.holdSeats(tripId, seatIds, currentUser.getUserId());
            if (ok) {
                System.out.println("[+] GIỮ CHỖ THÀNH CÔNG! Ghế của bạn sẽ được giữ trong vòng 5 phút (300 giây).");
                System.out.println("[+] Vui lòng chọn chức năng 6 để Đặt vé & Thanh toán trước khi hết hạn.");
            } else {
                System.out.println("[-] Giữ chỗ thất bại! Ghế có thể đã có người khác chọn hoặc đã được mua.");
            }
        } catch (Exception e) {
            System.err.println("[X] Lỗi RMI khi giữ ghế: " + e.getMessage());
        }
    }

    private static void handleBookTickets() {
        if (currentUser == null) {
            System.out.println("[!] Vui lòng đăng nhập trước khi đặt vé!");
            return;
        }

        System.out.print("\nNhập Mã chuyến xe: ");
        try {
            long tripId = Long.parseLong(scanner.nextLine().trim());
            System.out.print("Nhập danh sách Mã ghế cần đặt (vd: 1,2): ");
            String seatStr = scanner.nextLine().trim();
            List<Long> seatIds = new ArrayList<>();
            for (String s : seatStr.split(",")) {
                if (!s.trim().isEmpty()) {
                    seatIds.add(Long.parseLong(s.trim()));
                }
            }

            // 1. Tạo đơn đặt vé
            BookingDTO booking = rmiService.createBooking(currentUser.getUserId(), tripId, seatIds);
            System.out.println("[+] Tạo đơn đặt vé thành công!");
            System.out.println("    Mã đơn:       " + booking.getBookingId());
            System.out.println("    Mã code:      " + booking.getBookingCode());
            System.out.println("    Tổng số tiền: " + String.format("%,.0f VNĐ", booking.getTotalAmount()));

            // 2. Tạo thanh toán
            PaymentDTO payment = rmiService.createPayment(booking.getBookingId(), currentUser.getUserId());
            System.out.println("    Mã giao dịch: " + payment.getTransactionCode());
            System.out.println("    Cổng TT:      " + payment.getProvider());

            System.out.print("Bạn có muốn xác nhận thanh toán ngay bằng VNPay Sandbox mô phỏng? (Y/N): ");
            String confirm = scanner.nextLine().trim();
            if ("Y".equalsIgnoreCase(confirm)) {
                boolean payOk = rmiService.confirmPayment(booking.getBookingId(), "VNPAY-RMI-" + System.currentTimeMillis());
                if (payOk) {
                    System.out.println("\n🎉 THANH TOÁN THÀNH CÔNG! Vé của bạn đã được xuất chính thức.");
                    System.out.println("   Mã vé xe: " + booking.getBookingCode());
                } else {
                    System.out.println("[-] Xác nhận thanh toán thất bại.");
                }
            } else {
                System.out.println("[i] Đơn vé đã lưu ở trạng thái chờ thanh toán.");
            }

        } catch (Exception e) {
            System.err.println("[X] Lỗi RMI khi đặt vé: " + e.getMessage());
        }
    }

    private static void handleViewMyBookings() {
        if (currentUser == null) {
            System.out.println("[!] Vui lòng đăng nhập để xem lịch sử vé!");
            return;
        }

        try {
            List<BookingDTO> list = rmiService.getBookingHistory(currentUser.getUserId());
            if (list == null || list.isEmpty()) {
                System.out.println("[i] Bạn chưa có đơn đặt vé nào.");
                return;
            }

            System.out.println("\n=== LỊCH SỬ ĐẶT VÉ CỦA BẠN ===");
            for (BookingDTO b : list) {
                System.out.println("----------------------------------------------------------");
                System.out.println("Mã đơn:       " + b.getBookingId() + " | Code: " + b.getBookingCode());
                System.out.println("Tuyến:        " + b.getDeparture() + " ➔ " + b.getDestination());
                System.out.println("Khởi hành:    " + b.getDepartureTime());
                System.out.println("Ghế đã chọn:  " + b.getSeats());
                System.out.println("Tổng tiền:    " + String.format("%,.0f VNĐ", b.getTotalAmount()));
                System.out.println("Trạng thái:   " + b.getStatus());
            }
        } catch (Exception e) {
            System.err.println("[X] Lỗi RMI khi xem lịch sử: " + e.getMessage());
        }
    }

    private static void handleCancelBooking() {
        if (currentUser == null) {
            System.out.println("[!] Vui lòng đăng nhập trước khi hủy vé!");
            return;
        }

        System.out.print("\nNhập Mã đơn đặt vé (Booking ID) cần hủy: ");
        try {
            long bookingId = Long.parseLong(scanner.nextLine().trim());
            boolean ok = rmiService.cancelBooking(bookingId, currentUser.getUserId());
            if (ok) {
                System.out.println("[+] Đã hủy đơn vé thành công! Các vị trí ghế đã được giải phóng.");
            } else {
                System.out.println("[-] Hủy vé thất bại. Đơn vé có thể không tồn tại hoặc đã qua thời gian khởi hành.");
            }
        } catch (Exception e) {
            System.err.println("[X] Lỗi RMI khi hủy vé: " + e.getMessage());
        }
    }

    private static void handleAdminDashboard() {
        if (currentUser == null || currentUser.getRole() != com.bus.common.enums.Role.ADMIN) {
            System.out.println("[!] Chức năng này chỉ dành cho tài khoản Quản trị viên (ADMIN)!");
            return;
        }

        try {
            Map<String, Object> stats = rmiService.getDashboardStats();
            System.out.println("\n=== BÁO CÁO THỐNG KÊ DOANH THU & HOẠT ĐỘNG (ADMIN) ===");
            for (Map.Entry<String, Object> entry : stats.entrySet()) {
                System.out.printf("%-25s : %s\n", entry.getKey(), entry.getValue());
            }

            List<RouteDTO> routes = rmiService.getAllRoutes();
            List<BusDTO> buses = rmiService.getAllBuses();
            List<TripDTO> trips = rmiService.getAllTrips();

            System.out.println("\nSố tuyến đường: " + (routes != null ? routes.size() : 0));
            System.out.println("Số lượng xe:    " + (buses != null ? buses.size() : 0));
            System.out.println("Số chuyến xe:   " + (trips != null ? trips.size() : 0));
        } catch (Exception e) {
            System.err.println("[X] Lỗi RMI khi lấy dữ liệu Admin: " + e.getMessage());
        }
    }

    private static void handlePingServer() {
        try {
            long t1 = System.currentTimeMillis();
            String ping = rmiService.ping();
            long latency = System.currentTimeMillis() - t1;
            System.out.println("\n[+] Phản hồi từ Server: " + ping);
            System.out.println("[+] Thời gian khứ hồi (RTT Latency): " + latency + " ms");
        } catch (Exception e) {
            System.err.println("[X] Không thể kết nối tới Server: " + e.getMessage());
        }
    }
}
