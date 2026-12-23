package com.bus;

import com.bus.server.ServerMain;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@SpringBootApplication
@EnableAsync
@EnableScheduling
public class BusApplication {

    public static void main(String[] args) {
        loadDotEnv();
        SpringApplication.run(BusApplication.class, args);
    }

    /**
     * Nạp file .env vào System Properties trước khi Spring Boot khởi động
     * (không ghi đè biến môi trường hoặc tham số -D đã truyền sẵn).
     */
    private static void loadDotEnv() {
        Path envPath = Path.of(".env").toAbsolutePath().normalize();
        if (!Files.isRegularFile(envPath)) {
            Path sub = Path.of("DA", ".env").toAbsolutePath().normalize();
            if (Files.isRegularFile(sub)) {
                envPath = sub;
            } else {
                try {
                    java.io.File cs = new java.io.File(BusApplication.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                    java.io.File dir = cs.isDirectory() ? cs : cs.getParentFile();
                    for (int i = 0; i < 4 && dir != null; i++) {
                        java.io.File candidate = new java.io.File(dir, ".env");
                        if (candidate.isFile()) {
                            envPath = candidate.toPath().toAbsolutePath().normalize();
                            break;
                        }
                        dir = dir.getParentFile();
                    }
                } catch (Exception ignored) {}
            }
        }
        if (!Files.isRegularFile(envPath)) {
            System.err.println("[Config] Không tìm thấy file .env tại: " + envPath);
            return;
        }
        try {
            List<String> lines = Files.readAllLines(envPath, StandardCharsets.UTF_8);
            int loaded = 0;
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String key = line.substring(0, eq).trim();
                String val = line.substring(eq + 1).trim();
                if ((val.startsWith("\"") && val.endsWith("\"")) || (val.startsWith("'") && val.endsWith("'"))) {
                    val = val.substring(1, val.length() - 1).trim();
                }
                if ("MAIL_PASSWORD".equals(key)) {
                    val = val.replaceAll("\\s+", "");
                }
                if (!val.isEmpty() && System.getProperty(key) == null) {
                    String existingEnv = System.getenv(key);
                    if (existingEnv == null || existingEnv.isBlank()) {
                        System.setProperty(key, val);
                        loaded++;
                    }
                }
            }
            // Nếu chưa cấu hình MAIL_FROM thì dùng chính MAIL_USERNAME (chuẩn Gmail SMTP)
            String mailUser = System.getProperty("MAIL_USERNAME", System.getenv("MAIL_USERNAME"));
            if (mailUser != null && !mailUser.isBlank()
                    && (System.getProperty("MAIL_FROM") == null || System.getProperty("MAIL_FROM").isBlank())
                    && (System.getenv("MAIL_FROM") == null || System.getenv("MAIL_FROM").isBlank())) {
                System.setProperty("MAIL_FROM", mailUser);
            }
            System.out.println("[Config] Đã nạp " + loaded + " biến cấu hình từ " + envPath
                    + " (MAIL_USERNAME=" + (mailUser != null && !mailUser.isBlank() ? mailUser : "TRỐNG") + ")");
        } catch (Exception e) {
            System.err.println("[Config] Không thể đọc file .env: " + e.getMessage());
        }
    }

    @Bean
    public CommandLineRunner initBackgroundSocketServer() {
        return args -> {
            // Khởi động đồng thời TCP Socket Server (Port 8888) & UDP Audio Server (Port 8889)
            new Thread(() -> {
                try {
                    ServerMain.startSocketAndAudioOnly();
                } catch (Exception e) {
                    System.err.println("[SocketEngine] Lỗi khởi động TCP Socket: " + e.getMessage());
                }
            }, "Socket-Server-Thread").start();

            // Khởi động Java RMI Server (mặc định 1099, có thể đổi qua biến môi trường RMI_PORT)
            new Thread(() -> {
                try {
                    int rmiPort = 1099;
                    String propRmiPort = System.getProperty("rmi.port");
                    String envRmiPort = (propRmiPort != null && !propRmiPort.isBlank()) ? propRmiPort : System.getenv("RMI_PORT");
                    if (envRmiPort != null && !envRmiPort.isBlank()) {
                        try {
                            rmiPort = Integer.parseInt(envRmiPort.trim());
                        } catch (NumberFormatException ignored) {}
                    }
                    com.bus.server.rmi.RmiServerManager.startServer(rmiPort);
                } catch (Exception e) {
                    System.err.println("[RMI] Bỏ qua khởi động RMI Server (Web vẫn hoạt động bình thường): " + e.getMessage());
                    System.err.println("[RMI] Thường do cổng 1099 bị tiến trình server RMI độc lập đang chiếm — hãy tắt tiến trình đó hoặc chỉ chạy một trong hai chế độ.");
                }
            }, "RMI-Server-Thread").start();

            try {
                Thread.sleep(900);
                String ip = com.bus.server.rmi.RmiServerManager.detectLanIpAddress();
                if (ip == null || ip.isBlank()) ip = InetAddress.getLocalHost().getHostAddress();
                int rmiPort = 1099;
                String envRmiPort = System.getProperty("rmi.port", System.getenv("RMI_PORT"));
                if (envRmiPort != null && !envRmiPort.isBlank()) {
                    try { rmiPort = Integer.parseInt(envRmiPort.trim()); } catch (NumberFormatException ignored) {}
                }
                System.out.println();
                System.out.println("====================================================================");
                System.out.println(" 🚀 [VÉ XE NHANH — SERVER ĐÃ SẴN SÀNG QUA JAVA RMI]");
                System.out.println(" ⚡ Java RMI Server:        rmi://" + ip + ":" + rmiPort + "/BusBookingRmiService");
                System.out.println(" 📡 TCP Socket Server:      " + ip + ":8888   |   UDP Audio: " + ip + ":8889");
                System.out.println("--------------------------------------------------------------------");
                System.out.println(" 🔗 CLICK MỞ NGAY TRÊN MÁY NÀY:");
                System.out.println("    • Trang chủ / Đăng nhập:   http://localhost:8080/index.html");
                System.out.println("    • Kết nối 2 máy (IP/RMI):  http://localhost:8080/client.html");
                System.out.println("    • Trang Khách hàng:        http://localhost:8080/customer.html");
                System.out.println("    • Đặt vé 3 bước (QR 30p):  http://localhost:8080/booking.html");
                System.out.println("    • Trang Tài xế:            http://localhost:8080/driver.html");
                System.out.println("    • Quản trị (Admin):        http://localhost:8080/admin.html");
                System.out.println("--------------------------------------------------------------------");
                System.out.println(" 🌐 TRUY CẬP TỪ MÁY KHÁC TRONG MẠNG LAN:");
                System.out.println("    • http://" + ip + ":8080/client.html");
                System.out.println("    • http://" + ip + ":8080/index.html");
                System.out.println("====================================================================");
                System.out.println();
            } catch (Exception ignored) {}
        };
    }
}
