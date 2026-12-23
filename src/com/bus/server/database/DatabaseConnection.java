package com.bus.server.database;

import com.bus.server.config.DatabaseConfig;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Quản lý kết nối cơ sở dữ liệu XAMPP MySQL / MariaDB.
 * Tự động tạo database bus_booking nếu chưa có, nạp schema/dữ liệu mẫu khi database trống
 * và chạy migration bổ sung các bảng email_logs, password_reset_tokens.
 */
public class DatabaseConnection {

    private static volatile boolean initialized = false;

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            ensureInitialized();
            System.out.println("✅ [DatabaseConnection] Kết nối thành công tới MySQL (XAMPP): " + DatabaseConfig.getDbPath());
        } catch (Exception e) {
            System.err.println("⚠️ [DatabaseConnection] Lỗi khởi tạo MySQL: " + e.getMessage());
            System.err.println("   👉 Hãy đảm bảo bạn đã bật MySQL trong XAMPP Control Panel (port " + DatabaseConfig.getPort() + ")!");
        }
    }

    public static Connection getConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("MySQL JDBC Driver (mysql-connector-j) not found", e);
        }
        return DriverManager.getConnection(
                DatabaseConfig.getJdbcUrl(),
                DatabaseConfig.getUsername(),
                DatabaseConfig.getPassword()
        );
    }

    private static synchronized void ensureInitialized() throws SQLException {
        if (initialized) return;

        // 1. Tạo database nếu chưa tồn tại
        try (Connection serverConn = DriverManager.getConnection(
                DatabaseConfig.getServerJdbcUrl(),
                DatabaseConfig.getUsername(),
                DatabaseConfig.getPassword());
             Statement stmt = serverConn.createStatement()) {
            stmt.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + DatabaseConfig.getDbName()
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        }

        // 2. Kiểm tra schema và tự động khởi tạo / migrate
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {

            boolean hasUsersTable = false;
            try (ResultSet rs = stmt.executeQuery("SHOW TABLES LIKE 'users'")) {
                hasUsersTable = rs.next();
            }

            if (!hasUsersTable) {
                File singleInit = new File("database/init_xampp_mysql.sql");
                if (singleInit.exists()) {
                    System.out.println("[DatabaseConnection] Chưa có bảng dữ liệu, đang khởi tạo MySQL từ " + singleInit.getPath() + "...");
                    executeSqlScript(conn, singleInit);
                    System.out.println("✅ [DatabaseConnection] Khởi tạo dữ liệu MySQL hoàn tất!");
                } else {
                    String[] scripts = {
                        "database/02_create_tables.sql",
                        "database/03_create_constraints.sql",
                        "database/04_create_indexes.sql",
                        "database/05_insert_sample_data.sql",
                        "database/08_email_auth_extension.sql"
                    };
                    for (String p : scripts) {
                        File f = new File(p);
                        if (f.exists()) executeSqlScript(conn, f);
                    }
                    System.out.println("✅ [DatabaseConnection] Khởi tạo dữ liệu MySQL từ bộ script 02..05, 08 hoàn tất!");
                }
            } else {
                runMigrations(stmt);
            }
            initialized = true;
        } catch (Exception e) {
            throw new SQLException("Không thể khởi tạo MySQL database: " + e.getMessage(), e);
        }
    }

    /** Chạy migration thêm bảng mới vào DB MySQL đã tồn tại mà không làm mất dữ liệu cũ. */
    private static void runMigrations(Statement stmt) {
        String[] migrations = {
            "CREATE TABLE IF NOT EXISTS `email_logs` (" +
            "  `log_id` BIGINT AUTO_INCREMENT PRIMARY KEY," +
            "  `idempotency_key` VARCHAR(150) UNIQUE NOT NULL," +
            "  `to_email` VARCHAR(150)," +
            "  `status` ENUM('PENDING','SENT','FAILED') NOT NULL DEFAULT 'PENDING'," +
            "  `error_message` TEXT," +
            "  `sent_at` DATETIME DEFAULT CURRENT_TIMESTAMP," +
            "  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP," +
            "  INDEX `idx_email_logs_status` (`status`)" +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

            "CREATE TABLE IF NOT EXISTS `password_reset_tokens` (" +
            "  `token_id` BIGINT AUTO_INCREMENT PRIMARY KEY," +
            "  `user_id` BIGINT NOT NULL," +
            "  `token` VARCHAR(128) UNIQUE NOT NULL," +
            "  `expires_at` DATETIME NOT NULL," +
            "  `used` TINYINT(1) NOT NULL DEFAULT 0," +
            "  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP," +
            "  INDEX `idx_prt_user` (`user_id`)," +
            "  INDEX `idx_prt_expires` (`expires_at`)," +
            "  CONSTRAINT `fk_prt_user` FOREIGN KEY (`user_id`) REFERENCES `users`(`user_id`) ON DELETE CASCADE" +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
            // Anti double-booking / idempotency migrations (safe on existing DB)
            "ALTER TABLE `bookings` ADD COLUMN `idempotency_key` VARCHAR(120) NULL UNIQUE",
            "ALTER TABLE `booking_details` ADD UNIQUE KEY `uk_bd_booking_seat` (`booking_id`, `seat_id`)",
            "ALTER TABLE `trip_seat_status` ADD UNIQUE KEY `uk_tss_booking_detail` (`booking_detail_id`)",
            "CREATE INDEX `idx_tss_hold_exp` ON `trip_seat_status` (`status`, `hold_expires_at`)",
            // Email notification target saved per booking (for 20m / 5m QR reminders & 2h departure reminder)
            "ALTER TABLE `bookings` ADD COLUMN `notify_email` VARCHAR(160) NULL"
        };
        for (String sql : migrations) {
            try {
                stmt.execute(sql);
            } catch (Exception e) {
                System.err.println("[DatabaseConnection] Migration bỏ qua: " + e.getMessage());
            }
        }
    }

    private static void executeSqlScript(Connection conn, File file) throws Exception {
        String fullSql = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        StringBuilder clean = new StringBuilder();
        for (String line : fullSql.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("--") && !trimmed.toUpperCase().startsWith("USE ")) {
                clean.append(line).append("\n");
            }
        }
        try (Statement stmt = conn.createStatement()) {
            for (String cmd : clean.toString().split(";")) {
                String sql = cmd.trim();
                if (!sql.isEmpty()) {
                    stmt.execute(sql);
                }
            }
        }
    }

    public static boolean isUseMysql() {
        return true;
    }
}
