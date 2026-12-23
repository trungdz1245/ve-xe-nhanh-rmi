package com.bus.server.rmi.sync;

import com.bus.server.database.DatabaseConnection;
import shared.SyncSnapshot;

import java.sql.*;
import java.util.*;

/**
 * Xuất toàn bộ dữ liệu (getFullData) và hợp nhất dữ liệu bù (Last-Write-Wins theo updated_at / khóa chính).
 */
public class FullSyncMerger {

    private static final List<TableSpec> TABLES = List.of(
            new TableSpec("users", List.of("user_id"), true),
            new TableSpec("customers", List.of("customer_id"), false),
            new TableSpec("drivers", List.of("driver_id"), false),
            new TableSpec("buses", List.of("bus_id"), false),
            new TableSpec("seats", List.of("seat_id"), false),
            new TableSpec("routes", List.of("route_id"), false),
            new TableSpec("trips", List.of("trip_id"), false),
            new TableSpec("bookings", List.of("booking_id"), false),
            new TableSpec("booking_details", List.of("detail_id"), false),
            new TableSpec("trip_seat_status", List.of("trip_id", "seat_id"), true),
            new TableSpec("seat_holds", List.of("hold_id"), false),
            new TableSpec("payments", List.of("payment_id"), false),
            new TableSpec("notifications", List.of("notification_id"), false),
            new TableSpec("messages", List.of("message_id"), false),
            new TableSpec("reviews", List.of("review_id"), false),
            new TableSpec("incidents", List.of("incident_id"), false),
            new TableSpec("boarding_records", List.of("record_id"), false),
            new TableSpec("email_logs", List.of("log_id"), false),
            new TableSpec("password_reset_tokens", List.of("token_id"), false)
    );

    private record TableSpec(String name, List<String> pkCols, boolean hasUpdatedAt) {}

    public static SyncSnapshot exportSnapshot() {
        SyncSnapshot snapshot = new SyncSnapshot();
        snapshot.setSourceNodeId(SyncContext.getLocalNodeId());
        snapshot.setGeneratedAtMillis(System.currentTimeMillis());
        snapshot.setDbFingerprint(SyncContext.getDbFingerprint());

        try (Connection conn = DatabaseConnection.getConnection()) {
            for (TableSpec spec : TABLES) {
                List<Map<String, Object>> rows = new ArrayList<>();
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery("SELECT * FROM " + spec.name())) {
                    ResultSetMetaData meta = rs.getMetaData();
                    int colCount = meta.getColumnCount();
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        for (int i = 1; i <= colCount; i++) {
                            row.put(meta.getColumnName(i), rs.getObject(i));
                        }
                        rows.add(row);
                    }
                } catch (SQLException ignored) {}
                snapshot.putTable(spec.name(), rows);
            }
        } catch (SQLException e) {
            System.err.println("[FullSyncMerger] Lỗi exportSnapshot: " + e.getMessage());
        }
        return snapshot;
    }

    public static int mergeSnapshot(SyncSnapshot snapshot) {
        if (snapshot == null || snapshot.getTables().isEmpty()) return 0;
        int totalAffected = 0;

        SyncContext.beginRemoteApply();
        try (Connection conn = DatabaseConnection.getConnection()) {
            try (Statement s = conn.createStatement()) {
                s.execute("SET FOREIGN_KEY_CHECKS = 0;");
            }
            conn.setAutoCommit(false);
            try {
                for (TableSpec spec : TABLES) {
                    List<Map<String, Object>> rows = snapshot.getTables().get(spec.name());
                    if (rows == null || rows.isEmpty()) continue;

                    for (Map<String, Object> row : rows) {
                        if (row.isEmpty()) continue;
                        totalAffected += upsertRow(conn, spec, row);
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
                try (Statement s = conn.createStatement()) {
                    s.execute("SET FOREIGN_KEY_CHECKS = 1;");
                }
            }
        } catch (Exception e) {
            System.err.println("[FullSyncMerger] Lỗi mergeSnapshot: " + e.getMessage());
        } finally {
            SyncContext.endRemoteApply();
        }
        return totalAffected;
    }

    private static int upsertRow(Connection conn, TableSpec spec, Map<String, Object> row) throws SQLException {
        List<String> cols = new ArrayList<>(row.keySet());
        StringBuilder sql = new StringBuilder("INSERT INTO ").append(spec.name()).append(" (");
        sql.append(String.join(", ", cols)).append(") VALUES (");
        sql.append(String.join(", ", Collections.nCopies(cols.size(), "?"))).append(") ");
        List<String> updates = new ArrayList<>();
        for (String col : cols) {
            if (!spec.pkCols.contains(col)) {
                if (spec.hasUpdatedAt() && !"updated_at".equals(col)) {
                    updates.add("`" + col + "` = IF(`updated_at` IS NULL OR VALUES(`updated_at`) >= `updated_at`, VALUES(`" + col + "`), `" + col + "`)");
                } else {
                    updates.add("`" + col + "` = VALUES(`" + col + "`)");
                }
            }
        }
        if (updates.isEmpty()) {
            sql = new StringBuilder("INSERT IGNORE INTO ").append(spec.name()).append(" (")
                    .append(String.join(", ", cols)).append(") VALUES (")
                    .append(String.join(", ", Collections.nCopies(cols.size(), "?"))).append(")");
        } else {
            // Update updated_at last so earlier IF checks read the existing row's updated_at
            if (spec.hasUpdatedAt()) {
                updates.removeIf(u -> u.startsWith("`updated_at` ="));
                if (cols.contains("updated_at")) {
                    updates.add("`updated_at` = IF(`updated_at` IS NULL OR VALUES(`updated_at`) >= `updated_at`, VALUES(`updated_at`), `updated_at`)");
                }
            }
            sql = new StringBuilder("INSERT INTO ").append(spec.name()).append(" (")
                    .append(String.join(", ", cols)).append(") VALUES (")
                    .append(String.join(", ", Collections.nCopies(cols.size(), "?"))).append(") ")
                    .append("ON DUPLICATE KEY UPDATE ")
                    .append(String.join(", ", updates));
        }

        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < cols.size(); i++) {
                ps.setObject(i + 1, row.get(cols.get(i)));
            }
            return ps.executeUpdate();
        }
    }
}
