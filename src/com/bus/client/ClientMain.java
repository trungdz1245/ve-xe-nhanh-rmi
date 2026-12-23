package com.bus.client;

import com.bus.client.ui.LoginFrame;
import com.bus.common.rmi.RmiClientGateway;
import com.bus.server.rmi.RmiServerManager;

import javax.swing.*;

/**
 * Điểm khởi chạy Client Desktop của Vé xe nhanh (giao tiếp qua Java RMI + hỗ trợ mở Web trực tiếp).
 */
public class ClientMain {
    public static void main(String[] args) {
        String ip = "localhost";
        try {
            String lanIp = RmiServerManager.detectLanIpAddress();
            if (lanIp != null && !lanIp.isBlank()) ip = lanIp;
        } catch (Throwable ignored) {}

        System.out.println("====================================================================");
        System.out.println(" 🖥️  [VÉ XE NHANH — CLIENT ĐÃ KHỞI ĐỘNG (JAVA RMI)]");
        System.out.println(" ⚡ RMI mặc định:              " + RmiClientGateway.getTargetUrl());
        System.out.println("--------------------------------------------------------------------");
        System.out.println(" 🔗 CLICK MỞ GIAO DIỆN WEB (TRÊN TRÌNH DUYỆT):");
        System.out.println("    • Kết nối 2 máy (IP/RMI):  http://localhost:8080/client.html");
        System.out.println("    • Trang chủ / Đăng nhập:   http://localhost:8080/index.html");
        System.out.println("    • Trang Khách hàng:        http://localhost:8080/customer.html");
        System.out.println("    • Đặt vé 3 bước (QR 30p):  http://localhost:8080/booking.html");
        System.out.println("    • Trang Tài xế:            http://localhost:8080/driver.html");
        System.out.println("    • Quản trị (Admin):        http://localhost:8080/admin.html");
        System.out.println("--------------------------------------------------------------------");
        System.out.println(" 🌐 Link LAN chia sẻ máy khác: http://" + ip + ":8080/client.html");
        System.out.println("====================================================================");

        // Set Look and Feel
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (Exception ignored) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored2) {}
        }

        SwingUtilities.invokeLater(() -> {
            LoginFrame loginFrame = new LoginFrame();
            loginFrame.setVisible(true);
        });
    }
}
