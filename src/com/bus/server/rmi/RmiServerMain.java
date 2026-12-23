package com.bus.server.rmi;

import com.bus.common.protocol.ProtocolConstants;
import com.bus.server.config.DatabaseConfig;

/**
 * Điểm khởi chạy (Main Class) cho RMI Server độc lập.
 * Cho phép chạy RMI Server riêng biệt mà không phụ thuộc vào Spring Boot.
 */
public class RmiServerMain {
    public static void main(String[] args) {
        int port = ProtocolConstants.RMI_REGISTRY_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.println("Cổng không hợp lệ, sử dụng cổng mặc định: " + port);
            }
        }
        if (args.length > 1 && !args[1].isBlank()) {
            DatabaseConfig.setDbName(args[1]);
        } else if (port == 1100 && System.getenv("DB_NAME") == null) {
            DatabaseConfig.setDbName("bus_booking_1100");
        }

        boolean ok = RmiServerManager.startServer(port);
        if (ok) {
            System.out.println("[RmiServerMain] Máy chủ RMI đã sẵn sàng nhận kết nối từ các máy trong mạng LAN!");
            System.out.println("[RmiServerMain] Nhấn Ctrl + C để dừng máy chủ.");

            // Giữ cho tiến trình không thoát
            try {
                Thread.currentThread().join();
            } catch (InterruptedException ignored) {}
        } else {
            System.err.println("[RmiServerMain] Khởi động RMI Server thất bại.");
            System.exit(1);
        }
    }
}
