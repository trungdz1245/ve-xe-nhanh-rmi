package com.bus.client.ui;

import com.bus.client.network.SocketClient;
import com.bus.common.enums.Role;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.Request;
import com.bus.common.protocol.Response;
import com.google.gson.JsonObject;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;

public class RegisterFrame extends JFrame {
    private JTextField txtUsername;
    private JPasswordField txtPassword;
    private JPasswordField txtConfirmPassword;
    private JTextField txtFullName;
    private JTextField txtEmail;
    private JTextField txtPhone;
    private JComboBox<Role> cbRole;
    private JButton btnRegister;
    private JButton btnBack;

    private final String serverHost;
    private final int serverPort;

    public RegisterFrame() {
        this(com.bus.common.rmi.RmiClientGateway.getTargetHost(), com.bus.common.rmi.RmiClientGateway.getTargetPort());
    }

    public RegisterFrame(String serverHost, int serverPort) {
        super("Đăng ký tài khoản (Java RMI) — Vé xe nhanh (" + serverHost + ":" + serverPort + ")");
        this.serverHost = (serverHost != null && !serverHost.isBlank()) ? serverHost.trim() : "127.0.0.1";
        this.serverPort = serverPort > 0 ? serverPort : 1099;
        initUI();
    }

    private void initUI() {
        setSize(480, 560);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setResizable(false);
        getContentPane().setBackground(CommonUI.BG_LIGHT);
        setLayout(new BorderLayout());

        JPanel card = CommonUI.createCardPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JLabel titleLbl = new JLabel("TẠO TÀI KHOẢN MỚI", SwingConstants.CENTER);
        titleLbl.setFont(CommonUI.FONT_HEADER);
        titleLbl.setForeground(CommonUI.PRIMARY);
        titleLbl.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(titleLbl);
        card.add(Box.createVerticalStrut(16));

        txtFullName = addField(card, "Họ và tên:");
        txtUsername = addField(card, "Tên đăng nhập:");
        txtPassword = addPasswordField(card, "Mật khẩu:");
        txtConfirmPassword = addPasswordField(card, "Nhập lại mật khẩu:");
        txtEmail = addField(card, "Email:");
        txtPhone = addField(card, "Số điện thoại:");

        JLabel roleLbl = new JLabel("Vai trò đăng ký:");
        roleLbl.setFont(CommonUI.FONT_BOLD);
        roleLbl.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(roleLbl);
        card.add(Box.createVerticalStrut(4));

        cbRole = new JComboBox<>(new Role[]{Role.CUSTOMER, Role.DRIVER});
        cbRole.setFont(CommonUI.FONT_REGULAR);
        cbRole.setMaximumSize(new Dimension(360, 34));
        card.add(cbRole);
        card.add(Box.createVerticalStrut(20));

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 0));
        btnPanel.setOpaque(false);

        btnRegister = CommonUI.createSuccessButton("  Đăng Ký  ");
        btnBack = CommonUI.createOutlineButton("Quay lại", CommonUI.TEXT_MUTED);

        btnRegister.addActionListener(e -> handleRegister());
        btnBack.addActionListener(e -> dispose());

        btnPanel.add(btnRegister);
        btnPanel.add(btnBack);
        card.add(btnPanel);

        JPanel wrapper = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 20));
        wrapper.setOpaque(false);
        wrapper.add(card);
        add(wrapper, BorderLayout.CENTER);
    }

    private JTextField addField(JPanel parent, String label) {
        JLabel lbl = new JLabel(label);
        lbl.setFont(CommonUI.FONT_BOLD);
        lbl.setAlignmentX(Component.CENTER_ALIGNMENT);
        parent.add(lbl);
        parent.add(Box.createVerticalStrut(4));

        JTextField tf = new JTextField();
        tf.setFont(CommonUI.FONT_REGULAR);
        tf.setMaximumSize(new Dimension(360, 32));
        tf.setBorder(new CompoundBorder(
                new LineBorder(CommonUI.BORDER_COLOR, 1),
                new EmptyBorder(4, 8, 4, 8)
        ));
        parent.add(tf);
        parent.add(Box.createVerticalStrut(8));
        return tf;
    }

    private JPasswordField addPasswordField(JPanel parent, String label) {
        JLabel lbl = new JLabel(label);
        lbl.setFont(CommonUI.FONT_BOLD);
        lbl.setAlignmentX(Component.CENTER_ALIGNMENT);
        parent.add(lbl);
        parent.add(Box.createVerticalStrut(4));

        JPasswordField pf = new JPasswordField();
        pf.setFont(CommonUI.FONT_REGULAR);
        pf.setMaximumSize(new Dimension(360, 32));
        pf.setBorder(new CompoundBorder(
                new LineBorder(CommonUI.BORDER_COLOR, 1),
                new EmptyBorder(4, 8, 4, 8)
        ));
        parent.add(pf);
        parent.add(Box.createVerticalStrut(8));
        return pf;
    }

    private void handleRegister() {
        String fullName = txtFullName.getText().trim();
        String username = txtUsername.getText().trim();
        String pass = new String(txtPassword.getPassword()).trim();
        String confirmPass = new String(txtConfirmPassword.getPassword()).trim();
        String email = txtEmail.getText().trim();
        String phone = txtPhone.getText().trim();
        Role role = (Role) cbRole.getSelectedItem();

        if (username.isEmpty() || pass.isEmpty() || fullName.isEmpty()) {
            CommonUI.showError(this, "Vui lòng nhập đầy đủ Họ tên, Tên đăng nhập và Mật khẩu!");
            return;
        }

        if (!pass.equals(confirmPass)) {
            CommonUI.showError(this, "Mật khẩu xác nhận không khớp!");
            return;
        }

        btnRegister.setEnabled(false);
        CommonUI.runAsync(() -> {
            try {
                com.bus.common.rmi.RmiClientGateway.setTarget(serverHost, serverPort);
                com.bus.common.dto.UserDTO u = com.bus.common.rmi.RmiClientGateway.invoke(rmi ->
                        rmi.register(username, pass, email, phone, role != null ? role : Role.CUSTOMER, fullName));
                if (u == null) {
                    throw new RuntimeException("Không thể tạo tài khoản mới (tên đăng nhập có thể đã tồn tại).");
                }
                return u;
            } catch (java.rmi.RemoteException re) {
                throw new RuntimeException(com.bus.common.rmi.RmiClientGateway.unwrap(re).getMessage(), re);
            }
        }, user -> {
            btnRegister.setEnabled(true);
            CommonUI.showSuccess(this, "Đăng ký thành công qua Java RMI! Hãy đăng nhập để sử dụng hệ thống.");
            dispose();
        }, ex -> {
            btnRegister.setEnabled(true);
            Throwable cause = com.bus.common.rmi.RmiClientGateway.unwrap(ex);
            String msg = cause.getMessage();
            if (cause.getCause() != null && cause.getCause().getMessage() != null) {
                msg = cause.getCause().getMessage();
            }
            CommonUI.showError(this, "Đăng ký thất bại (Java RMI): " + msg);
        });
    }
}
