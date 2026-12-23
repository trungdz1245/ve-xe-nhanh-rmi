package com.bus.server.repository;

import com.bus.common.dto.MessageDTO;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.rmi.sync.RmiSyncClient;
import com.bus.server.rmi.sync.SyncContext;

import java.sql.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MessageRepository {

    public long saveMessage(MessageDTO msg) {
        String sql = "INSERT INTO messages (sender_id, receiver_id, trip_id, content, sent_at, status) VALUES (?, ?, ?, ?, NOW(), 'SENT')";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, msg.getSenderId());
            if (msg.getReceiverId() != null && msg.getReceiverId() > 0) ps.setLong(2, msg.getReceiverId());
            else ps.setNull(2, Types.BIGINT);
            ps.setLong(3, msg.getTripId());
            ps.setString(4, msg.getContent());
            ps.executeUpdate();
            try (ResultSet gk = ps.getGeneratedKeys()) {
                if (gk.next()) {
                    long id = gk.getLong(1);
                    msg.setMessageId(id);
                    if (msg.getSentAt() == null) msg.setSentAt(SyncContext.nowStr());
                    RmiSyncClient.pushAdd("MESSAGE", msg);
                    return id;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public List<MessageDTO> getHistory(long user1Id, Long user2Id, long tripId, int limit) {
        List<MessageDTO> list = new ArrayList<>();
        String sql;
        if (tripId > 0) {
            sql = "SELECT m.*, u1.username as sender_user, u1.role as sender_role, " +
                    "c1.full_name as c1_name, d1.full_name as d1_name " +
                    "FROM messages m " +
                    "JOIN users u1 ON m.sender_id = u1.user_id " +
                    "LEFT JOIN customers c1 ON u1.user_id = c1.user_id " +
                    "LEFT JOIN drivers d1 ON u1.user_id = d1.user_id " +
                    "WHERE m.trip_id = ? ORDER BY m.message_id DESC LIMIT ?";
        } else {
            sql = "SELECT m.*, u1.username as sender_user, u1.role as sender_role, " +
                    "c1.full_name as c1_name, d1.full_name as d1_name " +
                    "FROM messages m " +
                    "JOIN users u1 ON m.sender_id = u1.user_id " +
                    "LEFT JOIN customers c1 ON u1.user_id = c1.user_id " +
                    "LEFT JOIN drivers d1 ON u1.user_id = d1.user_id " +
                    "WHERE m.trip_id = 0 AND ((m.sender_id = ? AND m.receiver_id = ?) OR (m.sender_id = ? AND m.receiver_id = ?)) " +
                    "ORDER BY m.message_id DESC LIMIT ?";
        }

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (tripId > 0) {
                ps.setLong(1, tripId);
                ps.setInt(2, limit > 0 ? limit : 50);
            } else {
                ps.setLong(1, user1Id);
                ps.setLong(2, user2Id != null ? user2Id : 0);
                ps.setLong(3, user2Id != null ? user2Id : 0);
                ps.setLong(4, user1Id);
                ps.setInt(5, limit > 0 ? limit : 50);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    MessageDTO m = new MessageDTO();
                    m.setMessageId(rs.getLong("message_id"));
                    m.setSenderId(rs.getLong("sender_id"));
                    m.setSenderUsername(rs.getString("sender_user"));
                    m.setSenderRole(rs.getString("sender_role"));

                    String c1 = rs.getString("c1_name");
                    String d1 = rs.getString("d1_name");
                    m.setSenderName(c1 != null ? c1 : (d1 != null ? d1 : m.getSenderUsername()));

                    long rid = rs.getLong("receiver_id");
                    m.setReceiverId(rs.wasNull() ? null : rid);
                    m.setTripId(rs.getLong("trip_id"));
                    m.setContent(rs.getString("content"));
                    m.setSentAt(rs.getString("sent_at"));
                    m.setStatus(rs.getString("status"));
                    list.add(m);
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        Collections.reverse(list);
        return list;
    }
}
