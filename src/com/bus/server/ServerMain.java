package com.bus.server;

import com.bus.BusApplication;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.server.network.AudioRelayServer;
import com.bus.server.network.ClientHandler;
import com.bus.server.scheduler.SeatExpirationScheduler;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Điểm khởi chạy Server chính của Vé xe nhanh:
 *  - Mặc định khi bấm Run ServerMain (IntelliJ): khởi chạy đầy đủ
 *    Java RMI (1099) + Web Gateway gọi qua RMI (8080) + TCP Socket (8888) + UDP Audio (8889)
 *    và in sẵn các đường dẫn Web click được ngay trên Console.
 *  - Truyền tham số "--tcp-only" nếu chỉ muốn chạy riêng TCP Socket / UDP Audio.
 */
public class ServerMain {
    private final int port;
    private ServerSocket serverSocket;
    private final ExecutorService clientThreadPool = Executors.newCachedThreadPool();
    private AudioRelayServer audioRelayServer;
    private SeatExpirationScheduler seatScheduler;
    private volatile boolean running = true;

    public ServerMain(int port) {
        this.port = port;
    }

    public void start() {
        try {
            System.out.println("==========================================================");
            System.out.println("   VÉ XE NHANH — TCP SOCKET (8888) & UDP AUDIO (8889)     ");
            System.out.println("==========================================================");

            // 1. Khởi động Audio Relay UDP
            audioRelayServer = new AudioRelayServer(ProtocolConstants.AUDIO_PORT);
            audioRelayServer.start();

            // 2. Khởi động Scheduler giải phóng ghế giữ chỗ
            seatScheduler = new SeatExpirationScheduler();
            seatScheduler.start();

            // 3. Khởi động TCP ServerSocket
            serverSocket = new ServerSocket(port);
            System.out.println("[ServerMain] TCP Server Socket đang lắng nghe tại cổng " + port + "...");

            // Đăng ký hook dọn dẹp tài nguyên
            Runtime.getRuntime().addShutdownHook(new Thread(this::stop));

            while (running) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    System.out.println("[ServerMain] Kết nối Client mới: " + clientSocket.getRemoteSocketAddress());
                    ClientHandler handler = new ClientHandler(clientSocket);
                    clientThreadPool.execute(handler);
                } catch (IOException e) {
                    if (!running) break;
                }
            }

        } catch (IOException e) {
            System.err.println("[ServerMain] Lỗi khởi động Server: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public static void startSocketAndAudioOnly() {
        new ServerMain(ProtocolConstants.DEFAULT_PORT).start();
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) serverSocket.close();
            if (audioRelayServer != null) audioRelayServer.shutdown();
            if (seatScheduler != null) seatScheduler.shutdown();
            clientThreadPool.shutdownNow();
            System.out.println("[ServerMain] Server Socket đã dừng an toàn.");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        boolean tcpOnly = false;
        int port = ProtocolConstants.DEFAULT_PORT;
        for (String arg : args) {
            if ("--tcp-only".equalsIgnoreCase(arg)) {
                tcpOnly = true;
            } else {
                try { port = Integer.parseInt(arg); } catch (NumberFormatException ignored) {}
            }
        }
        if (tcpOnly) {
            new ServerMain(port).start();
            return;
        }
        if (isPortInUse(8080)) {
            String ip = "127.0.0.1";
            try {
                String lanIp = com.bus.server.rmi.RmiServerManager.detectLanIpAddress();
                if (lanIp != null && !lanIp.isBlank()) ip = lanIp;
            } catch (Throwable ignored) {}
            System.out.println("====================================================================");
            System.out.println(" ✅ [VÉ XE NHANH] SERVER ĐÃ ĐANG CHẠY SẴN TRÊN CỔNG 8080 / 1099 / 8888!");
            System.out.println("    (Không cần khởi động thêm — nếu muốn chạy lại từ đầu, hãy tắt tiến trình cũ trước)");
            System.out.println("--------------------------------------------------------------------");
            System.out.println(" 🔗 CLICK MỞ NGAY TRÊN TRÌNH DUYỆT:");
            System.out.println("    • Trang chủ / Đăng nhập:   http://localhost:8080/index.html");
            System.out.println("    • Kết nối 2 máy (IP/RMI):  http://localhost:8080/client.html");
            System.out.println("    • Trang Khách hàng:        http://localhost:8080/customer.html");
            System.out.println("    • Đặt vé 3 bước (QR 30p):  http://localhost:8080/booking.html");
            System.out.println("    • Trang Tài xế:            http://localhost:8080/driver.html");
            System.out.println("    • Quản trị (Admin):        http://localhost:8080/admin.html");
            System.out.println("--------------------------------------------------------------------");
            System.out.println(" 🌐 Link LAN máy khác:         http://" + ip + ":8080/client.html");
            System.out.println(" ⚡ Java RMI Registry:         rmi://" + ip + ":1099/BusBookingRmiService");
            System.out.println("====================================================================");
            return;
        }
        System.out.println("[ServerMain] Đang khởi động FULL STACK: Java RMI (1099) + Web RMI Gateway (8080) + TCP (8888) + UDP (8889)...");
        BusApplication.main(args);
    }

    private static boolean isPortInUse(int port) {
        try (Socket s = new Socket()) {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", port), 400);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
