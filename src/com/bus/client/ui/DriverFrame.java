package com.bus.client.ui;

import com.bus.client.network.CallManager;
import com.bus.client.network.SocketClient;
import com.bus.client.session.UserSession;
import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.BookingDetailDTO;
import com.bus.common.dto.TripDTO;
import com.bus.common.dto.UserDTO;
import com.bus.common.enums.TripStatus;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.Request;
import com.bus.common.protocol.Response;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class DriverFrame extends JFrame {
    private final SocketClient client;
    private final Gson gson = new Gson();

    private JComboBox<TripDTO> cbTrips;
    private List<TripDTO> assignedTrips = new ArrayList<>();
    private TripDTO selectedTrip;

    // Trip info labels
    private JLabel lblRoute;
    private JLabel lblBus;
    private JLabel lblDepartureTime;
    private JLabel lblArrivalTime;
    private JLabel lblTripStatus;
    private JComboBox<TripStatus> cbUpdateStatus;
    private JButton btnUpdateStatus;

    // Passenger table
    private DefaultTableModel passengersModel;
    private JTable passengersTable;
    private List<BookingDTO> currentPassengers = new ArrayList<>();

    // Incident report
    private JTextArea txtIncidentDesc;
    private JButton btnReportIncident;

    // Chat
    private ChatPanel chatPanel;

    public DriverFrame() {
        super("Vé xe nhanh — Tài xế (Server: " + SocketClient.getCurrentServerLabel() + ")");
        this.client = SocketClient.getInstance();
        initUI();
        registerGlobalCallListener();
        loadAssignedTrips();
    }

    private void initUI() {
        setSize(1150, 750);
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
        JLabel logo = new JLabel("🚌");
        logo.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 28));
        JLabel title = new JLabel("BÀN ĐIỀU KHIỂN TÀI XẾ XE KHÁCH");
        title.setFont(CommonUI.FONT_HEADER);
        title.setForeground(CommonUI.PRIMARY_DARK);
        brandPanel.add(logo);
        brandPanel.add(title);

        JPanel userPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        userPanel.setOpaque(false);
        UserDTO user = UserSession.getUser();
        JLabel nameLbl = new JLabel(user != null ? user.getFullName() : "Tài xế");
        nameLbl.setFont(CommonUI.FONT_BOLD);
        JLabel badge = CommonUI.createBadge("TÀI XẾ", CommonUI.WARNING_BG, CommonUI.WARNING);

        JButton btnCallAdmin = CommonUI.createButton("📞 Gọi Admin", CommonUI.DANGER, Color.WHITE, CommonUI.FONT_BOLD);
        btnCallAdmin.addActionListener(e -> callAdmin());

        JButton btnRmiLog = CommonUI.createOutlineButton("📋 Nhật ký RMI", new Color(13, 148, 136));
        btnRmiLog.addActionListener(e -> new RmiLogDialog(this).setVisible(true));

        JButton btnLogout = CommonUI.createOutlineButton("Đăng xuất", CommonUI.DANGER);
        btnLogout.addActionListener(e -> logout());

        userPanel.add(nameLbl);
        userPanel.add(badge);
        userPanel.add(btnCallAdmin);
        userPanel.add(btnRmiLog);
        userPanel.add(btnLogout);

        headerPanel.add(brandPanel, BorderLayout.WEST);
        headerPanel.add(userPanel, BorderLayout.EAST);
        add(headerPanel, BorderLayout.NORTH);

        // Content Tabs
        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setFont(CommonUI.FONT_BOLD);
        tabbedPane.setBackground(Color.WHITE);

        tabbedPane.addTab("📋 Chuyến Xe & Điểm Danh Hành Khách", createTripAndBoardingPanel());
        tabbedPane.addTab("⚠️ Báo Cáo Sự Cố Dọc Đường", createIncidentPanel());
        tabbedPane.addTab("💬 Chat Chuyến Xe & Điều Hành", createChatTab());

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

    private JPanel createTripAndBoardingPanel() {
        JPanel panel = new JPanel(new BorderLayout(15, 15));
        panel.setBackground(CommonUI.BG_LIGHT);
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));

        // Top: Trip selector & Trip info card
        JPanel topCard = CommonUI.createCardPanel("Chuyến Xe Phân Công");
        topCard.setLayout(new BorderLayout(15, 10));

        JPanel selectorRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        selectorRow.setOpaque(false);
        JLabel selLbl = new JLabel("Chọn chuyến xe:");
        selLbl.setFont(CommonUI.FONT_BOLD);

        cbTrips = new JComboBox<>();
        cbTrips.setFont(CommonUI.FONT_REGULAR);
        cbTrips.setPreferredSize(new Dimension(380, 32));
        cbTrips.addActionListener(e -> onTripSelected());

        JButton btnRefreshTrips = CommonUI.createOutlineButton("Làm mới", CommonUI.PRIMARY);
        btnRefreshTrips.addActionListener(e -> loadAssignedTrips());

        selectorRow.add(selLbl);
        selectorRow.add(cbTrips);
        selectorRow.add(btnRefreshTrips);
        topCard.add(selectorRow, BorderLayout.NORTH);

        // Trip Details & Status Updater
        JPanel detailsGrid = new JPanel(new GridLayout(2, 4, 15, 8));
        detailsGrid.setOpaque(false);
        detailsGrid.setBorder(new EmptyBorder(8, 0, 8, 0));

        lblRoute = new JLabel("Tuyến: Đang tải...");
        lblRoute.setFont(CommonUI.FONT_BOLD);
        lblBus = new JLabel("Xe: ...");
        lblBus.setFont(CommonUI.FONT_REGULAR);
        lblDepartureTime = new JLabel("Khởi hành: ...");
        lblDepartureTime.setFont(CommonUI.FONT_REGULAR);
        lblArrivalTime = new JLabel("Dự kiến đến: ...");
        lblArrivalTime.setFont(CommonUI.FONT_REGULAR);

        lblTripStatus = new JLabel("Trạng thái: SCHEDULED");
        lblTripStatus.setFont(CommonUI.FONT_BOLD);
        lblTripStatus.setForeground(CommonUI.PRIMARY);

        JPanel updateStatusRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        updateStatusRow.setOpaque(false);
        cbUpdateStatus = new JComboBox<>(TripStatus.values());
        cbUpdateStatus.setFont(CommonUI.FONT_REGULAR);

        btnUpdateStatus = CommonUI.createPrimaryButton("Cập Nhật Trạng Thái");
        btnUpdateStatus.addActionListener(e -> updateTripStatus());
        updateStatusRow.add(cbUpdateStatus);
        updateStatusRow.add(btnUpdateStatus);

        detailsGrid.add(lblRoute);
        detailsGrid.add(lblBus);
        detailsGrid.add(lblDepartureTime);
        detailsGrid.add(lblArrivalTime);
        detailsGrid.add(lblTripStatus);
        detailsGrid.add(updateStatusRow);

        topCard.add(detailsGrid, BorderLayout.CENTER);
        panel.add(topCard, BorderLayout.NORTH);

        // Center: Passengers Boarding Check-in Table
        JPanel boardingCard = CommonUI.createCardPanel("Danh Sách Hành Khách & Điểm Danh (Boarding)");
        boardingCard.setLayout(new BorderLayout(0, 10));

        JPanel tableBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        tableBar.setOpaque(false);
        JButton btnCallPassenger = CommonUI.createSuccessButton("📞 Gọi Cho Hành Khách");
        btnCallPassenger.addActionListener(e -> callSelectedPassenger());

        JButton btnToggleBoarding = CommonUI.createPrimaryButton("✓ Điểm danh: Đã Lên Xe");
        btnToggleBoarding.addActionListener(e -> toggleBoardingStatus(true));

        JButton btnToggleUnboard = CommonUI.createOutlineButton("Hủy điểm danh", CommonUI.DANGER);
        btnToggleUnboard.addActionListener(e -> toggleBoardingStatus(false));

        JButton btnRefreshPassengers = CommonUI.createOutlineButton("Làm mới danh sách", CommonUI.PRIMARY);
        btnRefreshPassengers.addActionListener(e -> loadPassengers());

        tableBar.add(btnToggleBoarding);
        tableBar.add(btnToggleUnboard);
        tableBar.add(btnCallPassenger);
        tableBar.add(btnRefreshPassengers);
        boardingCard.add(tableBar, BorderLayout.NORTH);

        String[] cols = {"Mã vé", "Tên hành khách", "Số điện thoại", "Vị trí ghế", "Giá vé", "Trạng thái vé", "Điểm danh lên xe"};
        passengersModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        passengersTable = new JTable(passengersModel);
        CommonUI.styleTable(passengersTable);
        boardingCard.add(new JScrollPane(passengersTable), BorderLayout.CENTER);

        panel.add(boardingCard, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createIncidentPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(CommonUI.BG_LIGHT);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        JPanel card = CommonUI.createCardPanel("Báo Cáo Sự Cố Dọc Đường (Khẩn Cấp Gửi Về Admin)");
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JLabel info = new JLabel("<html>Nếu xe gặp trục trặc kỹ thuật, tai nạn, ngập nước hoặc tắc đường nghiêm trọng,<br/>" +
                "hãy nhập chi tiết mô tả và bấm Gửi để Trung tâm điều hành tiếp nhận & hỗ trợ kịp thời:</html>");
        info.setFont(CommonUI.FONT_REGULAR);
        card.add(info);
        card.add(Box.createVerticalStrut(14));

        txtIncidentDesc = new JTextArea(8, 50);
        txtIncidentDesc.setFont(CommonUI.FONT_REGULAR);
        txtIncidentDesc.setLineWrap(true);
        txtIncidentDesc.setWrapStyleWord(true);
        txtIncidentDesc.setBorder(new CompoundBorder(
                new LineBorder(CommonUI.BORDER_COLOR, 1),
                new EmptyBorder(8, 10, 8, 10)
        ));

        JScrollPane scroll = new JScrollPane(txtIncidentDesc);
        scroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 180));
        card.add(scroll);
        card.add(Box.createVerticalStrut(20));

        btnReportIncident = CommonUI.createButton("⚠️ Gửi Báo Cáo Sự Cố Cho Quản Trị Viên", CommonUI.DANGER, Color.WHITE, CommonUI.FONT_BOLD);
        btnReportIncident.addActionListener(e -> reportIncident());
        card.add(btnReportIncident);

        panel.add(card, BorderLayout.NORTH);
        return panel;
    }

    private JPanel createChatTab() {
        JPanel panel = new JPanel(new BorderLayout());
        chatPanel = new ChatPanel();
        panel.add(chatPanel, BorderLayout.CENTER);
        return panel;
    }

    private void loadAssignedTrips() {
        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_DRIVER_TRIP_LIST, UserSession.getToken(), null);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<TripDTO>>(){}.getType();
                List<TripDTO> trips = gson.fromJson(res.getData(), listType);
                assignedTrips = trips != null ? trips : new ArrayList<>();

                cbTrips.removeAllItems();
                for (TripDTO t : assignedTrips) {
                    cbTrips.addItem(t);
                }

                if (!assignedTrips.isEmpty()) {
                    onTripSelected();
                } else {
                    lblRoute.setText("Không có chuyến nào được phân công hôm nay.");
                }
            }
        }, null);
    }

    private void onTripSelected() {
        selectedTrip = (TripDTO) cbTrips.getSelectedItem();
        if (selectedTrip == null) return;

        lblRoute.setText("Tuyến: " + selectedTrip.getDeparture() + " ➔ " + selectedTrip.getDestination());
        lblBus.setText("Xe: " + selectedTrip.getPlateNumber() + " (" + selectedTrip.getBusType() + ")");
        lblDepartureTime.setText("Khởi hành: " + selectedTrip.getDepartureTime());
        lblArrivalTime.setText("Đến nơi: " + selectedTrip.getArrivalTime());
        lblTripStatus.setText("Trạng thái: " + selectedTrip.getStatus());
        cbUpdateStatus.setSelectedItem(selectedTrip.getStatus());

        chatPanel.setConversation(null, null, null, null, selectedTrip.getTripId());
        loadPassengers();
    }

    private void loadPassengers() {
        if (selectedTrip == null) return;

        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("tripId", selectedTrip.getTripId());
                Request req = new Request(null, ProtocolConstants.ACTION_DRIVER_PASSENGERS, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<BookingDTO>>(){}.getType();
                List<BookingDTO> passengers = gson.fromJson(res.getData(), listType);
                currentPassengers = passengers != null ? passengers : new ArrayList<>();

                passengersModel.setRowCount(0);
                for (BookingDTO b : currentPassengers) {
                    String boardingText = "Chưa lên xe";
                    if (b.getDetails() != null && !b.getDetails().isEmpty()) {
                        String st = b.getDetails().get(0).getBoardingStatus();
                        if ("BOARDED".equalsIgnoreCase(st)) boardingText = "✓ ĐÃ LÊN XE";
                    }

                    passengersModel.addRow(new Object[]{
                            b.getBookingCode(),
                            b.getCustomerName(),
                            b.getCustomerPhone(),
                            b.getSeats(),
                            CommonUI.formatVND(b.getTotalAmount()),
                            b.getStatus(),
                            boardingText
                    });
                }
            }
        }, null);
    }

    private void updateTripStatus() {
        if (selectedTrip == null) return;
        TripStatus newStatus = (TripStatus) cbUpdateStatus.getSelectedItem();
        if (newStatus == null) return;

        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("tripId", selectedTrip.getTripId());
                d.addProperty("status", newStatus.name());
                Request req = new Request(null, ProtocolConstants.ACTION_DRIVER_TRIP_STATUS, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return Response.error(null, 500, e.getMessage());
            }
        }, res -> {
            if (res.isSuccess()) {
                CommonUI.showSuccess(this, "Đã cập nhật trạng thái chuyến xe sang: " + newStatus);
                selectedTrip.setStatus(newStatus);
                lblTripStatus.setText("Trạng thái: " + newStatus);
            } else {
                CommonUI.showError(this, "Lỗi: " + res.getMessage());
            }
        }, null);
    }

    private void toggleBoardingStatus(boolean boarded) {
        int row = passengersTable.getSelectedRow();
        if (row < 0) {
            CommonUI.showError(this, "Vui lòng chọn hành khách cần điểm danh!");
            return;
        }

        BookingDTO b = currentPassengers.get(row);
        if (b.getDetails() == null || b.getDetails().isEmpty()) return;
        long detailId = b.getDetails().get(0).getDetailId();

        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("detailId", detailId);
                d.addProperty("boarded", boarded);
                Request req = new Request(null, ProtocolConstants.ACTION_DRIVER_BOARDING, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return Response.error(null, 500, e.getMessage());
            }
        }, res -> {
            if (res.isSuccess()) {
                CommonUI.showSuccess(this, boarded ? "Điểm danh thành công: Hành khách đã lên xe!" : "Đã hủy điểm danh.");
                loadPassengers();
            } else {
                CommonUI.showError(this, "Lỗi: " + res.getMessage());
            }
        }, null);
    }

    private void callSelectedPassenger() {
        int row = passengersTable.getSelectedRow();
        if (row < 0) {
            CommonUI.showError(this, "Vui lòng chọn hành khách muốn gọi điện!");
            return;
        }
        BookingDTO b = currentPassengers.get(row);
        String name = b.getCustomerName();
        // Giả sử tài khoản khách hàng username là khachhang hoặc mapping
        String username = "khachhang"; // mặc định fallback
        CallManager.getInstance().initiateCall(username, name, "CUSTOMER");
        CallDialog dlg = new CallDialog(this);
        dlg.setVisible(true);
    }

    private void callAdmin() {
        CallManager.getInstance().initiateCall("admin", "Quản Trị Viên", "ADMIN");
        CallDialog dlg = new CallDialog(this);
        dlg.setVisible(true);
    }

    private void reportIncident() {
        if (selectedTrip == null) {
            CommonUI.showError(this, "Vui lòng chọn chuyến xe xảy ra sự cố!");
            return;
        }
        String desc = txtIncidentDesc.getText().trim();
        if (desc.isEmpty()) {
            CommonUI.showError(this, "Vui lòng nhập mô tả sự cố!");
            return;
        }

        btnReportIncident.setEnabled(false);
        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("tripId", selectedTrip.getTripId());
                d.addProperty("description", desc);
                Request req = new Request(null, ProtocolConstants.ACTION_DRIVER_INCIDENT_CREATE, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return Response.error(null, 500, e.getMessage());
            }
        }, res -> {
            btnReportIncident.setEnabled(true);
            if (res.isSuccess()) {
                CommonUI.showSuccess(this, "Đã gửi báo cáo sự cố về Trung tâm Điều hành Admin!");
                txtIncidentDesc.setText("");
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
