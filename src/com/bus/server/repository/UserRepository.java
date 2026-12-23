package com.bus.server.repository;

import com.bus.common.dto.UserDTO;
import com.bus.common.enums.Role;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.rmi.sync.RmiSyncClient;
import com.bus.server.rmi.sync.SyncContext;
import shared.SyncPayload;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class UserRepository {

    public UserDTO findByUsername(String username) {
        String sql = "SELECT u.*, c.full_name as cust_name, d.full_name as driver_name " +
                "FROM users u " +
                "LEFT JOIN customers c ON u.user_id = c.user_id " +
                "LEFT JOIN drivers d ON u.user_id = d.user_id " +
                "WHERE u.username = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapUser(rs);
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public String getPasswordHash(String username) {
        String sql = "SELECT password_hash FROM users WHERE username = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString("password_hash");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public UserDTO findById(long userId) {
        String sql = "SELECT u.*, c.full_name as cust_name, d.full_name as driver_name " +
                "FROM users u " +
                "LEFT JOIN customers c ON u.user_id = c.user_id " +
                "LEFT JOIN drivers d ON u.user_id = d.user_id " +
                "WHERE u.user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapUser(rs);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public long register(String username, String passwordHash, String email, String phone, Role role, String fullName) {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                String userSql = "INSERT INTO users (username, password_hash, email, phone, role, status) VALUES (?, ?, ?, ?, ?, 'ACTIVE')";
                long userId = 0;
                try (PreparedStatement ps = conn.prepareStatement(userSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, username);
                    ps.setString(2, passwordHash);
                    ps.setString(3, email);
                    ps.setString(4, phone);
                    ps.setString(5, role.name());
                    ps.executeUpdate();
                    try (ResultSet gk = ps.getGeneratedKeys()) {
                        if (gk.next()) userId = gk.getLong(1);
                    }
                }

                Long customerId = null;
                if (userId > 0) {
                    if (role == Role.CUSTOMER) {
                        String custSql = "INSERT INTO customers (user_id, full_name) VALUES (?, ?)";
                        try (PreparedStatement ps = conn.prepareStatement(custSql, Statement.RETURN_GENERATED_KEYS)) {
                            ps.setLong(1, userId);
                            ps.setString(2, fullName);
                            ps.executeUpdate();
                            try (ResultSet gk = ps.getGeneratedKeys()) {
                                if (gk.next()) customerId = gk.getLong(1);
                            }
                        }
                    } else if (role == Role.DRIVER) {
                        String driverSql = "INSERT INTO drivers (user_id, full_name, license_number) VALUES (?, ?, ?)";
                        try (PreparedStatement ps = conn.prepareStatement(driverSql)) {
                            ps.setLong(1, userId);
                            ps.setString(2, fullName);
                            ps.setString(3, "GPLX-" + userId + "-" + (int)(Math.random() * 9000 + 1000));
                            ps.executeUpdate();
                        }
                    }
                }

                conn.commit();
                if (userId > 0) {
                    SyncPayload p = new SyncPayload()
                            .put("userId", userId)
                            .put("username", username)
                            .put("passwordHash", passwordHash)
                            .put("email", email)
                            .put("phone", phone)
                            .put("role", role.name())
                            .put("fullName", fullName);
                    if (customerId != null) p.put("customerId", customerId);
                    p.setUpdatedAt(SyncContext.nowStr());
                    RmiSyncClient.pushAdd("USER", p);
                }
                return userId;
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }

    public List<UserDTO> findAllUsers() {
        List<UserDTO> list = new ArrayList<>();
        String sql = "SELECT u.*, c.full_name as cust_name, d.full_name as driver_name " +
                "FROM users u " +
                "LEFT JOIN customers c ON u.user_id = c.user_id " +
                "LEFT JOIN drivers d ON u.user_id = d.user_id " +
                "ORDER BY u.user_id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapUser(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public boolean updateUser(long userId, String fullName, String email, String phone, Role role, String status) {
        String sql = "UPDATE users SET email = ?, phone = ?, role = ?, status = ? WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            ps.setString(2, phone);
            ps.setString(3, role.name());
            ps.setString(4, status);
            ps.setLong(5, userId);
            int rows = ps.executeUpdate();

            // Cập nhật tên trong customers hoặc drivers
            if (fullName != null && !fullName.trim().isEmpty()) {
                if (role == Role.CUSTOMER) {
                    try (PreparedStatement ps2 = conn.prepareStatement("UPDATE customers SET full_name = ? WHERE user_id = ?")) {
                        ps2.setString(1, fullName);
                        ps2.setLong(2, userId);
                        ps2.executeUpdate();
                    }
                } else if (role == Role.DRIVER) {
                    try (PreparedStatement ps2 = conn.prepareStatement("UPDATE drivers SET full_name = ? WHERE user_id = ?")) {
                        ps2.setString(1, fullName);
                        ps2.setLong(2, userId);
                        ps2.executeUpdate();
                    }
                }
            }
            if (rows > 0) {
                SyncPayload p = new SyncPayload()
                        .put("userId", userId)
                        .put("fullName", fullName)
                        .put("email", email)
                        .put("phone", phone)
                        .put("role", role.name())
                        .put("status", status);
                p.setUpdatedAt(SyncContext.nowStr());
                RmiSyncClient.pushUpdate("USER", p);
            }
            return rows > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean updatePassword(long userId, String newPasswordHash) {
        String sql = "UPDATE users SET password_hash = ? WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newPasswordHash);
            ps.setLong(2, userId);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                SyncPayload p = new SyncPayload().put("userId", userId).put("passwordHash", newPasswordHash);
                p.setUpdatedAt(SyncContext.nowStr());
                RmiSyncClient.pushUpdate("USER_PASSWORD", p);
            }
            return ok;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean lockUser(long userId, boolean isLocked) {
        String sql = "UPDATE users SET status = ? WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, isLocked ? "LOCKED" : "ACTIVE");
            ps.setLong(2, userId);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                SyncPayload p = new SyncPayload().put("userId", userId).put("status", isLocked ? "LOCKED" : "ACTIVE");
                p.setUpdatedAt(SyncContext.nowStr());
                RmiSyncClient.pushUpdate("USER_STATUS", p);
            }
            return ok;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public Long getCustomerIdByUserId(long userId) {
        String sql = "SELECT customer_id FROM customers WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getLong("customer_id");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public Long getDriverIdByUserId(long userId) {
        String sql = "SELECT driver_id FROM drivers WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getLong("driver_id");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    /** Lấy email của khách hàng từ customer_id (dùng để gửi email tự động). */
    public String getEmailByCustomerId(long customerId) {
        String sql = "SELECT u.email FROM users u JOIN customers c ON c.user_id = u.user_id WHERE c.customer_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString("email");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    /** Lấy email của người dùng từ user_id (dùng cho quên mật khẩu). */
    public String getEmailByUserId(long userId) {
        String sql = "SELECT email FROM users WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString("email");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    /** Tìm user theo email (dùng cho quên mật khẩu). */
    public UserDTO findByEmail(String email) {
        String sql = "SELECT u.*, COALESCE(c.full_name, d.full_name, u.username) as full_name " +
                     "FROM users u " +
                     "LEFT JOIN customers c ON c.user_id = u.user_id " +
                     "LEFT JOIN drivers d ON d.user_id = u.user_id " +
                     "WHERE u.email = ? COLLATE NOCASE";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapUser(rs);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    private UserDTO mapUser(ResultSet rs) throws SQLException {
        UserDTO u = new UserDTO();
        u.setUserId(rs.getLong("user_id"));
        u.setUsername(rs.getString("username"));
        u.setEmail(rs.getString("email"));
        u.setPhone(rs.getString("phone"));
        u.setRole(Role.valueOf(rs.getString("role")));
        u.setStatus(rs.getString("status"));

        String cName = rs.getString("cust_name");
        String dName = rs.getString("driver_name");
        if (cName != null) u.setFullName(cName);
        else if (dName != null) u.setFullName(dName);
        else u.setFullName(u.getUsername());

        return u;
    }
}
