package com.bus.server.repository;

import com.bus.common.dto.NotificationDTO;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.rmi.sync.RmiSyncClient;
import com.bus.server.rmi.sync.SyncContext;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class NotificationRepository {

    public long createNotification(long userId, String title, String content) {
        String cleanTitle = title != null ? title.trim() : "";
        String cleanContent = content != null ? content.trim() : "";
        if (cleanTitle.isEmpty() || cleanContent.isEmpty()) {
            return 0;
        }
        String now = SyncContext.nowStr();
        String sql = "INSERT INTO notifications (user_id, title, content, is_read, created_at) VALUES (?, ?, ?, 0, ?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.setString(2, cleanTitle);
            ps.setString(3, cleanContent);
            ps.setString(4, now);
            ps.executeUpdate();
            try (ResultSet gk = ps.getGeneratedKeys()) {
                if (gk.next()) {
                    long id = gk.getLong(1);
                    NotificationDTO dto = new NotificationDTO();
                    dto.setNotificationId(id);
                    dto.setUserId(userId);
                    dto.setTitle(cleanTitle);
                    dto.setContent(cleanContent);
                    dto.setRead(false);
                    dto.setCreatedAt(now);
                    RmiSyncClient.pushAdd("NOTIFICATION", dto);
                    return id;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public List<NotificationDTO> findByUserId(long userId) {
        List<NotificationDTO> list = new ArrayList<>();
        String sql = "SELECT * FROM notifications WHERE user_id = ? OR user_id = 0 ORDER BY notification_id DESC LIMIT 50";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    NotificationDTO n = new NotificationDTO();
                    n.setNotificationId(rs.getLong("notification_id"));
                    n.setUserId(rs.getLong("user_id"));
                    n.setTitle(rs.getString("title"));
                    n.setContent(rs.getString("content"));
                    n.setRead(rs.getBoolean("is_read"));
                    n.setCreatedAt(rs.getString("created_at"));
                    list.add(n);
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public boolean markAsRead(long notificationId) {
        String sql = "UPDATE notifications SET is_read = 1 WHERE notification_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, notificationId);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                RmiSyncClient.pushUpdate("NOTIFICATION_READ", notificationId);
            }
            return ok;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }
}
