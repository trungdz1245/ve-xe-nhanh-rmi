package com.bus.server.network;

import com.bus.common.dto.UserDTO;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quản lý phiên làm việc (Session) của người dùng ở Server.
 * Server xác thực quyền trực tiếp từ Session token, không tin dữ liệu do Client tự khai báo.
 */
public class SessionManager {
    private static final Map<String, UserSessionInfo> sessions = new ConcurrentHashMap<>();

    public static class UserSessionInfo {
        private final UserDTO user;
        private final long createdAt;
        private volatile long lastAccessTime;

        public UserSessionInfo(UserDTO user) {
            this.user = user;
            this.createdAt = System.currentTimeMillis();
            this.lastAccessTime = System.currentTimeMillis();
        }

        public UserDTO getUser() { return user; }
        public long getCreatedAt() { return createdAt; }
        public long getLastAccessTime() { return lastAccessTime; }
        public void updateAccessTime() { this.lastAccessTime = System.currentTimeMillis(); }
    }

    public static String createSession(UserDTO user) {
        String token = UUID.randomUUID().toString();
        user.setToken(token);
        sessions.put(token, new UserSessionInfo(user));
        return token;
    }

    public static UserDTO getUser(String token) {
        if (token == null) return null;
        UserSessionInfo info = sessions.get(token);
        if (info != null) {
            info.updateAccessTime();
            return info.getUser();
        }
        return null;
    }

    public static void removeSession(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    public static boolean isValid(String token) {
        return token != null && sessions.containsKey(token);
    }
}
