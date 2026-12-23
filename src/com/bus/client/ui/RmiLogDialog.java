package com.bus.client.ui;

import com.bus.common.rmi.RmiActivityLog;
import com.bus.common.rmi.RmiClientGateway;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Map;

/**
 * Hộp thoại hiển thị realtime Nhật ký thao tác Client ⇄ Java RMI ⇄ Server
 * ngay trên ứng dụng Desktop Swing ClientMain (không hiển thị mật khẩu hay SQL).
 */
public class RmiLogDialog extends JDialog {
    private final DefaultTableModel model;
    private final JLabel lblStatus;
    private final JToggleButton btnPause;
    private final Timer pollTimer;
    private long lastId = 0;

    public RmiLogDialog(Window owner) {
        super(owner, "Nhật ký thao tác Client ⇄ Java RMI ⇄ Server", ModalityType.MODELESS);
        setSize(860, 460);
        setLocationRelativeTo(owner);
        setLayout(new BorderLayout(0, 10));
        getContentPane().setBackground(CommonUI.BG_LIGHT);

        // Header
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(new Color(7, 32, 52));
        header.setBorder(new EmptyBorder(12, 16, 12, 16));

        JLabel title = new JLabel("📋 Nhật ký thao tác Client ⇄ Java RMI ⇄ Server");
        title.setFont(new Font("Segoe UI", Font.BOLD, 15));
        title.setForeground(Color.WHITE);

        lblStatus = new JLabel("Đang kết nối: " + RmiClientGateway.getTargetUrl());
        lblStatus.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblStatus.setForeground(new Color(167, 243, 208));

        JPanel titleBox = new JPanel();
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));
        titleBox.setOpaque(false);
        titleBox.add(title);
        titleBox.add(Box.createVerticalStrut(2));
        titleBox.add(lblStatus);
        header.add(titleBox, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        btnPause = new JToggleButton("⏸ Tạm dừng");
        btnPause.setFocusPainted(false);
        btnPause.setBackground(new Color(15, 118, 110));
        btnPause.setForeground(Color.WHITE);
        btnPause.setFont(CommonUI.FONT_BOLD);
        btnPause.setBorderPainted(false);
        btnPause.setOpaque(true);
        btnPause.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnPause.setMargin(new Insets(8, 14, 8, 14));
        btnPause.addActionListener(e -> {
            btnPause.setText(btnPause.isSelected() ? "▶ Tiếp tục" : "⏸ Tạm dừng");
            btnPause.setBackground(btnPause.isSelected() ? new Color(217, 119, 6) : new Color(15, 118, 110));
        });

        JButton btnClear = CommonUI.createButton("🗑 Xóa log", new Color(185, 28, 28), Color.WHITE, CommonUI.FONT_BOLD);
        btnClear.addActionListener(e -> clearLogs());

        btns.add(btnPause);
        btns.add(btnClear);
        header.add(btns, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        // Table
        String[] cols = {"Giờ", "Nguồn (Client IP)", "Hàm Java RMI", "Nội dung Server xử lý", "Độ trễ", "Trạng thái"};
        model = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        JTable table = new JTable(model);
        table.setRowHeight(26);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.getColumnModel().getColumn(0).setPreferredWidth(72);
        table.getColumnModel().getColumn(1).setPreferredWidth(118);
        table.getColumnModel().getColumn(2).setPreferredWidth(145);
        table.getColumnModel().getColumn(3).setPreferredWidth(365);
        table.getColumnModel().getColumn(4).setPreferredWidth(68);
        table.getColumnModel().getColumn(5).setPreferredWidth(74);

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(new EmptyBorder(0, 12, 12, 12));
        add(scroll, BorderLayout.CENTER);

        // Poll server logs every 2s via real Java RMI
        pollTimer = new Timer(2000, e -> {
            if (!btnPause.isSelected()) fetchLogs();
        });
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                pollTimer.stop();
            }
        });

        fetchLogs();
        pollTimer.start();
    }

    private void fetchLogs() {
        final long after = lastId;
        final String targetUrl = RmiClientGateway.getTargetUrl();
        CommonUI.runAsync(() -> {
            try {
                return RmiClientGateway.invoke(rmi -> rmi.getRecentActivityLogs(after));
            } catch (Exception ex) {
                return null;
            }
        }, list -> {
            if (list == null) {
                lblStatus.setText("Chưa kết nối tới " + targetUrl + " (kiểm tra ServerMain đã bật chưa)");
                lblStatus.setForeground(new Color(253, 164, 175));
                return;
            }
            lblStatus.setText("🟢 Đang theo dõi trực tiếp: " + targetUrl);
            lblStatus.setForeground(new Color(167, 243, 208));
            appendLogs(list);
        }, ex -> {});
    }

    private void appendLogs(List<Map<String, Object>> list) {
        for (Map<String, Object> e : list) {
            long id = e.get("id") instanceof Number ? ((Number) e.get("id")).longValue() : 0;
            if (id > lastId) lastId = id;
            model.insertRow(0, new Object[]{
                    String.valueOf(e.getOrDefault("time", "")),
                    String.valueOf(e.getOrDefault("source", "")),
                    String.valueOf(e.getOrDefault("action", "")) + "()",
                    String.valueOf(e.getOrDefault("summary", "")),
                    e.getOrDefault("durationMs", 0) + " ms",
                    "ERROR".equals(e.get("status")) ? "LỖI" : "OK"
            });
        }
        while (model.getRowCount() > 150) {
            model.removeRow(model.getRowCount() - 1);
        }
    }

    private void clearLogs() {
        RmiActivityLog.client().clear();
        model.setRowCount(0);
        lastId = 0;
        CommonUI.runAsync(() -> {
            try {
                RmiClientGateway.invoke(rmi -> {
                    rmi.clearActivityLogs();
                    return Boolean.TRUE;
                });
            } catch (Exception ignored) {}
            return Boolean.TRUE;
        }, ok -> fetchLogs(), ex -> {});
    }
}
