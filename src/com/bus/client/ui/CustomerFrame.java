package com.bus.client.ui;

import com.bus.client.network.CallManager;
import com.bus.client.network.SocketClient;
import com.bus.client.session.UserSession;
import com.bus.common.dto.*;
import com.bus.common.enums.SeatStatus;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.Request;
import com.bus.common.protocol.Response;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CustomerFrame extends JFrame {
    private final SocketClient client;
    private final Gson gson = new Gson();

    private JComboBox<String> cbDep;
    private JComboBox<String> cbDest;
    private JTextField txtDate;

    // Search results table
    private DefaultTableModel tripsModel;
    private JTable tripsTable;
    private List<TripDTO> searchResults = new ArrayList<>();
    private TripDTO selectedTrip;

    // Seat Map components
    private JPanel seatMapCard;
    private JPanel lowerDeckPanel;
    private JPanel upperDeckPanel;
    private JLabel lblSelectedSeatsInfo;
    private JLabel lblTotalAmountInfo;
    private JLabel lblCountdownTimer;
    private JButton btnHoldSeats;
    private JButton btnPayNow;
    private JButton btnReleaseSeats;

    private final Map<Long, JButton> seatButtonMap = new HashMap<>();
    private final Set<Long> selectedSeatIds = new HashSet<>();
    private final Set<String> selectedSeatNumbers = new HashSet<>();
    private List<SeatDTO> currentSeatMap = new ArrayList<>();

    // Countdown timer for 5-minute hold
    private javax.swing.Timer holdTimer;
    private int secondsRemaining = 300;

    // My Bookings
    private DefaultTableModel myBookingsModel;
    private JTable myBookingsTable;
    private List<BookingDTO> myBookings = new ArrayList<>();

    // Chat
    private ChatPanel chatPanel;

    public CustomerFrame() {
        super("Vé xe nhanh — Khách hàng (Server: " + SocketClient.getCurrentServerLabel() + ")");
        this.client = SocketClient.getInstance();
        initUI();
        registerGlobalCallListener();
        registerRealtimeSeatListener();
        searchTrips();
        loadMyBookings();
    }

    private void initUI() {
        setSize(1240, 800);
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
        JLabel logo = new JLabel("🚍");
        logo.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 28));
        JLabel title = new JLabel("Vé xe nhanh");
        title.setFont(CommonUI.FONT_HEADER);
        title.setForeground(CommonUI.PRIMARY_DARK);
        brandPanel.add(logo);
        brandPanel.add(title);

        JPanel userPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        userPanel.setOpaque(false);
        UserDTO user = UserSession.getUser();
        JLabel nameLbl = new JLabel(user != null ? ("Chào, " + user.getFullName()) : "Khách hàng");
        nameLbl.setFont(CommonUI.FONT_BOLD);
        JLabel badge = CommonUI.createBadge("KHÁCH HÀNG", CommonUI.SUCCESS_BG, CommonUI.SUCCESS);

        JButton btnCallHotline = CommonUI.createButton("📞 Hotline Nhà Xe", CommonUI.PRIMARY, Color.WHITE, CommonUI.FONT_BOLD);
        btnCallHotline.addActionListener(e -> callHotline());

        JButton btnRmiLog = CommonUI.createOutlineButton("📋 Nhật ký RMI", new Color(13, 148, 136));
        btnRmiLog.addActionListener(e -> new RmiLogDialog(this).setVisible(true));

        JButton btnLogout = CommonUI.createOutlineButton("Đăng xuất", CommonUI.DANGER);
        btnLogout.addActionListener(e -> logout());

        userPanel.add(nameLbl);
        userPanel.add(badge);
        userPanel.add(btnCallHotline);
        userPanel.add(btnRmiLog);
        userPanel.add(btnLogout);

        headerPanel.add(brandPanel, BorderLayout.WEST);
        headerPanel.add(userPanel, BorderLayout.EAST);
        add(headerPanel, BorderLayout.NORTH);

        // Content Tabs
        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setFont(CommonUI.FONT_BOLD);
        tabbedPane.setBackground(Color.WHITE);

        tabbedPane.addTab("🔍 Tìm Chuyến & Chọn Ghế", createBookingTab());
        tabbedPane.addTab("🎫 Vé Của Tôi & Lịch Sử", createMyBookingsTab());
        tabbedPane.addTab("💬 Hỗ Trợ Trực Tuyến & Hotline", createChatTab());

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

    private void registerRealtimeSeatListener() {
        // Cập nhật sơ đồ ghế realtime khi người khác đặt ghế
        client.addEventListener(ProtocolConstants.EVENT_SEAT_UPDATED, ev -> {
            SwingUtilities.invokeLater(() -> {
                if (selectedTrip != null) {
                    loadSeatMap(selectedTrip.getTripId());
                }
            });
        });
    }

    private JPanel createBookingTab() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBackground(CommonUI.BG_LIGHT);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));

        // Top Search Bar
        JPanel searchCard = CommonUI.createCardPanel();
        searchCard.setLayout(new FlowLayout(FlowLayout.LEFT, 15, 6));

        JLabel l1 = new JLabel("Điểm đi:"); l1.setFont(CommonUI.FONT_BOLD);
        cbDep = new JComboBox<>(new String[]{"Tất cả điểm đi", "Hà Nội", "TP. Hồ Chí Minh", "Đà Nẵng", "Hải Phòng", "Sa Pa", "Nha Trang", "Cần Thơ"});
        cbDep.setFont(CommonUI.FONT_REGULAR);

        JLabel l2 = new JLabel("Điểm đến:"); l2.setFont(CommonUI.FONT_BOLD);
        cbDest = new JComboBox<>(new String[]{"Tất cả điểm đến", "Hà Nội", "TP. Hồ Chí Minh", "Đà Nẵng", "Hải Phòng", "Sa Pa", "Nha Trang", "Cần Thơ"});
        cbDest.setFont(CommonUI.FONT_REGULAR);

        JLabel l3 = new JLabel("Ngày đi:"); l3.setFont(CommonUI.FONT_BOLD);
        txtDate = new JTextField("", 10);
        txtDate.setFont(CommonUI.FONT_REGULAR);
        txtDate.setToolTipText("Để trống hoặc nhập YYYY-MM-DD");

        JButton btnSearch = CommonUI.createPrimaryButton("🔍 Tìm Chuyến Xe");
        btnSearch.addActionListener(e -> searchTrips());

        searchCard.add(l1); searchCard.add(cbDep);
        searchCard.add(l2); searchCard.add(cbDest);
        searchCard.add(l3); searchCard.add(txtDate);
        searchCard.add(btnSearch);
        panel.add(searchCard, BorderLayout.NORTH);

        // Center SplitPane: Left = Trip list, Right = Visual Seat Map
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setResizeWeight(0.55);
        splitPane.setBorder(null);

        // Left Panel: Trips Table
        JPanel leftPanel = CommonUI.createCardPanel("Danh Sách Chuyến Xe Khả Dụng");
        leftPanel.setLayout(new BorderLayout(0, 10));

        String[] cols = {"ID", "Tuyến đường", "Giờ đi", "Giờ đến", "Loại xe", "Biển số", "Giá vé", "Ghế trống"};
        tripsModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        tripsTable = new JTable(tripsModel);
        CommonUI.styleTable(tripsTable);
        tripsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = tripsTable.getSelectedRow();
                if (row >= 0 && row < searchResults.size()) {
                    selectTrip(searchResults.get(row));
                }
            }
        });
        leftPanel.add(new JScrollPane(tripsTable), BorderLayout.CENTER);
        splitPane.setLeftComponent(leftPanel);

        // Right Panel: Visual Seat Map
        seatMapCard = CommonUI.createCardPanel("Sơ Đồ Ghế Xe Trực Quan");
        seatMapCard.setLayout(new BorderLayout(0, 10));

        // Legend: Trống, Đang giữ, Đã bán, Đang chọn
        JPanel legendPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 4));
        legendPanel.setOpaque(false);
        legendPanel.add(CommonUI.createBadge("Trống", CommonUI.SUCCESS, Color.WHITE));
        legendPanel.add(CommonUI.createBadge("Đang giữ (5p)", CommonUI.WARNING, Color.WHITE));
        legendPanel.add(CommonUI.createBadge("Đã bán", CommonUI.DANGER, Color.WHITE));
        legendPanel.add(CommonUI.createBadge("Đang chọn", CommonUI.PRIMARY, Color.WHITE));
        seatMapCard.add(legendPanel, BorderLayout.NORTH);

        // Seat Decks: Deck 1 (Lower) and Deck 2 (Upper)
        JPanel decksContainer = new JPanel(new GridLayout(1, 2, 12, 0));
        decksContainer.setOpaque(false);

        lowerDeckPanel = new JPanel(new GridLayout(6, 3, 6, 6));
        lowerDeckPanel.setBackground(Color.WHITE);
        lowerDeckPanel.setBorder(BorderFactory.createTitledBorder("TẦNG DƯỚI (TẦNG 1)"));

        upperDeckPanel = new JPanel(new GridLayout(6, 3, 6, 6));
        upperDeckPanel.setBackground(Color.WHITE);
        upperDeckPanel.setBorder(BorderFactory.createTitledBorder("TẦNG TRÊN (TẦNG 2)"));

        decksContainer.add(new JScrollPane(lowerDeckPanel));
        decksContainer.add(new JScrollPane(upperDeckPanel));
        seatMapCard.add(decksContainer, BorderLayout.CENTER);

        // Bottom action bar: selected seats info, timer, hold & payment buttons
        JPanel bottomAction = new JPanel();
        bottomAction.setLayout(new BoxLayout(bottomAction, BoxLayout.Y_AXIS));
        bottomAction.setOpaque(false);
        bottomAction.setBorder(new EmptyBorder(8, 0, 0, 0));

        lblSelectedSeatsInfo = new JLabel("Ghế đã chọn: Chưa có");
        lblSelectedSeatsInfo.setFont(CommonUI.FONT_BOLD);

        lblTotalAmountInfo = new JLabel("Tổng tiền: 0 ₫");
        lblTotalAmountInfo.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblTotalAmountInfo.setForeground(CommonUI.PRIMARY);

        lblCountdownTimer = new JLabel("Thời gian giữ chỗ: --:--");
        lblCountdownTimer.setFont(CommonUI.FONT_BOLD);
        lblCountdownTimer.setForeground(CommonUI.WARNING);

        JPanel infoRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 15, 0));
        infoRow.setOpaque(false);
        infoRow.add(lblSelectedSeatsInfo);
        infoRow.add(lblTotalAmountInfo);
        infoRow.add(lblCountdownTimer);
        bottomAction.add(infoRow);
        bottomAction.add(Box.createVerticalStrut(8));

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        btnRow.setOpaque(false);

        btnReleaseSeats = CommonUI.createOutlineButton("Hủy chọn", CommonUI.DANGER);
        btnReleaseSeats.addActionListener(e -> releaseSelectedSeats());
        btnReleaseSeats.setEnabled(false);

        btnHoldSeats = CommonUI.createButton("🔒 Giữ Chỗ (5 Phút)", CommonUI.WARNING, Color.WHITE, CommonUI.FONT_BOLD);
        btnHoldSeats.addActionListener(e -> holdSelectedSeats());
        btnHoldSeats.setEnabled(false);

        btnPayNow = CommonUI.createSuccessButton("💳 Thanh Toán Ngay");
        btnPayNow.addActionListener(e -> proceedToPayment());
        btnPayNow.setEnabled(false);

        btnRow.add(btnReleaseSeats);
        btnRow.add(btnHoldSeats);
        btnRow.add(btnPayNow);
        bottomAction.add(btnRow);

        seatMapCard.add(bottomAction, BorderLayout.SOUTH);
        splitPane.setRightComponent(seatMapCard);

        panel.add(splitPane, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createMyBookingsTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(CommonUI.BG_LIGHT);
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        bar.setOpaque(false);

        JButton btnRefreshBookings = CommonUI.createOutlineButton("Làm mới danh sách", CommonUI.PRIMARY);
        btnRefreshBookings.addActionListener(e -> loadMyBookings());

        JButton btnCancel = CommonUI.createDangerButton("Hủy Vé Đã Chọn");
        btnCancel.addActionListener(e -> cancelBooking());

        JButton btnCallDriver = CommonUI.createButton("📞 Gọi Tài Xế Chuyến Xe", CommonUI.ACCENT, Color.WHITE, CommonUI.FONT_BOLD);
        btnCallDriver.addActionListener(e -> callDriverForBooking());

        JButton btnChatDriver = CommonUI.createPrimaryButton("💬 Chat Với Tài Xế");
        btnChatDriver.addActionListener(e -> chatWithDriverForBooking());

        bar.add(btnRefreshBookings);
        bar.add(btnCancel);
        bar.add(btnCallDriver);
        bar.add(btnChatDriver);
        panel.add(bar, BorderLayout.NORTH);

        String[] cols = {"Mã vé", "Tuyến đường", "Giờ khởi hành", "Xe", "Tài xế", "SĐT Tài xế", "Ghế", "Tổng tiền", "Trạng thái vé", "Thanh toán", "Ngày đặt"};
        myBookingsModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        myBookingsTable = new JTable(myBookingsModel);
        CommonUI.styleTable(myBookingsTable);
        panel.add(new JScrollPane(myBookingsTable), BorderLayout.CENTER);

        return panel;
    }

    private JPanel createChatTab() {
        JPanel panel = new JPanel(new BorderLayout());
        chatPanel = new ChatPanel();
        chatPanel.setConversation(1L, "admin", "Tổng Đài CSKH & Điều Hành Xe", "ADMIN", 0);
        panel.add(chatPanel, BorderLayout.CENTER);
        return panel;
    }

    private void searchTrips() {
        String dep = (String) cbDep.getSelectedItem();
        String dest = (String) cbDest.getSelectedItem();
        String date = txtDate.getText().trim();

        if ("Tất cả điểm đi".equals(dep)) dep = null;
        if ("Tất cả điểm đến".equals(dest)) dest = null;
        if (date.isEmpty()) date = null;

        String fDep = dep;
        String fDest = dest;
        String fDate = date;

        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                if (fDep != null) d.addProperty("departure", fDep);
                if (fDest != null) d.addProperty("destination", fDest);
                if (fDate != null) d.addProperty("date", fDate);

                Request req = new Request(null, ProtocolConstants.ACTION_TRIP_SEARCH, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<TripDTO>>(){}.getType();
                List<TripDTO> list = gson.fromJson(res.getData(), listType);
                searchResults = list != null ? list : new ArrayList<>();

                tripsModel.setRowCount(0);
                for (TripDTO t : searchResults) {
                    tripsModel.addRow(new Object[]{
                            t.getTripId(),
                            t.getDeparture() + " ➔ " + t.getDestination(),
                            t.getDepartureTime(),
                            t.getArrivalTime(),
                            t.getBusType(),
                            t.getPlateNumber(),
                            CommonUI.formatVND(t.getTicketPrice()),
                            t.getAvailableSeats() + " / " + t.getTotalSeats()
                    });
                }
            }
        }, null);
    }

    private void selectTrip(TripDTO trip) {
        this.selectedTrip = trip;
        selectedSeatIds.clear();
        selectedSeatNumbers.clear();
        updateSelectedSeatsDisplay();
        loadSeatMap(trip.getTripId());
    }

    private void loadSeatMap(long tripId) {
        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("tripId", tripId);
                Request req = new Request(null, ProtocolConstants.ACTION_SEAT_MAP, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<SeatDTO>>(){}.getType();
                List<SeatDTO> seats = gson.fromJson(res.getData(), listType);
                currentSeatMap = seats != null ? seats : new ArrayList<>();
                renderSeatMap(currentSeatMap);
            }
        }, null);
    }

    private void renderSeatMap(List<SeatDTO> seats) {
        lowerDeckPanel.removeAll();
        upperDeckPanel.removeAll();
        seatButtonMap.clear();

        for (SeatDTO seat : seats) {
            JButton btn = new JButton(seat.getSeatNumber());
            btn.setFont(CommonUI.FONT_BOLD);
            btn.setFocusPainted(false);
            btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
            btn.setPreferredSize(new Dimension(50, 40));

            SeatStatus status = seat.getStatus();
            if (selectedSeatIds.contains(seat.getSeatId())) {
                btn.setBackground(CommonUI.SEAT_SELECTED);
                btn.setForeground(Color.WHITE);
            } else if (status == SeatStatus.AVAILABLE) {
                btn.setBackground(CommonUI.SEAT_AVAILABLE);
                btn.setForeground(Color.WHITE);
            } else if (status == SeatStatus.HELD) {
                btn.setBackground(CommonUI.SEAT_HELD);
                btn.setForeground(Color.WHITE);
            } else {
                btn.setBackground(CommonUI.SEAT_BOOKED);
                btn.setForeground(Color.WHITE);
                btn.setEnabled(false);
            }

            btn.addActionListener(e -> onSeatClicked(seat, btn));
            seatButtonMap.put(seat.getSeatId(), btn);

            // Phân tầng: Số ghế bắt đầu bằng B hoặc số > nửa tổng ghế -> Tầng 2
            String num = seat.getSeatNumber();
            if (num.startsWith("B") || num.contains("-2") || (num.matches("\\d+") && Integer.parseInt(num) > 17)) {
                upperDeckPanel.add(btn);
            } else {
                lowerDeckPanel.add(btn);
            }
        }

        lowerDeckPanel.revalidate();
        lowerDeckPanel.repaint();
        upperDeckPanel.revalidate();
        upperDeckPanel.repaint();
    }

    private void onSeatClicked(SeatDTO seat, JButton btn) {
        if (seat.getStatus() == SeatStatus.BOOKED) return;

        if (selectedSeatIds.contains(seat.getSeatId())) {
            selectedSeatIds.remove(seat.getSeatId());
            selectedSeatNumbers.remove(seat.getSeatNumber());
            btn.setBackground(seat.getStatus() == SeatStatus.HELD ? CommonUI.SEAT_HELD : CommonUI.SEAT_AVAILABLE);
        } else {
            selectedSeatIds.add(seat.getSeatId());
            selectedSeatNumbers.add(seat.getSeatNumber());
            btn.setBackground(CommonUI.SEAT_SELECTED);
        }

        updateSelectedSeatsDisplay();
    }

    private void updateSelectedSeatsDisplay() {
        if (selectedSeatNumbers.isEmpty()) {
            lblSelectedSeatsInfo.setText("Ghế đã chọn: Chưa có");
            lblTotalAmountInfo.setText("Tổng tiền: 0 ₫");
            btnHoldSeats.setEnabled(false);
            btnPayNow.setEnabled(false);
            btnReleaseSeats.setEnabled(false);
        } else {
            lblSelectedSeatsInfo.setText("Ghế đã chọn: " + String.join(", ", selectedSeatNumbers));
            BigDecimal unitPrice = selectedTrip != null ? selectedTrip.getTicketPrice() : BigDecimal.ZERO;
            BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(selectedSeatIds.size()));
            lblTotalAmountInfo.setText("Tổng tiền: " + CommonUI.formatVND(total));

            btnHoldSeats.setEnabled(true);
            btnPayNow.setEnabled(true);
            btnReleaseSeats.setEnabled(true);
        }
    }

    private void holdSelectedSeats() {
        if (selectedTrip == null || selectedSeatIds.isEmpty()) return;

        btnHoldSeats.setEnabled(false);
        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("tripId", selectedTrip.getTripId());
                JsonArray arr = new JsonArray();
                for (Long id : selectedSeatIds) arr.add(id);
                d.add("seatIds", arr);

                Request req = new Request(null, ProtocolConstants.ACTION_SEAT_HOLD, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return Response.error(null, 500, e.getMessage());
            }
        }, res -> {
            btnHoldSeats.setEnabled(true);
            if (res.isSuccess()) {
                CommonUI.showSuccess(this, "Đã giữ chỗ thành công trong 5 phút! Vui lòng tiến hành thanh toán.");
                startCountdownTimer();
                loadSeatMap(selectedTrip.getTripId());
            } else {
                CommonUI.showError(this, "Không thể giữ chỗ: " + res.getMessage());
                loadSeatMap(selectedTrip.getTripId());
            }
        }, null);
    }

    private void releaseSelectedSeats() {
        if (selectedTrip == null || selectedSeatIds.isEmpty()) return;

        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("tripId", selectedTrip.getTripId());
                JsonArray arr = new JsonArray();
                for (Long id : selectedSeatIds) arr.add(id);
                d.add("seatIds", arr);

                Request req = new Request(null, ProtocolConstants.ACTION_SEAT_RELEASE, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            stopCountdownTimer();
            selectedSeatIds.clear();
            selectedSeatNumbers.clear();
            updateSelectedSeatsDisplay();
            loadSeatMap(selectedTrip.getTripId());
        }, null);
    }

    private void startCountdownTimer() {
        stopCountdownTimer();
        secondsRemaining = 300;
        holdTimer = new Timer(1000, (ActionEvent e) -> {
            secondsRemaining--;
            if (secondsRemaining <= 0) {
                stopCountdownTimer();
                lblCountdownTimer.setText("Thời gian giữ chỗ: HẾT GIỜ");
                CommonUI.showInfo(this, "Đã hết thời gian giữ chỗ (5 phút). Ghế đã tự động giải phóng.");
                selectedSeatIds.clear();
                selectedSeatNumbers.clear();
                updateSelectedSeatsDisplay();
                if (selectedTrip != null) loadSeatMap(selectedTrip.getTripId());
            } else {
                int m = secondsRemaining / 60;
                int s = secondsRemaining % 60;
                lblCountdownTimer.setText(String.format("Thời gian giữ chỗ: %02d:%02d", m, s));
            }
        });
        holdTimer.start();
    }

    private void stopCountdownTimer() {
        if (holdTimer != null && holdTimer.isRunning()) {
            holdTimer.stop();
        }
        lblCountdownTimer.setText("Thời gian giữ chỗ: --:--");
    }

    private void proceedToPayment() {
        if (selectedTrip == null || selectedSeatIds.isEmpty()) return;

        btnPayNow.setEnabled(false);
        CommonUI.runAsync(() -> {
            try {
                // 1. Tạo đơn đặt vé (Booking)
                JsonObject d = new JsonObject();
                d.addProperty("tripId", selectedTrip.getTripId());
                JsonArray arr = new JsonArray();
                for (Long id : selectedSeatIds) arr.add(id);
                d.add("seatIds", arr);

                Request req = new Request(null, ProtocolConstants.ACTION_BOOKING_CREATE, UserSession.getToken(), d);
                Response res = client.sendRequest(req);
                if (res.isSuccess() && res.getData() != null) {
                    return gson.fromJson(res.getData(), BookingDTO.class);
                } else {
                    throw new Exception(res.getMessage());
                }
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        }, booking -> {
            btnPayNow.setEnabled(true);
            showVNPaySandboxDialog(booking);
        }, ex -> {
            btnPayNow.setEnabled(true);
            CommonUI.showError(this, "Lỗi tạo vé: " + ex.getMessage());
        });
    }

    private void showVNPaySandboxDialog(BookingDTO booking) {
        JDialog dialog = new JDialog(this, "Cổng Thanh Toán Trực Tuyến VNPay Sandbox", true);
        dialog.setSize(480, 520);
        dialog.setLocationRelativeTo(this);
        dialog.setLayout(new BorderLayout());

        JPanel card = CommonUI.createCardPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JLabel vnpayLogo = new JLabel("💳 VNPAY SANDBOX", SwingConstants.CENTER);
        vnpayLogo.setFont(new Font("Segoe UI", Font.BOLD, 22));
        vnpayLogo.setForeground(new Color(0, 86, 179));
        vnpayLogo.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel info = new JLabel("<html><center>Mã đơn hàng: <b>" + booking.getBookingCode() + "</b><br/>" +
                "Số tiền thanh toán: <span style='color: #c62828; font-size: 16px; font-weight: bold;'>" + CommonUI.formatVND(booking.getTotalAmount()) + "</span><br/>" +
                "Chuyến: " + selectedTrip.getDeparture() + " ➔ " + selectedTrip.getDestination() + "<br/>" +
                "Vị trí ghế: " + String.join(", ", selectedSeatNumbers) + "</center></html>");
        info.setFont(CommonUI.FONT_REGULAR);
        info.setAlignmentX(Component.CENTER_ALIGNMENT);

        // QR simulation
        JLabel qrBox = new JLabel("<html><center><div style='padding: 30px; background: #EEE; border: 1px dashed #999;'>" +
                "[ 📷 QUÉT MÃ QR QUA APP NGÂN HÀNG ]<br/>" +
                "<small>VNPAY-QR Payment Simulation</small></div></center></html>", SwingConstants.CENTER);
        qrBox.setAlignmentX(Component.CENTER_ALIGNMENT);

        card.add(vnpayLogo);
        card.add(Box.createVerticalStrut(14));
        card.add(info);
        card.add(Box.createVerticalStrut(16));
        card.add(qrBox);
        card.add(Box.createVerticalStrut(20));

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 0));
        btnPanel.setOpaque(false);

        JButton btnConfirmPay = CommonUI.createSuccessButton("  ✓ Xác Nhận Thanh Toán Thành Công  ");
        JButton btnCancelPay = CommonUI.createOutlineButton("Hủy Giao Dịch", CommonUI.DANGER);

        btnConfirmPay.addActionListener(e -> {
            btnConfirmPay.setEnabled(false);
            CommonUI.runAsync(() -> {
                try {
                    JsonObject d = new JsonObject();
                    d.addProperty("bookingId", booking.getBookingId());
                    d.addProperty("confirmNow", true);

                    Request req = new Request(null, ProtocolConstants.ACTION_PAYMENT_CREATE, UserSession.getToken(), d);
                    return client.sendRequest(req);
                } catch (Exception ex) {
                    return Response.error(null, 500, ex.getMessage());
                }
            }, res -> {
                dialog.dispose();
                stopCountdownTimer();
                selectedSeatIds.clear();
                selectedSeatNumbers.clear();
                updateSelectedSeatsDisplay();

                CommonUI.showSuccess(this, "Thanh toán thành công! Vé đã được xác nhận vào mục 'Vé Của Tôi'.");
                loadMyBookings();
                searchTrips();
                if (selectedTrip != null) loadSeatMap(selectedTrip.getTripId());
            }, null);
        });

        btnCancelPay.addActionListener(e -> dialog.dispose());

        btnPanel.add(btnConfirmPay);
        btnPanel.add(btnCancelPay);
        card.add(btnPanel);

        dialog.add(card, BorderLayout.CENTER);
        dialog.setVisible(true);
    }

    private void loadMyBookings() {
        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_BOOKING_HISTORY, UserSession.getToken(), null);
                return client.sendRequest(req);
            } catch (Exception e) {
                return null;
            }
        }, res -> {
            if (res != null && res.isSuccess() && res.getData() != null) {
                java.lang.reflect.Type listType = new TypeToken<List<BookingDTO>>(){}.getType();
                List<BookingDTO> list = gson.fromJson(res.getData(), listType);
                myBookings = list != null ? list : new ArrayList<>();

                myBookingsModel.setRowCount(0);
                for (BookingDTO b : myBookings) {
                    myBookingsModel.addRow(new Object[]{
                            b.getBookingCode(),
                            b.getDeparture() + " ➔ " + b.getDestination(),
                            b.getDepartureTime(),
                            b.getPlateNumber(),
                            b.getDriverName() != null ? b.getDriverName() : "Chưa có",
                            b.getDriverPhone() != null ? b.getDriverPhone() : "",
                            b.getSeats(),
                            CommonUI.formatVND(b.getTotalAmount()),
                            b.getStatus(),
                            b.getPaymentStatus() != null ? b.getPaymentStatus() : "UNPAID",
                            b.getBookedAt()
                    });
                }
            }
        }, null);
    }

    private void cancelBooking() {
        int row = myBookingsTable.getSelectedRow();
        if (row < 0) {
            CommonUI.showError(this, "Vui lòng chọn 1 đơn vé cần hủy!");
            return;
        }

        BookingDTO b = myBookings.get(row);
        int confirm = JOptionPane.showConfirmDialog(this, "Bạn có chắc chắn muốn hủy vé " + b.getBookingCode() + " không?", "Xác nhận hủy vé", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;

        CommonUI.runAsync(() -> {
            try {
                JsonObject d = new JsonObject();
                d.addProperty("bookingId", b.getBookingId());
                Request req = new Request(null, ProtocolConstants.ACTION_BOOKING_CANCEL, UserSession.getToken(), d);
                return client.sendRequest(req);
            } catch (Exception e) {
                return Response.error(null, 500, e.getMessage());
            }
        }, res -> {
            if (res.isSuccess()) {
                CommonUI.showSuccess(this, "Hủy vé thành công! Ghế đã được hoàn lại hệ thống.");
                loadMyBookings();
                searchTrips();
            } else {
                CommonUI.showError(this, "Lỗi: " + res.getMessage());
            }
        }, null);
    }

    private void callDriverForBooking() {
        int row = myBookingsTable.getSelectedRow();
        if (row < 0) {
            CommonUI.showError(this, "Vui lòng chọn chuyến vé đã đặt để gọi tài xế!");
            return;
        }
        BookingDTO b = myBookings.get(row);
        String dName = b.getDriverName() != null ? b.getDriverName() : "Tài xế";
        // Gọi tới tài xế phân công
        String driverUser = "taixe1"; // default demo mapping
        CallManager.getInstance().initiateCall(driverUser, dName, "DRIVER");
        CallDialog dlg = new CallDialog(this);
        dlg.setVisible(true);
    }

    private void chatWithDriverForBooking() {
        int row = myBookingsTable.getSelectedRow();
        if (row < 0) {
            CommonUI.showError(this, "Vui lòng chọn chuyến vé đã đặt để chat!");
            return;
        }
        BookingDTO b = myBookings.get(row);
        chatPanel.setConversation(null, null, null, null, b.getTripId());
        // Switch to Chat tab
        Container parent = chatPanel.getParent();
        while (parent != null && !(parent instanceof JTabbedPane)) {
            parent = parent.getParent();
        }
        if (parent instanceof JTabbedPane) {
            ((JTabbedPane) parent).setSelectedComponent(chatPanel.getParent());
        }
    }

    private void callHotline() {
        CallManager.getInstance().initiateCall("admin", "Tổng Đài CSKH (Admin)", "ADMIN");
        CallDialog dlg = new CallDialog(this);
        dlg.setVisible(true);
    }

    private void logout() {
        stopCountdownTimer();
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
