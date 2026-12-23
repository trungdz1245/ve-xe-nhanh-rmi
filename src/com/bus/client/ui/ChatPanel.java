package com.bus.client.ui;

import com.bus.client.network.CallManager;
import com.bus.client.network.SocketClient;
import com.bus.client.session.UserSession;
import com.bus.common.dto.MessageDTO;
import com.bus.common.dto.UserDTO;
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
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class ChatPanel extends JPanel {
    private final SocketClient client;
    private final Gson gson = new Gson();

    private Long currentReceiverId = null;
    private String currentReceiverUsername = null;
    private String currentReceiverName = null;
    private String currentReceiverRole = null;
    private long currentTripId = 0;

    private JLabel recipientTitle;
    private JLabel recipientSubTitle;
    private JButton btnCall;
    private JPanel messagesContainer;
    private JScrollPane scrollPane;
    private JTextField inputField;
    private JButton btnSend;

    public ChatPanel() {
        this.client = SocketClient.getInstance();
        initUI();
        registerChatListener();
    }

    private void initUI() {
        setLayout(new BorderLayout());
        setBackground(Color.WHITE);

        // Header
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setBackground(Color.WHITE);
        headerPanel.setBorder(new CompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, CommonUI.BORDER_COLOR),
                new EmptyBorder(12, 16, 12, 16)
        ));

        JPanel titlePanel = new JPanel();
        titlePanel.setLayout(new BoxLayout(titlePanel, BoxLayout.Y_AXIS));
        titlePanel.setOpaque(false);

        recipientTitle = new JLabel("💬 Phòng Chat Trực Tuyến");
        recipientTitle.setFont(CommonUI.FONT_TITLE);
        recipientTitle.setForeground(CommonUI.TEXT_PRIMARY);

        recipientSubTitle = new JLabel("Chọn đối thoại hoặc người nhận");
        recipientSubTitle.setFont(CommonUI.FONT_SMALL);
        recipientSubTitle.setForeground(CommonUI.TEXT_MUTED);

        titlePanel.add(recipientTitle);
        titlePanel.add(recipientSubTitle);

        btnCall = CommonUI.createSuccessButton("📞 Gọi điện");
        btnCall.setFont(CommonUI.FONT_BOLD);
        btnCall.addActionListener(e -> startCall());
        btnCall.setEnabled(false);

        headerPanel.add(titlePanel, BorderLayout.CENTER);
        headerPanel.add(btnCall, BorderLayout.EAST);
        add(headerPanel, BorderLayout.NORTH);

        // Message body
        messagesContainer = new JPanel();
        messagesContainer.setLayout(new BoxLayout(messagesContainer, BoxLayout.Y_AXIS));
        messagesContainer.setBackground(CommonUI.BG_LIGHT);
        messagesContainer.setBorder(new EmptyBorder(12, 12, 12, 12));

        scrollPane = new JScrollPane(messagesContainer);
        scrollPane.setBorder(null);
        scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);

        // Input bar
        JPanel inputPanel = new JPanel(new BorderLayout(8, 0));
        inputPanel.setBackground(Color.WHITE);
        inputPanel.setBorder(new CompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, CommonUI.BORDER_COLOR),
                new EmptyBorder(10, 12, 10, 12)
        ));

        inputField = new JTextField();
        inputField.setFont(CommonUI.FONT_REGULAR);
        inputField.setBorder(new CompoundBorder(
                new LineBorder(CommonUI.BORDER_COLOR, 1),
                new EmptyBorder(8, 12, 8, 12)
        ));
        inputField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    sendMessage();
                }
            }
        });

        btnSend = CommonUI.createPrimaryButton("Gửi");
        btnSend.addActionListener(e -> sendMessage());

        inputPanel.add(inputField, BorderLayout.CENTER);
        inputPanel.add(btnSend, BorderLayout.EAST);
        add(inputPanel, BorderLayout.SOUTH);
    }

    public void setConversation(Long receiverId, String username, String fullName, String role, long tripId) {
        this.currentReceiverId = receiverId;
        this.currentReceiverUsername = username;
        this.currentReceiverName = fullName;
        this.currentReceiverRole = role;
        this.currentTripId = tripId;

        if (tripId > 0) {
            recipientTitle.setText("🚌 Nhóm Chuyến xe #" + tripId);
            recipientSubTitle.setText("Kênh trao đổi chung giữa tài xế và hành khách chuyến #" + tripId);
            btnCall.setEnabled(false);
        } else if (username != null) {
            recipientTitle.setText("💬 " + (fullName != null ? fullName : username));
            recipientSubTitle.setText("Vai trò: " + (role != null ? role : "Người dùng") + " • Trực tuyến");
            btnCall.setEnabled(true);
        } else {
            recipientTitle.setText("💬 Phòng Chat Trực Tuyến");
            recipientSubTitle.setText("Chọn người nhận để bắt đầu trò chuyện");
            btnCall.setEnabled(false);
        }

        loadHistory();
    }

    private void startCall() {
        if (currentReceiverUsername == null) return;
        CallManager.getInstance().initiateCall(currentReceiverUsername, currentReceiverName, currentReceiverRole);
        Window win = SwingUtilities.getWindowAncestor(this);
        CallDialog dialog = new CallDialog(win instanceof Frame ? (Frame) win : null);
        dialog.setVisible(true);
    }

    public void loadHistory() {
        messagesContainer.removeAll();
        messagesContainer.revalidate();
        messagesContainer.repaint();

        CommonUI.runAsync(() -> {
            try {
                JsonObject data = new JsonObject();
                if (currentReceiverId != null) data.addProperty("receiverId", currentReceiverId);
                if (currentTripId > 0) data.addProperty("tripId", currentTripId);
                data.addProperty("limit", 60);

                Request req = new Request(null, ProtocolConstants.ACTION_CHAT_HISTORY, UserSession.getToken(), data);
                Response res = client.sendRequest(req);
                if (res.isSuccess() && res.getData() != null) {
                    java.lang.reflect.Type listType = new TypeToken<List<MessageDTO>>(){}.getType();
                    List<MessageDTO> list = gson.fromJson(res.getData(), listType);
                    return list != null ? list : new ArrayList<MessageDTO>();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            return new ArrayList<MessageDTO>();
        }, messages -> {
            for (MessageDTO msg : messages) {
                appendMessageBubble(msg);
            }
            scrollToBottom();
        }, null);
    }

    private void sendMessage() {
        String content = inputField.getText().trim();
        if (content.isEmpty()) return;

        UserDTO me = UserSession.getUser();
        if (me == null) return;

        JsonObject data = new JsonObject();
        if (currentReceiverId != null) data.addProperty("receiverId", currentReceiverId);
        if (currentTripId > 0) data.addProperty("tripId", currentTripId);
        data.addProperty("content", content);

        inputField.setText("");

        CommonUI.runAsync(() -> {
            try {
                Request req = new Request(null, ProtocolConstants.ACTION_CHAT_SEND, UserSession.getToken(), data);
                Response res = client.sendRequest(req);
                if (res.isSuccess() && res.getData() != null) {
                    return gson.fromJson(res.getData(), MessageDTO.class);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            return null;
        }, msg -> {
            if (msg != null) {
                appendMessageBubble(msg);
                scrollToBottom();
            }
        }, null);
    }

    private void appendMessageBubble(MessageDTO msg) {
        UserDTO me = UserSession.getUser();
        boolean isMe = me != null && msg.getSenderId() == me.getUserId();

        JPanel bubbleRow = new JPanel(new FlowLayout(isMe ? FlowLayout.RIGHT : FlowLayout.LEFT, 0, 4));
        bubbleRow.setOpaque(false);
        bubbleRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 120));

        JPanel bubble = new JPanel();
        bubble.setLayout(new BoxLayout(bubble, BoxLayout.Y_AXIS));
        bubble.setBackground(isMe ? CommonUI.PRIMARY : Color.WHITE);
        bubble.setBorder(new CompoundBorder(
                new LineBorder(isMe ? CommonUI.PRIMARY_DARK : CommonUI.BORDER_COLOR, 1),
                new EmptyBorder(8, 12, 8, 12)
        ));

        if (!isMe) {
            String senderInfo = (msg.getSenderName() != null ? msg.getSenderName() : msg.getSenderUsername())
                    + (msg.getSenderRole() != null ? " (" + msg.getSenderRole() + ")" : "");
            JLabel senderLbl = new JLabel(senderInfo);
            senderLbl.setFont(CommonUI.FONT_SMALL_BOLD);
            senderLbl.setForeground(CommonUI.ACCENT);
            bubble.add(senderLbl);
            bubble.add(Box.createVerticalStrut(2));
        }

        JLabel contentLbl = new JLabel("<html><p style='width: 240px;'>" + escapeHtml(msg.getContent()) + "</p></html>");
        contentLbl.setFont(CommonUI.FONT_REGULAR);
        contentLbl.setForeground(isMe ? Color.WHITE : CommonUI.TEXT_PRIMARY);
        bubble.add(contentLbl);

        if (msg.getSentAt() != null) {
            JLabel timeLbl = new JLabel(msg.getSentAt());
            timeLbl.setFont(CommonUI.FONT_SMALL);
            timeLbl.setForeground(isMe ? new Color(220, 235, 252) : CommonUI.TEXT_MUTED);
            bubble.add(Box.createVerticalStrut(2));
            bubble.add(timeLbl);
        }

        bubbleRow.add(bubble);
        messagesContainer.add(bubbleRow);
        messagesContainer.revalidate();
        messagesContainer.repaint();
    }

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            JScrollBar vertical = scrollPane.getVerticalScrollBar();
            vertical.setValue(vertical.getMaximum());
        });
    }

    private void registerChatListener() {
        client.addEventListener(ProtocolConstants.EVENT_CHAT_MESSAGE, ev -> {
            if (ev.getData() != null) {
                try {
                    MessageDTO msg = gson.fromJson(ev.getData(), MessageDTO.class);
                    SwingUtilities.invokeLater(() -> {
                        boolean matchDirect = (currentReceiverId != null && (msg.getSenderId() == currentReceiverId || msg.getReceiverId() != null && msg.getReceiverId().equals(currentReceiverId)));
                        boolean matchTrip = (currentTripId > 0 && msg.getTripId() == currentTripId);
                        if (matchDirect || matchTrip) {
                            appendMessageBubble(msg);
                            scrollToBottom();
                        }
                    });
                } catch (Exception ex) {
                    ex.printStackTrace();
                }
            }
        });
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
