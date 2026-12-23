package com.bus.server.service;

import com.bus.common.dto.UserDTO;
import com.bus.common.enums.Role;
import com.bus.common.security.BCrypt;
import com.bus.server.network.SessionManager;
import com.bus.server.repository.UserRepository;

public class AuthService {
    private final UserRepository userRepository = new UserRepository();

    public UserDTO login(String username, String password) {
        UserDTO user = userRepository.findByUsername(username);
        if (user == null) return null;
        if ("LOCKED".equalsIgnoreCase(user.getStatus())) {
            throw new IllegalStateException("Tài khoản đã bị khóa!");
        }

        String hash = userRepository.getPasswordHash(username);
        if (BCrypt.checkpw(password, hash)) {
            String token = SessionManager.createSession(user);
            user.setToken(token);
            return user;
        }
        return null;
    }

    public UserDTO register(String username, String password, String email, String phone, Role role, String fullName) {
        if (userRepository.findByUsername(username) != null) {
            throw new IllegalArgumentException("Tên đăng nhập đã tồn tại!");
        }
        String hash = BCrypt.hashpw(password, BCrypt.gensalt());
        long userId = userRepository.register(username, hash, email, phone, role, fullName);
        if (userId > 0) {
            return userRepository.findById(userId);
        }
        return null;
    }

    public boolean changePassword(long userId, String oldPassword, String newPassword) {
        UserDTO user = userRepository.findById(userId);
        if (user == null) return false;
        String hash = userRepository.getPasswordHash(user.getUsername());
        if (!BCrypt.checkpw(oldPassword, hash)) {
            throw new IllegalArgumentException("Mật khẩu cũ không chính xác!");
        }
        String newHash = BCrypt.hashpw(newPassword, BCrypt.gensalt());
        return userRepository.updatePassword(userId, newHash);
    }
}
