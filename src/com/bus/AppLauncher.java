package com.bus;

import com.bus.client.network.SocketClient;
import com.bus.client.session.UserSession;
import com.bus.client.ui.AdminFrame;
import com.bus.client.ui.CommonUI;
import com.bus.client.ui.CustomerFrame;
import com.bus.client.ui.DriverFrame;
import com.bus.client.ui.LoginFrame;
import com.bus.common.dto.UserDTO;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.Request;
import com.bus.common.protocol.Response;
import com.bus.server.ServerMain;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;

public class AppLauncher extends JFrame {
    private JButton btnStartServer;
    private JButton btnLaunchAdmin;
    private JButton btnLaunchDriver;
    private JButton btnLaunchCustomer;
    private JButton btnLaunchAll;
    private JButton btnOpenLogin;
    private JTextArea txtServerLogs;
    private boolean serverRunning = false;
    private final Gson gson = new Gson();

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        SwingUtilities.invokeLater(() -> {
            AppLauncher launcher = new AppLauncher();
            launcher.setVisible(true);
        });
    }

    public AppLauncher() {
        super("Vé xe nhanh | Trung Tâm Điều Khiển");
        initUI();
    }

    private void initUI() {
        setSize(860, 640);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        getContentPane().setBackground(CommonUI.BG_LIGHT);
        setLayout(new BorderLayout());

        // Header Banner
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(CommonUI.PRIMARY_DARK);
        header.setBorder(new EmptyBorder(18, 24, 18, 24));

        JLabel title = new JLabel("Vé xe nhanh");
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(Color.WHITE);

        JLabel subtitle = new JLabel("Trung tâm điều khiển: Admin · Tài xế · Khách hàng · XAMPP MySQL · TCP/UDP/RMI");
        subtitle.setFont(CommonUI.FONT_REGULAR);
        subtitle.setForeground(new Color(220, 235, 252));

        JPanel headerText = new JPanel();
        headerText.setLayout(new BoxLayout(headerText, BoxLayout.Y_AXIS));
        headerText.setOpaque(false);
        headerText.add(title);
        headerText.add(Box.createVerticalStrut(4));
        headerText.add(subtitle);

        header.add(headerText, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        // Center Panel: Controls + Server Logs
        JPanel center = new JPanel(new BorderLayout(15, 15));
        center.setOpaque(false);
        center.setBorder(new EmptyBorder(15, 18, 15, 18));

        // Control buttons bar
        JPanel controlCard = CommonUI.createCardPanel("Khởi Chạy Các Thành Phần");
        controlCard.setLayout(new GridLayout(2, 4, 10, 10));

        btnStartServer = CommonUI.createButton("▶️ Bật Server (TCP 8888 + Web 8080)", CommonUI.SUCCESS, Color.WHITE, CommonUI.FONT_BOLD);
        btnStartServer.addActionListener(e -> startServerThread());

        JButton btnOpenWeb = CommonUI.createButton("🌐 Mở Giao Diện Web (8080)", CommonUI.PRIMARY, Color.WHITE, CommonUI.FONT_BOLD);
        btnOpenWeb.addActionListener(e -> {
            if (!serverRunning) startServerThread();
            try {
                Desktop.getDesktop().browse(new java.net.URI("http://localhost:8080/booking.html"));
            } catch (Exception ex) {
                log("Không thể mở trình duyệt: " + ex.getMessage());
            }
        });

        btnLaunchAll = CommonUI.createButton("⚡ Mở 3 Giao Diện Desktop", CommonUI.WARNING, Color.WHITE, CommonUI.FONT_BOLD);
        btnLaunchAll.addActionListener(e -> launchAllThreeRoles());

        btnOpenLogin = CommonUI.createOutlineButton("🔑 Mở Đăng Nhập Desktop", CommonUI.PRIMARY);
        btnOpenLogin.addActionListener(e -> new LoginFrame().setVisible(true));

        btnLaunchAdmin = CommonUI.createOutlineButton("🛡️ Admin (Desktop)", CommonUI.DANGER);
        btnLaunchAdmin.addActionListener(e -> quickLaunchRole("admin", "admin123"));

        btnLaunchDriver = CommonUI.createOutlineButton("🚌 Tài Xế (Desktop)", CommonUI.WARNING);
        btnLaunchDriver.addActionListener(e -> quickLaunchRole("taixe1", "123456"));

        btnLaunchCustomer = CommonUI.createOutlineButton("👤 Khách (Desktop)", CommonUI.SUCCESS);
        btnLaunchCustomer.addActionListener(e -> quickLaunchRole("khachhang", "123456"));

        JButton btnTestAll = CommonUI.createOutlineButton("🧪 Chạy Test Hệ Thống", CommonUI.PRIMARY);
        btnTestAll.addActionListener(e -> {
            new Thread(() -> {
                try {
                    com.bus.test.SystemIntegrationTest.main(new String[]{});
                } catch (Exception ex) {
                    log("Lỗi test: " + ex.getMessage());
                }
            }).start();
        });

        controlCard.add(btnStartServer);
        controlCard.add(btnOpenWeb);
        controlCard.add(btnLaunchAll);
        controlCard.add(btnOpenLogin);
        controlCard.add(btnLaunchAdmin);
        controlCard.add(btnLaunchDriver);
        controlCard.add(btnLaunchCustomer);
        controlCard.add(btnTestAll);

        center.add(controlCard, BorderLayout.NORTH);

        // Server Logs view
        JPanel logCard = CommonUI.createCardPanel("Nhật Ký Hoạt Động Của Hệ Thống (Server Logs)");
        logCard.setLayout(new BorderLayout(0, 8));

        txtServerLogs = new JTextArea();
        txtServerLogs.setFont(new Font("Consolas", Font.PLAIN, 12));
        txtServerLogs.setEditable(false);
        txtServerLogs.setBackground(new Color(24, 24, 24));
        txtServerLogs.setForeground(new Color(220, 220, 220));

        JScrollPane logScroll = new JScrollPane(txtServerLogs);
        logCard.add(logScroll, BorderLayout.CENTER);

        center.add(logCard, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        log("Sẵn sàng! Bấm 'Khởi Động Server' để bắt đầu lắng nghe TCP 8888 và UDP 8889.");
    }

    private void log(String msg) {
        SwingUtilities.invokeLater(() -> {
            txtServerLogs.append("[" + java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")) + "] " + msg + "\n");
            txtServerLogs.setCaretPosition(txtServerLogs.getDocument().getLength());
        });
    }

    private void startServerThread() {
        if (serverRunning) {
            log("Server đang hoạt động.");
            return;
        }

        Thread serverThread = new Thread(() -> {
            try {
                log("Đang khởi tạo Bus Booking Server...");
                serverRunning = true;
                SwingUtilities.invokeLater(() -> {
                    btnStartServer.setEnabled(false);
                    btnStartServer.setText("✅ Server Đang Chạy (8888)");
                });
                ServerMain.main(new String[]{});
            } catch (Exception e) {
                log("Lỗi Server: " + e.getMessage());
                serverRunning = false;
                SwingUtilities.invokeLater(() -> {
                    btnStartServer.setEnabled(true);
                    btnStartServer.setText("▶️ Khởi Động Server");
                });
            }
        }, "ServerThread");
        serverThread.setDaemon(true);
        serverThread.start();
        log("Server thread đã kích hoạt.");
    }

    private void launchAllThreeRoles() {
        if (!serverRunning) {
            startServerThread();
            try { Thread.sleep(800); } catch (InterruptedException ignored) {}
        }

        // Mở lần lượt 3 vai trò với 3 vị trí cửa sổ so le nhau để quan sát cùng lúc
        quickLaunchRoleWithPosition("admin", "admin123", 40, 40);
        quickLaunchRoleWithPosition("taixe1", "123456", 240, 80);
        quickLaunchRoleWithPosition("khachhang", "123456", 440, 120);
    }

    private void quickLaunchRole(String username, String password) {
        quickLaunchRoleWithPosition(username, password, -1, -1);
    }

    private void quickLaunchRoleWithPosition(String username, String password, int posX, int posY) {
        CommonUI.runAsync(() -> {
            try {
                SocketClient client = SocketClient.getInstance("127.0.0.1", 8888);
                if (!client.isConnected()) {
                    boolean ok = client.connect();
                    if (!ok) throw new Exception("Chưa thể kết nối tới Server. Hãy bật Server trước!");
                }

                JsonObject data = new JsonObject();
                data.addProperty("username", username);
                data.addProperty("password", password);

                Request req = new Request(null, ProtocolConstants.ACTION_AUTH_LOGIN, null, data);
                Response res = client.sendRequest(req, 8000);
                if (res.isSuccess() && res.getData() != null) {
                    return gson.fromJson(res.getData(), UserDTO.class);
                } else {
                    throw new Exception(res.getMessage());
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, user -> {
            UserSession.setUser(user);
            UserSession.setToken(user.getToken());
            log("Đăng nhập thành công: " + user.getFullName() + " (" + user.getRole() + ")");

            JFrame frame;
            if (user.getRole() == com.bus.common.enums.Role.ADMIN) {
                frame = new AdminFrame();
            } else if (user.getRole() == com.bus.common.enums.Role.DRIVER) {
                frame = new DriverFrame();
            } else {
                frame = new CustomerFrame();
            }

            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            if (posX >= 0 && posY >= 0) {
                frame.setLocation(posX, posY);
            }
            frame.setVisible(true);
        }, ex -> {
            log("Lỗi đăng nhập " + username + ": " + ex.getMessage());
            CommonUI.showError(this, "Không thể đăng nhập " + username + ":\n" + ex.getMessage());
        });
    }
}
