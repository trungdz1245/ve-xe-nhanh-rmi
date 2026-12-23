package com.bus.client.ui;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class CommonUI {
    // Bảng màu Vé xe nhanh (Ocean Teal-Navy + Emerald Teal + Sunset Amber)
    public static final Color PRIMARY = new Color(13, 148, 136);       // Emerald Teal chủ đạo
    public static final Color PRIMARY_DARK = new Color(12, 45, 72);    // Deep Ocean Navy
    public static final Color PRIMARY_LIGHT = new Color(240, 253, 250);// Teal rất nhạt
    public static final Color ACCENT = new Color(234, 88, 12);         // Sunset Amber
    public static final Color SUCCESS = new Color(5, 150, 105);        // Emerald
    public static final Color SUCCESS_BG = new Color(209, 250, 229);   // Emerald nhạt
    public static final Color WARNING = new Color(217, 119, 6);        // Amber
    public static final Color WARNING_BG = new Color(254, 243, 199);   // Amber nhạt
    public static final Color DANGER = new Color(225, 29, 72);         // Rose Red
    public static final Color DANGER_BG = new Color(255, 228, 230);    // Rose nhạt
    public static final Color BG_LIGHT = new Color(241, 245, 247);     // Warm Mist
    public static final Color CARD_BG = Color.WHITE;                   // Nền thẻ card
    public static final Color BORDER_COLOR = new Color(216, 226, 233); // Border dịu mắt
    public static final Color TEXT_PRIMARY = new Color(15, 33, 55);    // Deep Slate Ink
    public static final Color TEXT_MUTED = new Color(92, 114, 135);    // Cool Slate Muted

    // Màu trạng thái ghế xe
    public static final Color SEAT_AVAILABLE = new Color(13, 148, 136);// Ghế trống (Teal)
    public static final Color SEAT_HELD = new Color(245, 158, 11);     // Đang giữ chỗ (Amber)
    public static final Color SEAT_BOOKED = new Color(148, 163, 184);  // Đã bán (Slate)
    public static final Color SEAT_SELECTED = new Color(234, 88, 12);  // Đang chọn (Sunset Amber)

    // Typography chuẩn
    public static final Font FONT_HEADER = new Font("Segoe UI", Font.BOLD, 20);
    public static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 16);
    public static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.BOLD, 14);
    public static final Font FONT_REGULAR = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 11);
    public static final Font FONT_SMALL_BOLD = new Font("Segoe UI", Font.BOLD, 11);

    private static final DecimalFormat VND_FORMAT;
    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(new Locale("vi", "VN"));
        symbols.setGroupingSeparator('.');
        symbols.setDecimalSeparator(',');
        VND_FORMAT = new DecimalFormat("#,##0 ₫", symbols);
    }

    public static String formatVND(BigDecimal amount) {
        if (amount == null) return "0 ₫";
        return VND_FORMAT.format(amount);
    }

    public static String formatVND(double amount) {
        return VND_FORMAT.format(amount);
    }

    // Helper tạo nút phẳng hiện đại có hiệu ứng hover
    public static JButton createButton(String text, Color bg, Color fg, Font font) {
        JButton btn = new JButton(text);
        btn.setFont(font != null ? font : FONT_BOLD);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btn.setOpaque(true);
        btn.setMargin(new Insets(8, 16, 8, 16));

        // Hover effect
        btn.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (btn.isEnabled()) {
                    btn.setBackground(darken(bg, 0.1f));
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (btn.isEnabled()) {
                    btn.setBackground(bg);
                }
            }
        });

        return btn;
    }

    public static JButton createPrimaryButton(String text) {
        return createButton(text, PRIMARY, Color.WHITE, FONT_BOLD);
    }

    public static JButton createSuccessButton(String text) {
        return createButton(text, SUCCESS, Color.WHITE, FONT_BOLD);
    }

    public static JButton createDangerButton(String text) {
        return createButton(text, DANGER, Color.WHITE, FONT_BOLD);
    }

    public static JButton createOutlineButton(String text, Color color) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD);
        btn.setBackground(CARD_BG);
        btn.setForeground(color);
        btn.setFocusPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(color, 1),
                new EmptyBorder(7, 15, 7, 15)
        ));
        btn.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                btn.setBackground(color);
                btn.setForeground(Color.WHITE);
            }
            @Override
            public void mouseExited(MouseEvent e) {
                btn.setBackground(CARD_BG);
                btn.setForeground(color);
            }
        });
        return btn;
    }

    public static JPanel createCardPanel() {
        JPanel card = new JPanel();
        card.setBackground(CARD_BG);
        card.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(BORDER_COLOR, 1),
                new EmptyBorder(16, 16, 16, 16)
        ));
        return card;
    }

    public static JPanel createCardPanel(String title) {
        JPanel card = createCardPanel();
        card.setLayout(new BorderLayout());
        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(FONT_SUBTITLE);
        titleLbl.setForeground(TEXT_PRIMARY);
        titleLbl.setBorder(new EmptyBorder(0, 0, 12, 0));
        card.add(titleLbl, BorderLayout.NORTH);
        return card;
    }

    public static JLabel createBadge(String text, Color bg, Color fg) {
        JLabel badge = new JLabel(text, SwingConstants.CENTER);
        badge.setFont(FONT_SMALL_BOLD);
        badge.setBackground(bg);
        badge.setForeground(fg);
        badge.setOpaque(true);
        badge.setBorder(new EmptyBorder(4, 8, 4, 8));
        return badge;
    }

    public static void styleTable(JTable table) {
        table.setRowHeight(32);
        table.setFont(FONT_REGULAR);
        table.setSelectionBackground(PRIMARY_LIGHT);
        table.setSelectionForeground(PRIMARY_DARK);
        table.setGridColor(BORDER_COLOR);
        table.setShowGrid(true);
        table.setFillsViewportHeight(true);

        JTableHeader header = table.getTableHeader();
        header.setFont(FONT_BOLD);
        header.setBackground(new Color(238, 242, 246));
        header.setForeground(TEXT_PRIMARY);
        header.setPreferredSize(new Dimension(0, 36));
        header.setReorderingAllowed(false);

        // Canh giữa mặc định hoặc render xen kẽ màu dòng
        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(SwingConstants.CENTER);

        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(new DefaultTableCellRenderer() {
                @Override
                public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected, boolean hasFocus, int row, int col) {
                    Component c = super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, col);
                    if (!isSelected) {
                        c.setBackground(row % 2 == 0 ? Color.WHITE : new Color(248, 250, 252));
                    }
                    setBorder(new EmptyBorder(0, 8, 0, 8));
                    return c;
                }
            });
        }
    }

    public static Color darken(Color color, float fraction) {
        int red = Math.max(0, Math.round(color.getRed() * (1 - fraction)));
        int green = Math.max(0, Math.round(color.getGreen() * (1 - fraction)));
        int blue = Math.max(0, Math.round(color.getBlue() * (1 - fraction)));
        return new Color(red, green, blue);
    }

    public static void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Lỗi", JOptionPane.ERROR_MESSAGE);
    }

    public static void showSuccess(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Thành công", JOptionPane.INFORMATION_MESSAGE);
    }

    public static void showInfo(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Thông báo", JOptionPane.INFORMATION_MESSAGE);
    }

    // Chạy tác vụ nền tránh đơ Swing UI
    public static <T> void runAsync(Supplier<T> backgroundTask, Consumer<T> onSuccess, Consumer<Exception> onError) {
        SwingWorker<T, Void> worker = new SwingWorker<>() {
            @Override
            protected T doInBackground() throws Exception {
                return backgroundTask.get();
            }

            @Override
            protected void done() {
                try {
                    T result = get();
                    if (onSuccess != null) onSuccess.accept(result);
                } catch (Exception ex) {
                    if (onError != null) onError.accept(ex);
                    else ex.printStackTrace();
                }
            }
        };
        worker.execute();
    }

    public static void runAsync(Runnable backgroundTask) {
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                backgroundTask.run();
                return null;
            }
        }.execute();
    }
}
