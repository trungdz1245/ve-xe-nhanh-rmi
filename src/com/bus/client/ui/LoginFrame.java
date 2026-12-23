package com.bus.client.ui;

import com.bus.client.network.SocketClient;
import com.bus.client.session.UserSession;
import com.bus.common.dto.UserDTO;
import com.bus.common.enums.Role;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.Request;
import com.bus.common.protocol.Response;
import com.bus.common.rmi.IBusBookingRmiService;
import com.bus.server.rmi.RmiServerManager;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.prefs.Preferences;

/**
 * Giao diện Client Desktop chính của Vé xe nhanh — hỗ trợ kết nối 2 máy qua IP LAN:
 *  - Máy A: chạy cả Client & Server
 *  - Máy B: chạy Server đối ứng
 * Người dùng có thể nhập IP bất kỳ, kiểm tra đồng thời TCP (8888) + RMI (1099) + HTTP (8080),
 * rồi đăng nhập / đăng ký trực tiếp tới Server Máy A hoặc Server Máy B.
 */
public class LoginFrame extends JFrame {
    private static final String PREF_LAST_HOST = "vxn.last.server.host";
    private static final String PREF_SERVER_B = "vxn.last.serverB.ip";

    private final Preferences prefs = Preferences.userNodeForPackage(LoginFrame.class);
    private final String localLanIp = detectSafeLanIp();
    private final Gson gson = new Gson();

    private JTextField txtHost;
    private JTextField txtTcpPort;
    private JTextField txtRmiPort;
    private JTextField txtHttpPort;
    private JLabel lblTcpStatus;
    private JLabel lblRmiStatus;
    private JLabel lblHttpStatus;
    private JLabel lblActiveTarget;
    private JButton btnTestConn;

    private JTextField txtUsername;
    private JPasswordField txtPassword;
    private JButton btnLogin;
    private JButton btnRegister;
    private JLabel statusLabel;

    public LoginFrame() {
        super("Vé xe nhanh — Client Kết nối 2 Máy (IP LAN)");
        initUI();
    }

    private String detectSafeLanIp() {
        try {
            String ip = RmiServerManager.detectLanIpAddress();
            return (ip != null && !ip.isBlank()) ? ip : "127.0.0.1";
        } catch (Throwable t) {
            return "127.0.0.1";
        }
    }

    private void initUI() {
        setSize(980, 650);
        setMinimumSize(new Dimension(880, 600));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        getContentPane().setBackground(CommonUI.BG_LIGHT);
        setLayout(new GridBagLayout());

        JPanel shell = new JPanel(new GridLayout(1, 2, 0, 0));
        shell.setPreferredSize(new Dimension(920, 560));
        shell.setBorder(new LineBorder(CommonUI.BORDER_COLOR, 1));
        shell.add(buildConnectionPanel());
        shell.add(buildLoginPanel());

        add(shell);
        updateTargetLabel();
    }

    private JPanel buildConnectionPanel() {
        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                GradientPaint gp = new GradientPaint(0, 0, new Color(7, 32, 52), getWidth(), getHeight(), new Color(13, 148, 136));
                g2.setPaint(gp);
                g2.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(28, 30, 24, 30));

        // Brand
        JLabel brand = new JLabel("🚌  VÉ XE NHANH");
        brand.setFont(new Font("Segoe UI", Font.BOLD, 24));
        brand.setForeground(Color.WHITE);
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel sub = new JLabel("Client kết nối đa máy qua IP LAN (Máy A ↔ Máy B)");
        sub.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        sub.setForeground(new Color(204, 251, 241));
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel myIpBadge = new JLabel("  IP LAN máy này (Máy A): " + localLanIp + "  ");
        myIpBadge.setFont(new Font("Segoe UI", Font.BOLD, 12));
        myIpBadge.setForeground(new Color(255, 237, 213));
        myIpBadge.setBackground(new Color(255, 255, 255, 34));
        myIpBadge.setOpaque(true);
        myIpBadge.setBorder(new CompoundBorder(
                new LineBorder(new Color(255, 255, 255, 70), 1, true),
                new EmptyBorder(6, 8, 6, 8)));
        myIpBadge.setAlignmentX(Component.LEFT_ALIGNMENT);

        panel.add(brand);
        panel.add(Box.createVerticalStrut(4));
        panel.add(sub);
        panel.add(Box.createVerticalStrut(14));
        panel.add(myIpBadge);
        panel.add(Box.createVerticalStrut(18));

        // Quick switch buttons: Máy A / Máy B
        JLabel quickLbl = new JLabel("CHỌN NHANH SERVER ĐÍCH:");
        quickLbl.setFont(new Font("Segoe UI", Font.BOLD, 11));
        quickLbl.setForeground(new Color(153, 246, 228));
        quickLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(quickLbl);
        panel.add(Box.createVerticalStrut(6));

        JPanel switchRow = new JPanel(new GridLayout(1, 2, 8, 0));
        switchRow.setOpaque(false);
        switchRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        switchRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        JButton btnMayA = CommonUI.createButton("🖥 Máy A (IP này)", new Color(255, 255, 255), CommonUI.PRIMARY_DARK, CommonUI.FONT_SMALL_BOLD);
        btnMayA.addActionListener(e -> {
            txtHost.setText(localLanIp);
            testAllProtocols();
        });

        JButton btnMayB = CommonUI.createButton("🖧 Máy B (IP nhập)", CommonUI.ACCENT, Color.WHITE, CommonUI.FONT_SMALL_BOLD);
        btnMayB.addActionListener(e -> {
            String savedB = prefs.get(PREF_SERVER_B, "");
            if (savedB.isBlank() || savedB.equals(localLanIp)) {
                String input = JOptionPane.showInputDialog(this,
                        "Nhập địa chỉ IP LAN của Server Máy B (xem bằng lệnh ipconfig trên Máy B):",
                        savedB.isBlank() ? "192.168.1." : savedB);
                if (input != null && !input.isBlank()) {
                    savedB = input.trim();
                    prefs.put(PREF_SERVER_B, savedB);
                } else {
                    return;
                }
            }
            txtHost.setText(savedB);
            testAllProtocols();
        });

        switchRow.add(btnMayA);
        switchRow.add(btnMayB);
        panel.add(switchRow);
        panel.add(Box.createVerticalStrut(14));

        // Server IP input
        panel.add(makeDarkLabel("Địa chỉ IP Server (Máy A hoặc Máy B):"));
        panel.add(Box.createVerticalStrut(4));
        String defaultHost = prefs.get(PREF_LAST_HOST, localLanIp);
        txtHost = makeStyledInput(defaultHost);
        txtHost.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        txtHost.setAlignmentX(Component.LEFT_ALIGNMENT);
        txtHost.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { updateTargetLabel(); }
            public void removeUpdate(DocumentEvent e) { updateTargetLabel(); }
            public void changedUpdate(DocumentEvent e) { updateTargetLabel(); }
        });
        panel.add(txtHost);
        panel.add(Box.createVerticalStrut(10));

        // Ports row
        JPanel portsRow = new JPanel(new GridLayout(1, 3, 8, 0));
        portsRow.setOpaque(false);
        portsRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
        portsRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        txtTcpPort = makeStyledInput(String.valueOf(ProtocolConstants.DEFAULT_PORT));
        txtRmiPort = makeStyledInput(String.valueOf(ProtocolConstants.RMI_REGISTRY_PORT));
        txtHttpPort = makeStyledInput("8080");
        portsRow.add(wrapPortField("Cổng TCP:", txtTcpPort));
        portsRow.add(wrapPortField("Cổng RMI:", txtRmiPort));
        portsRow.add(wrapPortField("Cổng HTTP:", txtHttpPort));
        panel.add(portsRow);
        panel.add(Box.createVerticalStrut(14));

        // Probe Button
        btnTestConn = CommonUI.createButton("⚡ Kiểm tra kết nối (TCP + RMI + HTTP)", new Color(15, 118, 110), Color.WHITE, CommonUI.FONT_BOLD);
        btnTestConn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        btnTestConn.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnTestConn.addActionListener(e -> testAllProtocols());
        panel.add(btnTestConn);
        panel.add(Box.createVerticalStrut(12));

        // Status diagnostic box
        JPanel diagBox = new JPanel(new GridLayout(3, 1, 0, 5));
        diagBox.setBackground(new Color(0, 0, 0, 65));
        diagBox.setBorder(new CompoundBorder(
                new LineBorder(new Color(255, 255, 255, 55), 1, true),
                new EmptyBorder(10, 12, 10, 12)));
        diagBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 96));
        diagBox.setAlignmentX(Component.LEFT_ALIGNMENT);

        lblTcpStatus = makeDiagLabel("TCP Socket (8888): Chưa kiểm tra");
        lblRmiStatus = makeDiagLabel("Java RMI (1099): Chưa kiểm tra");
        lblHttpStatus = makeDiagLabel("Web HTTP (8080): Chưa kiểm tra");
        diagBox.add(lblTcpStatus);
        diagBox.add(lblRmiStatus);
        diagBox.add(lblHttpStatus);
        panel.add(diagBox);

        panel.add(Box.createVerticalGlue());

        // Open Web Client Hub button
        JButton btnWeb = CommonUI.createButton("🌐 Mở Giao diện Web Client (2 máy)", new Color(255, 255, 255, 36), Color.WHITE, CommonUI.FONT_SMALL_BOLD);
        btnWeb.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        btnWeb.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnWeb.addActionListener(e -> openWebClient());
        panel.add(btnWeb);

        return panel;
    }

    private JPanel buildLoginPanel() {
        JPanel panel = new JPanel();
        panel.setBackground(Color.WHITE);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(34, 38, 28, 38));

        JLabel title = new JLabel("Đăng nhập Client");
        title.setFont(new Font("Segoe UI", Font.BOLD, 24));
        title.setForeground(CommonUI.PRIMARY_DARK);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel desc = new JLabel("Chọn IP Server bên trái rồi đăng nhập để sử dụng.");
        desc.setFont(CommonUI.FONT_REGULAR);
        desc.setForeground(CommonUI.TEXT_MUTED);
        desc.setAlignmentX(Component.LEFT_ALIGNMENT);

        lblActiveTarget = new JLabel("● Đang trỏ tới: " + localLanIp + ":8888");
        lblActiveTarget.setFont(CommonUI.FONT_SMALL_BOLD);
        lblActiveTarget.setForeground(CommonUI.PRIMARY);
        lblActiveTarget.setBackground(CommonUI.PRIMARY_LIGHT);
        lblActiveTarget.setOpaque(true);
        lblActiveTarget.setBorder(new CompoundBorder(
                new LineBorder(new Color(153, 246, 228), 1, true),
                new EmptyBorder(6, 10, 6, 10)));
        lblActiveTarget.setAlignmentX(Component.LEFT_ALIGNMENT);

        panel.add(title);
        panel.add(Box.createVerticalStrut(4));
        panel.add(desc);
        panel.add(Box.createVerticalStrut(12));
        panel.add(lblActiveTarget);
        panel.add(Box.createVerticalStrut(22));

        // Username
        JLabel uLbl = new JLabel("Tên đăng nhập:");
        uLbl.setFont(CommonUI.FONT_BOLD);
        uLbl.setForeground(CommonUI.TEXT_PRIMARY);
        uLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        txtUsername = makeStyledInput("khachhang");
        txtUsername.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        txtUsername.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(uLbl);
        panel.add(Box.createVerticalStrut(6));
        panel.add(txtUsername);
        panel.add(Box.createVerticalStrut(14));

        // Password
        JLabel pLbl = new JLabel("Mật khẩu:");
        pLbl.setFont(CommonUI.FONT_BOLD);
        pLbl.setForeground(CommonUI.TEXT_PRIMARY);
        pLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        txtPassword = new JPasswordField("123456");
        txtPassword.setFont(CommonUI.FONT_REGULAR);
        txtPassword.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        txtPassword.setBorder(new CompoundBorder(new LineBorder(CommonUI.BORDER_COLOR, 1), new EmptyBorder(6, 12, 6, 12)));
        txtPassword.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(pLbl);
        panel.add(Box.createVerticalStrut(6));
        panel.add(txtPassword);
        panel.add(Box.createVerticalStrut(20));

        KeyAdapter enterKey = new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) doLogin();
            }
        };
        txtUsername.addKeyListener(enterKey);
        txtPassword.addKeyListener(enterKey);

        btnLogin = CommonUI.createButton("  ĐĂNG NHẬP QUA JAVA RMI →  ", CommonUI.ACCENT, Color.WHITE, new Font("Segoe UI", Font.BOLD, 14));
        btnLogin.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        btnLogin.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnLogin.addActionListener(e -> doLogin());
        panel.add(btnLogin);
        panel.add(Box.createVerticalStrut(10));

        JPanel subActions = new JPanel(new GridLayout(1, 2, 8, 0));
        subActions.setOpaque(false);
        subActions.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        subActions.setAlignmentX(Component.LEFT_ALIGNMENT);

        btnRegister = CommonUI.createOutlineButton("Tạo tài khoản mới (RMI)", CommonUI.PRIMARY);
        btnRegister.addActionListener(e -> new RegisterFrame(txtHost.getText().trim(), parsePort(txtRmiPort, 1099)).setVisible(true));

        JButton btnRmiLog = CommonUI.createOutlineButton("📋 Nhật ký RMI", new Color(13, 148, 136));
        btnRmiLog.addActionListener(e -> {
            String h = txtHost.getText().trim();
            int rp = parsePort(txtRmiPort, 1099);
            if (!h.isEmpty()) com.bus.common.rmi.RmiClientGateway.setTarget(h, rp);
            new RmiLogDialog(this).setVisible(true);
        });

        subActions.add(btnRegister);
        subActions.add(btnRmiLog);
        panel.add(subActions);
        panel.add(Box.createVerticalStrut(22));

        // Demo quick logins
        JLabel demoLbl = new JLabel("TRUY CẬP NHANH TÀI KHOẢN DEMO:");
        demoLbl.setFont(new Font("Segoe UI", Font.BOLD, 11));
        demoLbl.setForeground(CommonUI.TEXT_MUTED);
        demoLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(demoLbl);
        panel.add(Box.createVerticalStrut(8));

        JPanel demoBtns = new JPanel(new GridLayout(1, 3, 8, 0));
        demoBtns.setOpaque(false);
        demoBtns.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        demoBtns.setAlignmentX(Component.LEFT_ALIGNMENT);

        JButton btnCust = CommonUI.createOutlineButton("Khách hàng", CommonUI.PRIMARY);
        JButton btnDrv = CommonUI.createOutlineButton("Tài xế", CommonUI.WARNING);
        JButton btnAdm = CommonUI.createOutlineButton("Quản trị", CommonUI.DANGER);

        btnCust.addActionListener(e -> { txtUsername.setText("khachhang"); txtPassword.setText("123456"); doLogin(); });
        btnDrv.addActionListener(e -> { txtUsername.setText("taixe1"); txtPassword.setText("123456"); doLogin(); });
        btnAdm.addActionListener(e -> { txtUsername.setText("admin"); txtPassword.setText("admin123"); doLogin(); });

        demoBtns.add(btnCust);
        demoBtns.add(btnDrv);
        demoBtns.add(btnAdm);
        panel.add(demoBtns);

        panel.add(Box.createVerticalGlue());

        statusLabel = new JLabel("Sẵn sàng kết nối Server qua IP LAN", SwingConstants.LEFT);
        statusLabel.setFont(CommonUI.FONT_SMALL);
        statusLabel.setForeground(CommonUI.TEXT_MUTED);
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(statusLabel);

        return panel;
    }

    private JLabel makeDarkLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("Segoe UI", Font.BOLD, 12));
        l.setForeground(new Color(226, 232, 240));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private JLabel makeDiagLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("Segoe UI", Font.BOLD, 12));
        l.setForeground(new Color(226, 232, 240));
        return l;
    }

    private JTextField makeStyledInput(String value) {
        JTextField tf = new JTextField(value);
        tf.setFont(CommonUI.FONT_REGULAR);
        tf.setBorder(new CompoundBorder(new LineBorder(CommonUI.BORDER_COLOR, 1), new EmptyBorder(6, 10, 6, 10)));
        return tf;
    }

    private JPanel wrapPortField(String label, JTextField field) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        p.add(makeDarkLabel(label), BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }

    private int parsePort(JTextField field, int fallback) {
        try {
            int p = Integer.parseInt(field.getText().trim());
            return (p > 0 && p <= 65535) ? p : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    private void updateTargetLabel() {
        if (lblActiveTarget == null || txtHost == null) return;
        String h = txtHost.getText().trim();
        if (h.isEmpty()) h = "—";
        lblActiveTarget.setText("● Đang trỏ tới: " + h + ":" + (txtTcpPort != null ? txtTcpPort.getText().trim() : "8888"));
    }

    private void testAllProtocols() {
        String host = txtHost.getText().trim();
        int tcpPort = parsePort(txtTcpPort, 8888);
        int rmiPort = parsePort(txtRmiPort, 1099);
        int httpPort = parsePort(txtHttpPort, 8080);
        if (host.isEmpty()) {
            CommonUI.showError(this, "Vui lòng nhập địa chỉ IP Server!");
            return;
        }
        prefs.put(PREF_LAST_HOST, host);
        if (!host.equals(localLanIp) && !host.equals("127.0.0.1")) {
            prefs.put(PREF_SERVER_B, host);
        }

        btnTestConn.setEnabled(false);
        lblTcpStatus.setText("TCP Socket (" + tcpPort + "): Đang kiểm tra...");
        lblRmiStatus.setText("Java RMI (" + rmiPort + "): Đang kiểm tra...");
        lblHttpStatus.setText("Web HTTP (" + httpPort + "): Đang kiểm tra...");

        CommonUI.runAsync(() -> {
            // 1. TCP PING
            long tcpMs = SocketClient.pingServerMs(host, tcpPort, 2500);

            // 2. RMI PING (pre-check TCP port để không treo 21s khi IP Máy B offline)
            String rmiMsg;
            boolean rmiOk = false;
            long r0 = System.currentTimeMillis();
            try (java.net.Socket chk = new java.net.Socket()) {
                chk.connect(new java.net.InetSocketAddress(host, rmiPort), 1800);
                Registry reg = LocateRegistry.getRegistry(host, rmiPort);
                IBusBookingRmiService svc = (IBusBookingRmiService) reg.lookup(ProtocolConstants.RMI_SERVICE_NAME);
                svc.ping();
                int trips = svc.getAllTrips() != null ? svc.getAllTrips().size() : 0;
                rmiOk = true;
                rmiMsg = "ONLINE · " + Math.max(1, System.currentTimeMillis() - r0) + " ms (" + trips + " chuyến)";
            } catch (Exception ex) {
                rmiMsg = "OFFLINE (chưa bật / Firewall)";
            }

            // 3. HTTP CHECK
            String httpMsg;
            boolean httpOk = false;
            long h0 = System.currentTimeMillis();
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL("http://" + host + ":" + httpPort + "/api/trips/search").openConnection();
                conn.setConnectTimeout(2500);
                conn.setReadTimeout(2500);
                int code = conn.getResponseCode();
                conn.disconnect();
                httpOk = code >= 200 && code < 400;
                httpMsg = (httpOk ? "ONLINE · " : "HTTP " + code + " · ") + Math.max(1, System.currentTimeMillis() - h0) + " ms";
            } catch (Exception ex) {
                httpMsg = "OFFLINE (chưa mở cổng/firewall)";
            }

            return new Object[]{tcpMs, rmiOk, rmiMsg, httpOk, httpMsg};
        }, res -> {
            btnTestConn.setEnabled(true);
            long tcpMs = (Long) res[0];
            boolean rmiOk = (Boolean) res[1];
            String rmiMsg = (String) res[2];
            boolean httpOk = (Boolean) res[3];
            String httpMsg = (String) res[4];

            if (tcpMs >= 0) {
                lblTcpStatus.setText("TCP Socket (" + tcpPort + "): ONLINE · " + tcpMs + " ms");
                lblTcpStatus.setForeground(new Color(110, 231, 183));
            } else {
                lblTcpStatus.setText("TCP Socket (" + tcpPort + "): OFFLINE — kiểm tra IP/Firewall");
                lblTcpStatus.setForeground(new Color(253, 164, 175));
            }
            lblRmiStatus.setText("Java RMI (" + rmiPort + "): " + rmiMsg);
            lblRmiStatus.setForeground(rmiOk ? new Color(110, 231, 183) : new Color(253, 164, 175));

            lblHttpStatus.setText("Web HTTP (" + httpPort + "): " + httpMsg);
            lblHttpStatus.setForeground(httpOk ? new Color(110, 231, 183) : new Color(253, 164, 175));
        }, ex -> btnTestConn.setEnabled(true));
    }

    private void openWebClient() {
        String host = txtHost.getText().trim();
        int httpPort = parsePort(txtHttpPort, 8080);
        if (host.isEmpty()) host = localLanIp;
        try {
            Desktop.getDesktop().browse(new URI("http://" + host + ":" + httpPort + "/client.html"));
        } catch (Exception ex) {
            CommonUI.showInfo(this, "Mở trình duyệt tại:\nhttp://" + host + ":" + httpPort + "/client.html");
        }
    }

    private void doLogin() {
        String host = txtHost.getText().trim();
        int tcpPort = parsePort(txtTcpPort, 8888);
        int rmiPort;
        try {
            rmiPort = Integer.parseInt(txtRmiPort.getText().trim());
        } catch (NumberFormatException e) {
            CommonUI.showError(this, "Cổng Java RMI không hợp lệ!");
            return;
        }
        String username = txtUsername.getText().trim();
        String password = new String(txtPassword.getPassword()).trim();
        if (host.isEmpty() || username.isEmpty() || password.isEmpty()) {
            CommonUI.showError(this, "Vui lòng nhập IP Server, tên đăng nhập và mật khẩu!");
            return;
        }

        prefs.put(PREF_LAST_HOST, host);
        if (!host.equals(localLanIp) && !host.equals("127.0.0.1")) {
            prefs.put(PREF_SERVER_B, host);
        }

        btnLogin.setEnabled(false);
        statusLabel.setText("Đang đăng nhập qua Java RMI tới " + host + ":" + rmiPort + "...");

        CommonUI.runAsync(() -> {
            // 1. Xác thực chính qua Java RMI (IBusBookingRmiService)
            com.bus.common.rmi.RmiClientGateway.setTarget(host, rmiPort);
            UserDTO rmiUser;
            try {
                rmiUser = com.bus.common.rmi.RmiClientGateway.invoke(rmi -> rmi.login(username, password));
            } catch (Exception ex) {
                Throwable cause = com.bus.common.rmi.RmiClientGateway.unwrap(ex);
                throw new RuntimeException("Không thể đăng nhập qua Java RMI (" + host + ":" + rmiPort + "): "
                        + cause.getMessage()
                        + "\nHãy kiểm tra ServerMain đã bật chưa và cổng RMI " + rmiPort + " đã mở Firewall chưa.");
            }
            if (rmiUser == null) {
                throw new RuntimeException("Sai tên đăng nhập hoặc mật khẩu!");
            }

            // 2. Kết nối thêm kênh TCP Socket (nếu sẵn sàng) để hỗ trợ Chat/Call/Thông báo realtime
            try {
                SocketClient client = SocketClient.getInstance(host, tcpPort);
                if (!client.isConnected()) {
                    client.connect(2000);
                }
                if (client.isConnected()) {
                    JsonObject data = new JsonObject();
                    data.addProperty("username", username);
                    data.addProperty("password", password);
                    Request req = new Request(null, ProtocolConstants.ACTION_AUTH_LOGIN, null, data);
                    Response res = client.sendRequest(req, 4000);
                    if (res.isSuccess() && res.getData() != null) {
                        UserDTO tcpUser = gson.fromJson(res.getData(), UserDTO.class);
                        if (tcpUser != null && tcpUser.getToken() != null) {
                            rmiUser.setToken(tcpUser.getToken());
                        }
                    }
                }
            } catch (Exception ignored) {
                // Không chặn đăng nhập RMI nếu kênh phụ TCP chưa sẵn sàng
            }
            return rmiUser;
        }, user -> {
            btnLogin.setEnabled(true);
            UserSession.setUser(user);
            UserSession.setToken(user.getToken());
            statusLabel.setText("Đăng nhập thành công qua Java RMI (" + host + ":" + rmiPort + ")");
            openRoleFrame(user);
            dispose();
        }, ex -> {
            btnLogin.setEnabled(true);
            statusLabel.setText("Đăng nhập thất bại");
            String msg = ex.getMessage();
            if (ex.getCause() != null && ex.getCause().getMessage() != null) {
                msg = ex.getCause().getMessage();
            }
            CommonUI.showError(this, msg != null ? msg : "Sai tên đăng nhập hoặc mật khẩu!");
        });
    }

    private void openRoleFrame(UserDTO user) {
        Role role = user.getRole();
        if (role == Role.ADMIN) {
            new AdminFrame().setVisible(true);
        } else if (role == Role.DRIVER) {
            new DriverFrame().setVisible(true);
        } else {
            new CustomerFrame().setVisible(true);
        }
    }
}
