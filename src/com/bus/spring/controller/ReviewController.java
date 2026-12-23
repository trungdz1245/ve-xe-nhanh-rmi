package com.bus.spring.controller;

import com.bus.server.database.DatabaseConnection;
import com.bus.spring.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.sql.*;
import java.util.*;

/**
 * REST API Đánh giá & Nhận xét chuyến xe (sử dụng bảng reviews trong MySQL).
 */
@RestController
@RequestMapping("/api/reviews")
public class ReviewController {

    @GetMapping
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getReviews(
            @RequestParam(required = false) Long tripId) {
        List<Map<String, Object>> list = new ArrayList<>();
        String sql = tripId != null && tripId > 0
                ? "SELECT rv.*, c.full_name, r.departure, r.destination " +
                  "FROM reviews rv JOIN customers c ON rv.customer_id = c.customer_id " +
                  "JOIN trips t ON rv.trip_id = t.trip_id JOIN routes r ON t.route_id = r.route_id " +
                  "WHERE rv.trip_id = ? ORDER BY rv.created_at DESC"
                : "SELECT rv.*, c.full_name, r.departure, r.destination " +
                  "FROM reviews rv JOIN customers c ON rv.customer_id = c.customer_id " +
                  "JOIN trips t ON rv.trip_id = t.trip_id JOIN routes r ON t.route_id = r.route_id " +
                  "ORDER BY rv.created_at DESC LIMIT 30";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (tripId != null && tripId > 0) ps.setLong(1, tripId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("reviewId", rs.getLong("review_id"));
                    row.put("customerId", rs.getLong("customer_id"));
                    row.put("customerName", rs.getString("full_name"));
                    row.put("tripId", rs.getLong("trip_id"));
                    row.put("route", rs.getString("departure") + " → " + rs.getString("destination"));
                    row.put("rating", rs.getInt("rating"));
                    row.put("comment", rs.getString("comment"));
                    row.put("createdAt", rs.getString("created_at"));
                    list.add(row);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return ResponseEntity.ok(ApiResponse.success("OK", list));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Object>> submitReview(@RequestBody Map<String, Object> body) {
        long userId = body.get("userId") != null ? ((Number) body.get("userId")).longValue() : 0;
        long tripId = body.get("tripId") != null ? ((Number) body.get("tripId")).longValue() : 0;
        int rating = body.get("rating") != null ? ((Number) body.get("rating")).intValue() : 5;
        String comment = body.get("comment") != null ? String.valueOf(body.get("comment")).trim() : "";

        if (userId <= 0 || tripId <= 0 || rating < 1 || rating > 5) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.INVALID_STATE, "Dữ liệu đánh giá không hợp lệ (sao 1-5)"));
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            long customerId = -1;
            try (PreparedStatement ps = conn.prepareStatement("SELECT customer_id FROM customers WHERE user_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) customerId = rs.getLong("customer_id");
                }
            }
            if (customerId <= 0) {
                return ResponseEntity.badRequest().body(ApiResponse.error(
                        com.bus.common.protocol.ResponseCode.NOT_FOUND, "Chỉ tài khoản khách hàng mới có thể đánh giá"));
            }

            String sql = "INSERT INTO reviews (customer_id, trip_id, rating, comment) VALUES (?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE rating = VALUES(rating), comment = VALUES(comment)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, customerId);
                ps.setLong(2, tripId);
                ps.setInt(3, rating);
                ps.setString(4, comment);
                ps.executeUpdate();
            }
            return ResponseEntity.ok(ApiResponse.success("Cảm ơn bạn đã gửi đánh giá chuyến đi!", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.INVALID_STATE, e.getMessage()));
        }
    }
}
