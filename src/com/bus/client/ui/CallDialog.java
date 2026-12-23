package com.bus.client.ui;

import com.bus.client.network.CallManager;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class CallDialog extends JDialog {
    private final CallManager callManager;
    private JLabel statusLabel;
    private JLabel nameLabel;
    private JLabel roleLabel;
    private JLabel timerLabel;
    private JPanel buttonPanel;
    private JButton btnAccept;
    private JButton btnReject;
    private JButton btnHangup;
    private JButton btnMute;
    private WaveVisualizer wavePanel;

    private Timer durationTimer;
    private int secondsElapsed = 0;
    private boolean isMuted = false;
    private java.util.function.Consumer<CallManager.CallState> stateListener;

    public CallDialog(Frame owner) {
        super(owner, "Cuộc gọi thoại - Voice Call", false);
        this.callManager = CallManager.getInstance();

        initUI();
        registerCallStateListener();
        updateUIForState(callManager.getState());
    }

    private void initUI() {
        setSize(380, 420);
        setLocationRelativeTo(getOwner());
        setResizable(false);
        getContentPane().setBackground(Color.WHITE);
        setLayout(new BorderLayout());

        // Header info
        JPanel infoPanel = new JPanel();
        infoPanel.setLayout(new BoxLayout(infoPanel, BoxLayout.Y_AXIS));
        infoPanel.setBackground(Color.WHITE);
        infoPanel.setBorder(new EmptyBorder(30, 20, 10, 20));

        JLabel iconLabel = new JLabel("🎙️", SwingConstants.CENTER);
        iconLabel.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 48));
        iconLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        nameLabel = new JLabel("Người dùng", SwingConstants.CENTER);
        nameLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        nameLabel.setForeground(CommonUI.TEXT_PRIMARY);
        nameLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        roleLabel = new JLabel("Vai trò", SwingConstants.CENTER);
        roleLabel.setFont(CommonUI.FONT_REGULAR);
        roleLabel.setForeground(CommonUI.TEXT_MUTED);
        roleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        statusLabel = new JLabel("Đang kết nối...", SwingConstants.CENTER);
        statusLabel.setFont(CommonUI.FONT_BOLD);
        statusLabel.setForeground(CommonUI.PRIMARY);
        statusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        timerLabel = new JLabel("00:00", SwingConstants.CENTER);
        timerLabel.setFont(new Font("Segoe UI", Font.BOLD, 22));
        timerLabel.setForeground(CommonUI.TEXT_PRIMARY);
        timerLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        timerLabel.setVisible(false);

        infoPanel.add(iconLabel);
        infoPanel.add(Box.createVerticalStrut(12));
        infoPanel.add(nameLabel);
        infoPanel.add(Box.createVerticalStrut(4));
        infoPanel.add(roleLabel);
        infoPanel.add(Box.createVerticalStrut(8));
        infoPanel.add(statusLabel);
        infoPanel.add(Box.createVerticalStrut(10));
        infoPanel.add(timerLabel);

        add(infoPanel, BorderLayout.NORTH);

        // Center: Wave visualizer
        wavePanel = new WaveVisualizer();
        add(wavePanel, BorderLayout.CENTER);

        // Footer buttons
        buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 20));
        buttonPanel.setBackground(Color.WHITE);

        btnAccept = CommonUI.createButton("  Nhấc máy  ", CommonUI.SUCCESS, Color.WHITE, CommonUI.FONT_BOLD);
        btnReject = CommonUI.createButton("  Từ chối  ", CommonUI.DANGER, Color.WHITE, CommonUI.FONT_BOLD);
        btnHangup = CommonUI.createButton("  Kết thúc  ", CommonUI.DANGER, Color.WHITE, CommonUI.FONT_BOLD);
        btnMute = CommonUI.createButton("  Tắt Mic  ", Color.GRAY, Color.WHITE, CommonUI.FONT_BOLD);

        btnAccept.addActionListener(e -> callManager.acceptCall());
        btnReject.addActionListener(e -> callManager.rejectCall());
        btnHangup.addActionListener(e -> callManager.endCall());
        btnMute.addActionListener(e -> toggleMute());

        add(buttonPanel, BorderLayout.SOUTH);

        // Timer
        durationTimer = new Timer(1000, e -> {
            secondsElapsed++;
            int m = secondsElapsed / 60;
            int s = secondsElapsed % 60;
            timerLabel.setText(String.format("%02d:%02d", m, s));
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (callManager.getState() != CallManager.CallState.IDLE) {
                    callManager.endCall();
                }
            }
        });
    }

    private void toggleMute() {
        if (callManager.getAudioEngine() != null) {
            isMuted = !isMuted;
            callManager.getAudioEngine().setMuted(isMuted);
            btnMute.setText(isMuted ? "  Bật Mic  " : "  Tắt Mic  ");
            btnMute.setBackground(isMuted ? CommonUI.WARNING : Color.GRAY);
        }
    }

    private void registerCallStateListener() {
        stateListener = state -> SwingUtilities.invokeLater(() -> updateUIForState(state));
        callManager.addStateChangeListener(stateListener);
    }

    @Override
    public void dispose() {
        if (stateListener != null) {
            callManager.removeStateChangeListener(stateListener);
            stateListener = null;
        }
        durationTimer.stop();
        wavePanel.setActive(false);
        super.dispose();
    }

    public void updateUIForState(CallManager.CallState state) {
        String peerName = callManager.getActivePeerFullname();
        String peerRole = callManager.getActivePeerRole();
        if (peerName != null) nameLabel.setText(peerName);
        if (peerRole != null) roleLabel.setText("Vai trò: " + peerRole);

        buttonPanel.removeAll();

        switch (state) {
            case OUTGOING_RINGING:
                statusLabel.setText("Đang đổ chuông...");
                statusLabel.setForeground(CommonUI.WARNING);
                timerLabel.setVisible(false);
                buttonPanel.add(btnHangup);
                wavePanel.setActive(true);
                setVisible(true);
                break;

            case INCOMING_RINGING:
                statusLabel.setText("Cuộc gọi đến...");
                statusLabel.setForeground(CommonUI.PRIMARY);
                timerLabel.setVisible(false);
                buttonPanel.add(btnAccept);
                buttonPanel.add(btnReject);
                wavePanel.setActive(true);
                setVisible(true);
                break;

            case IN_CALL:
                statusLabel.setText("Đang đàm thoại thoại trực tiếp");
                statusLabel.setForeground(CommonUI.SUCCESS);
                timerLabel.setVisible(true);
                secondsElapsed = 0;
                durationTimer.start();
                buttonPanel.add(btnMute);
                buttonPanel.add(btnHangup);
                wavePanel.setActive(true);
                setVisible(true);
                break;

            case IDLE:
            default:
                durationTimer.stop();
                wavePanel.setActive(false);
                setVisible(false);
                dispose();
                break;
        }

        buttonPanel.revalidate();
        buttonPanel.repaint();
    }

    // Hiệu ứng sóng âm thanh mô phỏng
    private static class WaveVisualizer extends JPanel {
        private boolean active = false;
        private final Timer animTimer;
        private int tick = 0;

        public WaveVisualizer() {
            setPreferredSize(new Dimension(300, 80));
            setBackground(Color.WHITE);
            animTimer = new Timer(60, e -> {
                if (active) {
                    tick++;
                    repaint();
                }
            });
        }

        public void setActive(boolean a) {
            this.active = a;
            if (a) animTimer.start();
            else {
                animTimer.stop();
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (!active) return;

            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(CommonUI.PRIMARY);

            int width = getWidth();
            int height = getHeight();
            int midY = height / 2;
            int bars = 16;
            int barWidth = 6;
            int spacing = (width - (bars * barWidth)) / (bars + 1);

            for (int i = 0; i < bars; i++) {
                int barHeight = (int) (10 + Math.abs(Math.sin((tick * 0.15) + (i * 0.4))) * (height - 24));
                int x = spacing + i * (barWidth + spacing);
                int y = midY - barHeight / 2;
                g2.fillRoundRect(x, y, barWidth, barHeight, 4, 4);
            }
            g2.dispose();
        }
    }
}
