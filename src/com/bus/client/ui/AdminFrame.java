package com.bus.client.ui;

import com.bus.client.network.CallManager;
import com.bus.client.network.SocketClient;
import com.bus.client.session.UserSession;
import com.bus.common.dto.*;
import com.bus.common.enums.Role;
import com.bus.common.enums.TripStatus;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.Request;
import com.bus.common.protocol.Response;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class AdminFrame extends JFrame {
    private final SocketClient client;
    private final Gson gson = new Gson();

    private JTabbedPane tabbedPane;

    // Dashboard labels
    private JLabel lblTotalTrips;
    private JLabel lblTotalBookings;
    private JLabel lblTotalRevenue;
    private JLabel lblTotalUsers;

    // Tables
    private DefaultTableModel tripsTableModel;
    private JTable tripsTable;
    private List<TripDTO> currentTrips = new ArrayList<>();

    private DefaultTableModel bookingsTableModel;
    private JTable bookingsTable;

    private DefaultTableModel usersTableModel;
    private JTable usersTable;
    private List<UserDTO> currentUsers = new ArrayList<>();

    private DefaultTableModel routesTableModel;
    private JTable routesTable;

    private DefaultTableModel busesTableModel;
    private JTable busesTable;

    // Chat
    private ChatPanel chatPanel;
    private JList<UserDTO> chatUserList;
    private DefaultListModel<UserDTO> chatUserListModel;

    public AdminFrame() {
        super("Vé xe nhanh — Quản trị (Server: " + SocketClient.getCurrentServerLabel() + ")");
        this.client = SocketClient.getInstance();
        initUI();
        registerGlobalCallListener();
        refreshAllData();
    }

    private void initUI() {
        setSize(1200, 780);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        getContentPane().setBackground(CommonUI.BG_LIGHT);
        setLayout(new BorderLayout());

        // Header
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setBackground(Color.WHITE);
        headerPanel.setBorder(new CompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, CommonUI.BORDER_COLOR),
                new EmptyBorder(12, 20, 12, 20)
        ));

        JPanel brandPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        brandPanel.setOpaque(false);
        JLabel logo = new JLabel("🛡️");
        logo.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 28));
        JLabel title = new JLabel("TRUNG TÂM ĐIỀU HÀNH XE KHÁCH");
        title.setFont(CommonUI.FONT_HEADER);
        title.setForeground(CommonUI.PRIMARY_DARK);
        brandPanel.add(logo);
        brandPanel.add(title);

        JPanel userPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        userPanel.setOpaque(false);
        UserDTO user = UserSession.getUser();
        JLabel nameLbl = new JLabel(user != null ? user.getFullName() : "Quản trị viên");
        nameLbl.setFont(CommonUI.FONT_BOLD);
        JLabel badge = CommonUI.createBadge("ADMIN", CommonUI.DANGER_BG, CommonUI.DANGER);

        JButton btnRmiLog = CommonUI.createOutlineButton("📋 Nhật ký RMI", new Color(13, 148, 136));
        btnRmiLog.addActionListener(e -> new RmiLogDialog(this).setVisible(true));

        JButton btnLogout = CommonUI.createOutlineButton("Đăng xuất", CommonUI.DANGER);
        btnLogout.addActionListener(e -> logout());

        userPanel.add(nameLbl);
        userPanel.add(badge);
        userPanel.add(btnRmiLog);
        userPanel.add(btnLogout);

        headerPanel.add(brandPanel, BorderLayout.WEST);
        headerPanel.add(userPanel, BorderLayout.EAST);
        add(headerPanel, BorderLayout.NORTH);

        // Tabs
        tabbedPane = new JTabbedPane();
        tabbedPane.setFont(CommonUI.FONT_BOLD);
        tabbedPane.setBackground(Color.WHITE);

        tabbedPane.addTab("📊 Tổng Quan", createDashboardTab());
        tabbedPane.addTab("🚌 Quản Lý Chuyến Xe", createTripsTab());
        tabbedPane.addTab("🎫 Quản Lý Đặt Vé", createBookingsTab());
        tabbedPane.addTab("🛣️ Tuyến & Phương Tiện", createRoutesAndBusesTab());
        tabbedPane.addTab("👥 Quản Lý Người Dùng", createUsersTab());
        tabbedPane.addTab("📢 Thông Báo Toàn Hệ Thống", createBroadcastTab());
        tabbedPane.addTab("💬 Chat & Đàm Thoại", createChatTab());

        add(tabbedPane, BorderLayout.CENTER);
    }

    private void registerGlobalCallListener() {
        CallManager.getInstance().setStateChangeListener(state -> {
            if (state == CallManager.CallState.INCOMING_RINGING) {
                SwingUtilities.invokeLater(() -> {
                    CallDialog dialog = new CallDialog(this);
                    dialog.setVisible(true);
                });
            }
        });
    }

    private JPanel createDashboardTab() {
        JPanel panel = new JPanel(new BorderLayout(15, 15));
        panel.setBackground(CommonUI.BG_LIGHT);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        // KPI Row
        JPanel kpiRow = new JPanel(new GridLayout(1, 4, 15, 0));
        kpiRow.setOpaque(false);

        lblTotalTrips = new JLabel("0", SwingConstants.CENTER);
        lblTotalBookings = new JLabel("0", SwingConstants.CENTER);
        lblTotalRevenue = new JLabel("0 ₫", SwingConstants.CENTER);
        lblTotalUsers = new JLabel("0", SwingConstants.CENTER);

        kpiRow.add(createKpiCard("Tổng Chuyến Xe", lblTotalTrips, "🚌", CommonUI.PRIMARY));
        kpiRow.add(createKpiCard("Tổng Vé Đã Đặt", lblTotalBookings, "🎫", CommonUI.ACCENT));
        kpiRow.add(createKpiCard("Tổng Doanh Thu", lblTotalRevenue, "💰", CommonUI.SUCCESS));
        kpiRow.add(createKpiCard("Tổng Người Dùng", lblTotalUsers, "👥", CommonUI.WARNING));

        panel.add(kpiRow, BorderLayout.NORTH);

        // Center Quick Actions & Status
        JPanel centerCard = CommonUI.createCardPanel("Trạng Thái Hệ Thống & Tác Vụ Nhanh");
        centerCard.setLayout(new BorderLayout());

        JPanel quickActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 10));
        quickActions.setOpaque(false);

        JButton btnAddTripQuick = CommonUI.createPrimaryButton("+ Thêm Chuyến Xe Mới");
        btnAddTripQuick.addActionListener(e -> showAddTripDialog());

        JButton btnBroadcastQuick = CommonUI.createButton("📢 Gửi Thông Báo Hệ Thống", CommonUI.WARNING, Color.WHITE, CommonUI.FONT_BOLD);
        btnBroadcastQuick.addActionListener(e -> tabbedPane.setSelectedIndex(5));

        JButton btnRefreshStats = CommonUI.createOutlineButton("🔄 Làm mới Thống kê", CommonUI.PRIMARY);
        btnRefreshStats.addActionListener(e -> loadDashboardStats());

        quickActions.add(btnAddTripQuick);
        quickActions.add(btnBroadcastQuick);
        quickActions.add(btnRefreshStats);
        centerCard.add(quickActions, BorderLayout.NORTH);

        JLabel infoLbl = new JLabel("<html><div style='padding: 20px; line-height: 1.6; font-size: 13px; color: #555;'>" +
                "<b>Hệ thống Quản trị Nhà xe:</b><br/>" +
                "• Giám sát doanh thu và đơn vé trực tiếp qua TCP Socket và MySQL Transaction.<br/>" +
                "• Quản lý lịch khởi hành, phân công tài xế và điều hướng xe theo tuyến.<br/>" +
                "• Hỗ trợ Đàm thoại giọng nói (UDP Audio Relay) và Tin nhắn trực tuyến với Tài xế & Khách hàng.<br/>" +
                "• Cơ chế khóa ghế 5 phút chống Double-booking và hoàn hủy vé linh hoạt." +
                "</div></html>");
        centerCard.add(infoLbl, BorderLayout.CENTER);

        panel.add(centerCard, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createKpiCard(String title, JLabel valueLabel, String icon, Color color) {
        JPanel card = CommonUI.createCardPanel();
        card.setLayout(new BorderLayout());

        JLabel iconLbl = new JLabel(icon);
        iconLbl.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 32));
        iconLbl.setBorder(new EmptyBorder(0, 0, 0, 10));

        JPanel textPanel = new JPanel();
        textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
        textPanel.setOpaque(false);

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(CommonUI.FONT_SMALL_BOLD);
        titleLbl.setForeground(CommonUI.TEXT_MUTED);

        valueLabel.setFont(new Font("Segoe UI", Font.BOLD, 22));
        valueLabel.setForeground(color);

        textPanel.add(titleLbl);
        textPanel.add(Box.createVerticalStrut(4));
        textPanel.add(valueLabel);

        card.add(iconLbl, BorderLayout.WEST);
        card.add(textPanel, BorderLayout.CENTER);
        return card;
    }

    private JPanel createTripsTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(CommonUI.BG_LIGHT);
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));

        // Tool bar
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        bar.setOpaque(false);

        JButton btnAddTrip = CommonUI.createPrimaryButton("+ Thêm Chuyến Xe");
        btnAddTrip.addActionListener(e -> showAddTripDialog());

        JButton btnCancelTrip = CommonUI.createDangerButton("Hủy Chuyến Đã Chọn");
        btnCancelTrip.addActionListener(e -> cancelSelectedTrip());

        JButton btnRefreshTrips = CommonUI.createOutlineButton("Làm mới", CommonUI.PRIMARY);
        btnRefreshTrips.addActionListener(e -> loadTrips());

        bar.add(btnAddTrip);
        bar.add(btnCancelTrip);
        bar.add(btnRefreshTrips);
        panel.add(bar, BorderLayout.NORTH);

        // Trips Table
        String[] cols = {"ID", "Tuyến đường", "Biển số xe", "Loại xe", "Tài xế", "SĐT", "Khởi hành", "Đến nơi", "Giá vé", "Ghế trống", "Trạng thái"};
        tripsTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        tripsTable = new JTable(tripsTableModel);
        CommonUI.styleTable(tripsTable);

        panel.add(new JScrollPane(tripsTable), BorderLayout.CENTER);
        return panel;
    }

    private JPanel createBookingsTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(CommonUI.BG_LIGHT);
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        bar.setOpaque(false);
        JButton btnRefresh = CommonUI.createOutlineButton("Làm mới danh sách vé", CommonUI.PRIMARY);
        btnRefresh.addActionListener(e -> loadBookings());
        bar.add(btnRefresh);
        panel.add(bar, BorderLayout.NORTH);

        String[] cols = {"Mã vé", "Khách hàng", "Số điện thoại", "Tuyến đường", "Khởi hành", "Vị trí ghế", "Tổng tiền", "Trạng thái vé", "Thanh toán", "Thời gian đặt"};
        bookingsTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        bookingsTable = new JTable(bookingsTableModel);
        CommonUI.styleTable(bookingsTable);

        panel.add(new JScrollPane(bookingsTable), BorderLayout.CENTER);
        return panel;
    }

    private JPanel createRoutesAndBusesTab() {
        JPanel panel = new JPanel(new GridLayout(1, 2, 15, 0));
        panel.setBackground(CommonUI.BG_LIGHT);
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));

        // Routes
        JPanel routesPanel = CommonUI.createCardPanel("Quản Lý Tuyến Đường");
        routesPanel.setLayout(new BorderLayout(0, 10));
        JPanel rBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        rBar.setOpaque(false);
        JButton btnAddRoute = CommonUI.createPrimaryButton("+ Thêm Tuyến");
        btnAddRoute.addActionListener(e -> showAddRouteDialog());
        JButton btnRefRoute = CommonUI.createOutlineButton("Làm mới", CommonUI.PRIMARY);
        btnRefRoute.addActionListener(e -> loadRoutes());
        rBar.add(btnAddRoute);
        rBar.add(btnRefRoute);
        routesPanel.add(rBar, BorderLayout.NORTH);

        routesTableModel = new DefaultTableModel(new String[]{"ID", "Điểm đi", "Điểm đến", "Khoảng cách (km)", "Thời gian (phút)"}, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        routesTable = new JTable(routesTableModel);
        CommonUI.styleTable(routesTable);
        routesPanel.add(new JScrollPane(routesTable), BorderLayout.CENTER);

        // Buses
        JPanel busesPanel = CommonUI.createCardPanel("Quản Lý Đội Xe");
        busesPanel.setLayout(new BorderLayout(0, 10));
        JPanel bBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        bBar.setOpaque(false);
        JButton btnAddBus = CommonUI.createPrimaryButton("+ Thêm Xe Mới");
        btnAddBus.addActionListener(e -> showAddBusDialog());
        JButton btnRefBus = CommonUI.createOutlineButton("Làm mới", CommonUI.PRIMARY);
        btnRefBus.addActionListener(e -> loadBuses());
        bBar.add(btnAddBus);
        bBar.add(btnRefBus);
        busesPanel.add(bBar, BorderLayout.NORTH);

        busesTableModel = new DefaultTableModel(new String[]{"ID", "Biển số xe", "Loại xe", "Số chỗ ngồi", "Trạng thái"}, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        busesTable = new JTable(busesTableModel);
        CommonUI.styleTable(busesTable);
        busesPanel.add(new JScrollPane(busesTable), BorderLayout.CENTER);

        panel.add(routesPanel);
        panel.add(busesPanel);
        return panel;
    }

    private JPanel createUsersTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(CommonUI.BG_LIGHT);
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        bar.setOpaque(false);

        JButton btnLock = CommonUI.createDangerButton("Khóa / Mở khóa tài khoản");
        btnLock.addActionListener(e -> toggleLockUser());

        JButton btnRefreshUsers = CommonUI.createOutlineButton("Làm mới", CommonUI.PRIMARY);
        btnRefreshUsers.addActionListener(e -> loadUsers());

        bar.add(btnLock);
        bar.add(btnRefreshUsers);
        panel.add(bar, BorderLayout.NORTH);

        String[] cols = {"User ID", "Tên đăng nhập", "Họ và tên", "Email", "Số điện thoại", "Vai trò", "Trạng thái"};
        usersTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        usersTable = new JTable(usersTableModel);
        CommonUI.styleTable(usersTable);

        panel.add(new JScrollPane(usersTable), BorderLayout.CENTER);
        return panel;
    }

    private JPanel createBroadcastTab() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(CommonUI.BG_LIGHT);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        JPanel card = CommonUI.createCardPanel("Phát Thông Báo Toàn Hệ Thống (Broadcast Notification)");
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JLabel titleLbl = new JLabel("Tiêu đề thông báo:");
        titleLbl.setFont(CommonUI.FONT_BOLD);
        JTextField txtTitle = new JTextField();
        txtTitle.setFont(CommonUI.FONT_REGULAR);
        txtTitle.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        JLabel contentLbl = new JLabel("Nội dung thông báo:");
        contentLbl.setFont(CommonUI.FONT_BOLD);
        JTextArea txtContent = new JTextArea(6, 40);
        txtContent.setFont(CommonUI.FONT_REGULAR);
        txtContent.setLineWrap(true);
        txtContent.setWrapStyleWord(true);
        JScrollPane contentScroll = new JScrollPane(txtContent);
        contentScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 140));

        JButton btnSendBroadcast = CommonUI.createButton("📢 Gửi Thông Báo Cho Tất Cả Người Dùng", CommonUI.WARNING, Color.WHITE, CommonUI.FONT_BOLD);
        btnSendBroadcast.addActionListener(e -> {
            String t = txtTitle.getText().trim();
            String c = txtContent.getText().trim();
            if (t.isEmpty() || c.isEmpty()) {
                CommonUI.showError(this, "Vui lòng nhập đầy đủ tiêu đề và nội dung!");
                return;
            }

            CommonUI.runAsync(() -> {
                try {
                    JsonObject d = new JsonObject();
                    d.addProperty("title", t);
                    d.addProperty("content", c);
                    Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_NOTIFICATION_SEND, UserSession.getToken(), d);
                    return client.sendRequest(req);
                } catch (Exception ex) {
                    return Response.error(null, 500, ex.getMessage());
                }
            }, res -> {
                if (res.isSuccess()) {
                    CommonUI.showSuccess(this, "Đã gửi thông báo thành công!");
                    txtTitle.setText("");
                    txtContent.setText("");
                } else {
                    CommonUI.showError(this, "Lỗi: " + res.getMessage());
                }
            }, ex -> CommonUI.showError(this, "Lỗi kết nối: " + ex.getMessage()));
        });

        card.add(titleLbl);
        card.add(Box.createVerticalStrut(6));
        card.add(txtTitle);
        card.add(Box.createVerticalStrut(14));
        card.add(contentLbl);
        card.add(Box.createVerticalStrut(6));
        card.add(contentScroll);
        card.add(Box.createVerticalStrut(20));
        card.add(btnSendBroadcast);

        panel.add(card, BorderLayout.NORTH);
        return panel;
    }

    private JPanel createChatTab() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(CommonUI.BG_LIGHT);

        // Sidebar user list
        JPanel sidePanel = new JPanel(new BorderLayout(0, 10));
        sidePanel.setPreferredSize(new Dimension(280, 0));
        sidePanel.setBackground(Color.WHITE);
        sidePanel.setBorder(new CompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, CommonUI.BORDER_COLOR),
                new EmptyBorder(12, 12, 12, 12)
        ));

        JLabel sideTitle = new JLabel("Danh bạ Người Dùng");
        sideTitle.setFont(CommonUI.FONT_SUBTITLE);
        sidePanel.add(sideTitle, BorderLayout.NORTH);

        chatUserListModel = new DefaultListModel<>();
        chatUserList = new JList<>(chatUserListModel);
        chatUserList.setFont(CommonUI.FONT_REGULAR);
        chatUserList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        chatUserList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof UserDTO) {
                    UserDTO u = (UserDTO) value;
                    l.setText("<html><b>" + (u.getFullName() != null ? u.getFullName() : u.getUsername()) + "</b><br/><span style='color: gray; font-size: 10px;'>" + u.getRole() + "</span></html>");
                    l.setBorder(new EmptyBorder(6, 8, 6, 8));
                }
                return l;
            }
        });

        chatUserList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                UserDTO selected = chatUserList.getSelectedValue();
                if (selected != null) {
                    chatPanel.setConversation(selected.getUserId(), selected.getUsername(), selected.getFullName(), selected.getRole().name(), 0);
                }
            }
        });

        sidePanel.add(new JScrollPane(chatUserList), BorderLayout.CENTER);

        JButton btnRefChatUsers = CommonUI.createOutlineButton("Làm mới danh bạ", CommonUI.PRIMARY);
        btnRefChatUsers.addActionListener(e -> loadUsersForChat());
        sidePanel.add(btnRefChatUsers, BorderLayout.SOUTH);

        chatPanel = new ChatPanel();

        panel.add(sidePanel, BorderLayout.WEST);
        panel.add(chatPanel, BorderLayout.CENTER);
        return panel;
    }

    private void refreshAllData() {
        loadDashboardStats();
        loadTrips();
        loadBookings();
        loadRoutes();
        loadBuses();
        loadUsers();
        loadUsersForChat();
    }

    private void loadDashboardStats() {
        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_DASHBOARD, UserSession.getToken(), null);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                JsonObject data = res.getData().getAsJsonObject();
                if (data.has("totalTrips")) lblTotalTrips.setText(data.get("totalTrips").getAsString());
                if (data.has("totalBookings")) lblTotalBookings.setText(data.get("totalBookings").getAsString());
                if (data.has("totalRevenue")) {
                    BigDecimal rev = data.get("totalRevenue").getAsBigDecimal();
                    lblTotalRevenue.setText(CommonUI.formatVND(rev));
                }
                if (data.has("totalUsers")) lblTotalUsers.setText(data.get("totalUsers").getAsString());
            }
        }, null);
    }

    private void loadTrips() {
        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_TRIP_LIST, UserSession.getToken(), null);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<TripDTO>>(){}.getType();
                List<TripDTO> trips = gson.fromJson(res.getData(), listType);
                currentTrips = trips != null ? trips : new ArrayList<>();

                tripsTableModel.setRowCount(0);
                for (TripDTO t : currentTrips) {
                    tripsTableModel.addRow(new Object[]{
                            t.getTripId(),
                            t.getDeparture() + " ➔ " + t.getDestination(),
                            t.getPlateNumber(),
                            t.getBusType(),
                            t.getDriverName() != null ? t.getDriverName() : "Chưa phân công",
                            t.getDriverPhone() != null ? t.getDriverPhone() : "",
                            t.getDepartureTime(),
                            t.getArrivalTime(),
                            CommonUI.formatVND(t.getTicketPrice()),
                            t.getAvailableSeats() + " / " + t.getTotalSeats(),
                            t.getStatus()
                    });
                }
            }
        }, null);
    }

    private void loadBookings() {
        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_BOOKING_LIST, UserSession.getToken(), null);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<BookingDTO>>(){}.getType();
                List<BookingDTO> bookings = gson.fromJson(res.getData(), listType);
                bookingsTableModel.setRowCount(0);
                if (bookings != null) {
                    for (BookingDTO b : bookings) {
                        bookingsTableModel.addRow(new Object[]{
                                b.getBookingCode(),
                                b.getCustomerName(),
                                b.getCustomerPhone(),
                                b.getDeparture() + " ➔ " + b.getDestination(),
                                b.getDepartureTime(),
                                b.getSeats(),
                                CommonUI.formatVND(b.getTotalAmount()),
                                b.getStatus(),
                                b.getPaymentStatus() != null ? b.getPaymentStatus() : "UNPAID",
                                b.getBookedAt()
                        });
                    }
                }
            }
        }, null);
    }

    private void loadRoutes() {
        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_ROUTE_LIST, UserSession.getToken(), null);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<RouteDTO>>(){}.getType();
                List<RouteDTO> routes = gson.fromJson(res.getData(), listType);
                routesTableModel.setRowCount(0);
                if (routes != null) {
                    for (RouteDTO r : routes) {
                        routesTableModel.addRow(new Object[]{
                                r.getRouteId(),
                                r.getDeparture(),
                                r.getDestination(),
                                r.getDistanceKm(),
                                r.getEstimatedDuration()
                        });
                    }
                }
            }
        }, null);
    }

    private void loadBuses() {
        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_BUS_LIST, UserSession.getToken(), null);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<BusDTO>>(){}.getType();
                List<BusDTO> buses = gson.fromJson(res.getData(), listType);
                busesTableModel.setRowCount(0);
                if (buses != null) {
                    for (BusDTO b : buses) {
                        busesTableModel.addRow(new Object[]{
                                b.getBusId(),
                                b.getPlateNumber(),
                                b.getBusType(),
                                b.getTotalSeats(),
                                b.getStatus()
                        });
                    }
                }
            }
        }, null);
    }

    private void loadUsers() {
        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_USER_LIST, UserSession.getToken(), null);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<UserDTO>>(){}.getType();
                List<UserDTO> users = gson.fromJson(res.getData(), listType);
                currentUsers = users != null ? users : new ArrayList<>();
                usersTableModel.setRowCount(0);
                for (UserDTO u : currentUsers) {
                    usersTableModel.addRow(new Object[]{
                            u.getUserId(),
                            u.getUsername(),
                            u.getFullName(),
                            u.getEmail(),
                            u.getPhone(),
                            u.getRole(),
                            u.getStatus()
                    });
                }
            }
        }, null);
    }

    private void loadUsersForChat() {
        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_USER_LIST, UserSession.getToken(), null);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<UserDTO>>(){}.getType();
                List<UserDTO> users = gson.fromJson(res.getData(), listType);
                chatUserListModel.clear();
                UserDTO me = UserSession.getUser();
                if (users != null) {
                    for (UserDTO u : users) {
                        if (me != null && u.getUserId() != me.getUserId()) {
                            chatUserListModel.addElement(u);
                        }
                    }
                }
            }
        }, null);
    }

    private void showAddTripDialog() {
        JDialog dialog = new JDialog(this, "Tạo Chuyến Xe Mới", true);
        dialog.setSize(440, 480);
        dialog.setLocationRelativeTo(this);
        dialog.setLayout(new BorderLayout());

        JPanel form = CommonUI.createCardPanel();
        form.setLayout(new GridLayout(6, 2, 10, 12));

        JTextField txtRouteId = new JTextField("1");
        JTextField txtBusId = new JTextField("1");
        JTextField txtDriverId = new JTextField("1");
        JTextField txtDepTime = new JTextField("2026-11-25 08:00:00");
        JTextField txtArrTime = new JTextField("2026-11-25 14:00:00");
        JTextField txtPrice = new JTextField("250000");

        form.add(new JLabel("Mã tuyến đường (Route ID):")); form.add(txtRouteId);
        form.add(new JLabel("Mã xe (Bus ID):")); form.add(txtBusId);
        form.add(new JLabel("Mã tài xế (Driver ID):")); form.add(txtDriverId);
        form.add(new JLabel("Giờ xuất bến (YYYY-MM-DD HH:mm:ss):")); form.add(txtDepTime);
        form.add(new JLabel("Giờ đến nơi (YYYY-MM-DD HH:mm:ss):")); form.add(txtArrTime);
        form.add(new JLabel("Giá vé (VNĐ):")); form.add(txtPrice);

        JButton btnSave = CommonUI.createPrimaryButton("Lưu Chuyến Xe");
        btnSave.addActionListener(e -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("routeId", Long.parseLong(txtRouteId.getText().trim()));
                d.addProperty("busId", Long.parseLong(txtBusId.getText().trim()));
                d.addProperty("driverId", Long.parseLong(txtDriverId.getText().trim()));
                d.addProperty("departureTime", txtDepTime.getText().trim());
                d.addProperty("arrivalTime", txtArrTime.getText().trim());
                d.addProperty("ticketPrice", new BigDecimal(txtPrice.getText().trim()));
                d.addProperty("status", "SCHEDULED");

                CommonUI.runAsync(() -> {
                    try {
                        Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_TRIP_CREATE, UserSession.getToken(), d);
                        return client.sendRequest(req);
                    } catch (Exception ex) {
                        return Response.error(null, 500, ex.getMessage());
                    }
                }, res -> {
                    if (res.isSuccess()) {
                        CommonUI.showSuccess(dialog, "Tạo chuyến xe thành công!");
                        dialog.dispose();
                        loadTrips();
                        loadDashboardStats();
                    } else {
                        CommonUI.showError(dialog, "Lỗi: " + res.getMessage());
                    }
                }, null);
            } catch (Exception ex) {
                CommonUI.showError(dialog, "Dữ liệu nhập vào không hợp lệ: " + ex.getMessage());
            }
        });

        dialog.add(form, BorderLayout.CENTER);
        JPanel btm = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btm.add(btnSave);
        dialog.add(btm, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void showAddRouteDialog() {
        JDialog dialog = new JDialog(this, "Thêm Tuyến Đường Mới", true);
        dialog.setSize(400, 320);
        dialog.setLocationRelativeTo(this);
        dialog.setLayout(new BorderLayout());

        JPanel form = CommonUI.createCardPanel();
        form.setLayout(new GridLayout(4, 2, 10, 12));

        JTextField txtDep = new JTextField();
        JTextField txtDest = new JTextField();
        JTextField txtDist = new JTextField("300");
        JTextField txtDur = new JTextField("360");

        form.add(new JLabel("Điểm đi:")); form.add(txtDep);
        form.add(new JLabel("Điểm đến:")); form.add(txtDest);
        form.add(new JLabel("Khoảng cách (km):")); form.add(txtDist);
        form.add(new JLabel("Thời gian ước tính (phút):")); form.add(txtDur);

        JButton btnSave = CommonUI.createPrimaryButton("Lưu Tuyến");
        btnSave.addActionListener(e -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("departure", txtDep.getText().trim());
                d.addProperty("destination", txtDest.getText().trim());
                d.addProperty("distanceKm", Double.parseDouble(txtDist.getText().trim()));
                d.addProperty("estimatedDuration", Integer.parseInt(txtDur.getText().trim()));

                CommonUI.runAsync(() -> {
                    try {
                        Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_ROUTE_CREATE, UserSession.getToken(), d);
                        return client.sendRequest(req);
                    } catch (Exception ex) {
                        return Response.error(null, 500, ex.getMessage());
                    }
                }, res -> {
                    if (res.isSuccess()) {
                        CommonUI.showSuccess(dialog, "Thêm tuyến thành công!");
                        dialog.dispose();
                        loadRoutes();
                    } else {
                        CommonUI.showError(dialog, "Lỗi: " + res.getMessage());
                    }
                }, null);
            } catch (Exception ex) {
                CommonUI.showError(dialog, "Dữ liệu không hợp lệ: " + ex.getMessage());
            }
        });

        dialog.add(form, BorderLayout.CENTER);
        JPanel btm = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btm.add(btnSave);
        dialog.add(btm, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void showAddBusDialog() {
        JDialog dialog = new JDialog(this, "Thêm Phương Tiện Xe Mới", true);
        dialog.setSize(400, 280);
        dialog.setLocationRelativeTo(this);
        dialog.setLayout(new BorderLayout());

        JPanel form = CommonUI.createCardPanel();
        form.setLayout(new GridLayout(3, 2, 10, 12));

        JTextField txtPlate = new JTextField("29B-999.88");
        JComboBox<String> cbType = new JComboBox<>(new String[]{"GIƯỜNG NẰM 34 CHỖ", "LIMOUSINE 22 PHÒNG", "GHẾ NGỒI 45 CHỖ"});
        JTextField txtSeats = new JTextField("34");

        form.add(new JLabel("Biển số xe:")); form.add(txtPlate);
        form.add(new JLabel("Loại xe:")); form.add(cbType);
        form.add(new JLabel("Tổng số ghế:")); form.add(txtSeats);

        JButton btnSave = CommonUI.createPrimaryButton("Lưu Xe");
        btnSave.addActionListener(e -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("plateNumber", txtPlate.getText().trim());
                d.addProperty("busType", (String) cbType.getSelectedItem());
                d.addProperty("totalSeats", Integer.parseInt(txtSeats.getText().trim()));

                CommonUI.runAsync(() -> {
                    try {
                        Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_BUS_CREATE, UserSession.getToken(), d);
                        return client.sendRequest(req);
                    } catch (Exception ex) {
                        return Response.error(null, 500, ex.getMessage());
                    }
                }, res -> {
                    if (res.isSuccess()) {
                        CommonUI.showSuccess(dialog, "Thêm xe và khởi tạo sơ đồ ghế thành công!");
                        dialog.dispose();
                        loadBuses();
                    } else {
                        CommonUI.showError(dialog, "Lỗi: " + res.getMessage());
                    }
                }, null);
            } catch (Exception ex) {
                CommonUI.showError(dialog, "Dữ liệu không hợp lệ: " + ex.getMessage());
            }
        });

        dialog.add(form, BorderLayout.CENTER);
        JPanel btm = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btm.add(btnSave);
        dialog.add(btm, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void cancelSelectedTrip() {
        int row = tripsTable.getSelectedRow();
        if (row < 0) {
            CommonUI.showError(this, "Vui lòng chọn 1 chuyến xe cần hủy!");
            return;
        }
        long tripId = (long) tripsTableModel.getValueAt(row, 0);

        int confirm = JOptionPane.showConfirmDialog(this, "Bạn có chắc chắn muốn hủy chuyến xe #" + tripId + " không?", "Xác nhận hủy chuyến", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;

        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("tripId", tripId);
                Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_TRIP_CANCEL, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return Response.error(null, 500, e.getMessage());
            }
        }, res -> {
            if (res.isSuccess()) {
                CommonUI.showSuccess(this, "Hủy chuyến xe thành công!");
                loadTrips();
                loadDashboardStats();
            } else {
                CommonUI.showError(this, "Lỗi: " + res.getMessage());
            }
        }, null);
    }

    private void toggleLockUser() {
        int row = usersTable.getSelectedRow();
        if (row < 0) {
            CommonUI.showError(this, "Vui lòng chọn 1 người dùng!");
            return;
        }

        long userId = (long) usersTableModel.getValueAt(row, 0);
        String currentStatus = (String) usersTableModel.getValueAt(row, 6);
        boolean shouldLock = !"LOCKED".equalsIgnoreCase(currentStatus);

        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("userId", userId);
                d.addProperty("locked", shouldLock);
                Request req = new Request(null, ProtocolConstants.ACTION_ADMIN_USER_LOCK, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return Response.error(null, 500, e.getMessage());
            }
        }, res -> {
            if (res.isSuccess()) {
                CommonUI.showSuccess(this, "Cập nhật trạng thái người dùng thành công!");
                loadUsers();
            } else {
                CommonUI.showError(this, "Lỗi: " + res.getMessage());
            }
        }, null);
    }

    private void logout() {
        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_AUTH_LOGOUT, UserSession.getToken(), null);
                client.sendRequest(req);
            } catch (Exception ignored) {}
        });
        UserSession.clear();
        SocketClient.resetInstance();
        new LoginFrame().setVisible(true);
        dispose();
    }
}
