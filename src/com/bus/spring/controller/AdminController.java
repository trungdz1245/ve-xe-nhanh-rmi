package com.bus.spring.controller;

import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.BusDTO;
import com.bus.common.dto.IncidentDTO;
import com.bus.common.dto.RouteDTO;
import com.bus.common.dto.TripDTO;
import com.bus.common.dto.UserDTO;
import com.bus.common.protocol.ResponseCode;
import com.bus.common.rmi.RmiClientGateway;
import com.bus.server.service.ChatService;
import com.bus.spring.dto.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Web Gateway cho Quản trị viên — chuyển tiếp nghiệp vụ qua Java RMI Server.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final ChatService chatService;

    public AdminController(ChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDashboard() {
        try {
            Map<String, Object> stats = RmiClientGateway.invoke(rmi -> rmi.getDashboardStats());
            return ResponseEntity.ok(ApiResponse.success("OK", stats));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @GetMapping("/trips")
    public ResponseEntity<ApiResponse<List<TripDTO>>> getAllTrips() {
        try {
            List<TripDTO> list = RmiClientGateway.invoke(rmi -> rmi.getAllTrips());
            return ResponseEntity.ok(ApiResponse.success("OK", list));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @PostMapping("/trip/create")
    public ResponseEntity<ApiResponse<Long>> createTrip(@RequestBody TripDTO trip) {
        try {
            long id = RmiClientGateway.invoke(rmi -> rmi.createTrip(trip));
            return ResponseEntity.ok(ApiResponse.success("Tạo chuyến mới thành công!", id));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @PostMapping("/trip/cancel")
    public ResponseEntity<ApiResponse<Object>> cancelTrip(@RequestBody Map<String, Object> body) {
        long tripId = ((Number) body.get("tripId")).longValue();
        try {
            RmiClientGateway.invoke(rmi -> rmi.cancelTrip(tripId));
            return ResponseEntity.ok(ApiResponse.success("Hủy chuyến xe thành công!", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @GetMapping("/bookings")
    public ResponseEntity<ApiResponse<List<BookingDTO>>> getAllBookings() {
        try {
            List<BookingDTO> list = RmiClientGateway.invoke(rmi -> rmi.getAllBookings());
            return ResponseEntity.ok(ApiResponse.success("OK", list));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @PostMapping("/booking/cancel")
    public ResponseEntity<ApiResponse<Object>> cancelBookingByAdmin(@RequestBody Map<String, Object> body) {
        long bookingId = ((Number) body.get("bookingId")).longValue();
        try {
            boolean ok = RmiClientGateway.invoke(rmi -> rmi.cancelBookingByAdmin(bookingId));
            if (ok) {
                return ResponseEntity.ok(ApiResponse.success("Admin hủy vé thành công!", null));
            } else {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error(ResponseCode.INVALID_STATE,
                                "Không thể hủy vé này (vé không tồn tại hoặc đã bị hủy trước đó)"));
            }
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @PostMapping("/payment/collect")
    public ResponseEntity<ApiResponse<Object>> collectPaymentByAdmin(@RequestBody Map<String, Object> body) {
        if (body.get("bookingId") == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    ResponseCode.VALIDATION_ERROR, "Thiếu bookingId"));
        }
        long bookingId = ((Number) body.get("bookingId")).longValue();
        String ref = "CASH-ADMIN-" + System.currentTimeMillis() + "-" + bookingId;
        try {
            boolean ok = RmiClientGateway.invoke(rmi -> rmi.markBookingPaidByAdmin(bookingId, ref));
            return ok
                    ? ResponseEntity.ok(ApiResponse.success("Đã xác nhận đã thu tiền đơn vé!", null))
                    : ResponseEntity.status(HttpStatus.CONFLICT)
                            .body(ApiResponse.error(ResponseCode.INVALID_STATE, "Không thể xác nhận thu tiền"));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<List<UserDTO>>> getAllUsers() {
        try {
            List<UserDTO> list = RmiClientGateway.invoke(rmi -> rmi.getAllUsers());
            return ResponseEntity.ok(ApiResponse.success("OK", list));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @PostMapping("/user/lock")
    public ResponseEntity<ApiResponse<Object>> lockUser(@RequestBody Map<String, Object> body) {
        long userId = ((Number) body.get("userId")).longValue();
        boolean lock = body.containsKey("lock") ? (Boolean) body.get("lock") : (Boolean) body.getOrDefault("locked", false);
        try {
            RmiClientGateway.invoke(rmi -> rmi.lockUser(userId, lock));
            return ResponseEntity.ok(ApiResponse.success("Cập nhật khóa tài khoản thành công!", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @PostMapping("/broadcast")
    public ResponseEntity<ApiResponse<Object>> broadcast(@RequestBody Map<String, Object> body) {
        String title = body.get("title") != null ? String.valueOf(body.get("title")).trim() : "";
        String content = body.get("content") != null ? String.valueOf(body.get("content")).trim() : "";
        if (title.isEmpty() || content.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE,
                            "Tiêu đề và nội dung thông báo không được để trống"));
        }
        chatService.sendNotification(0, title, content);
        return ResponseEntity.ok(ApiResponse.success("Đã phát thông báo toàn hệ thống!", null));
    }

    // ── Routes CRUD ──────────────────────────────────────────────────
    @GetMapping("/routes")
    public ResponseEntity<ApiResponse<List<RouteDTO>>> getAllRoutes() {
        try {
            return ResponseEntity.ok(ApiResponse.success("OK", RmiClientGateway.invoke(rmi -> rmi.getAllRoutes())));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @PostMapping("/route/create")
    public ResponseEntity<ApiResponse<Long>> createRoute(@RequestBody Map<String, Object> body) {
        String dep = String.valueOf(body.getOrDefault("departure", "")).trim();
        String dest = String.valueOf(body.getOrDefault("destination", "")).trim();
        double dist = body.get("distanceKm") != null ? ((Number) body.get("distanceKm")).doubleValue() : 0;
        int dur = body.get("estimatedDuration") != null ? ((Number) body.get("estimatedDuration")).intValue() : 0;
        if (dep.isEmpty() || dest.isEmpty()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    ResponseCode.INVALID_STATE, "Điểm đi và điểm đến không được trống"));
        }
        try {
            long id = RmiClientGateway.invoke(rmi -> rmi.createRoute(dep, dest, dist, dur));
            return ResponseEntity.ok(ApiResponse.success("Thêm tuyến đường thành công!", id));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @PutMapping("/route/update")
    public ResponseEntity<ApiResponse<Object>> updateRoute(@RequestBody Map<String, Object> body) {
        long routeId = ((Number) body.get("routeId")).longValue();
        String dep = String.valueOf(body.getOrDefault("departure", "")).trim();
        String dest = String.valueOf(body.getOrDefault("destination", "")).trim();
        double dist = body.get("distanceKm") != null ? ((Number) body.get("distanceKm")).doubleValue() : 0;
        int dur = body.get("estimatedDuration") != null ? ((Number) body.get("estimatedDuration")).intValue() : 0;
        try {
            boolean ok = RmiClientGateway.invoke(rmi -> rmi.updateRoute(routeId, dep, dest, dist, dur));
            return ResponseEntity.ok(ok ? ApiResponse.success("Cập nhật tuyến thành công!", null)
                    : ApiResponse.error(ResponseCode.NOT_FOUND, "Không tìm thấy tuyến"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @DeleteMapping("/route/{id}")
    public ResponseEntity<ApiResponse<Object>> deleteRoute(@PathVariable long id) {
        try {
            boolean ok = RmiClientGateway.invoke(rmi -> rmi.deleteRoute(id));
            return ResponseEntity.ok(ok ? ApiResponse.success("Đã xóa tuyến đường!", null)
                    : ApiResponse.error(ResponseCode.NOT_FOUND, "Không tìm thấy tuyến"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    // ── Buses CRUD ───────────────────────────────────────────────────
    @GetMapping("/buses")
    public ResponseEntity<ApiResponse<List<BusDTO>>> getAllBuses() {
        try {
            return ResponseEntity.ok(ApiResponse.success("OK", RmiClientGateway.invoke(rmi -> rmi.getAllBuses())));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @PostMapping("/bus/create")
    public ResponseEntity<ApiResponse<Long>> createBus(@RequestBody Map<String, Object> body) {
        String plate = String.valueOf(body.getOrDefault("plateNumber", "")).trim();
        String type = String.valueOf(body.getOrDefault("busType", "")).trim();
        int seats = body.get("totalSeats") != null ? ((Number) body.get("totalSeats")).intValue() : 29;
        if (plate.isEmpty() || type.isEmpty() || seats < 4 || seats > 60) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    ResponseCode.INVALID_STATE, "Biển số, loại xe hoặc số ghế (4-60) không hợp lệ"));
        }
        try {
            long id = RmiClientGateway.invoke(rmi -> rmi.createBus(plate, type, seats));
            if (id <= 0) {
                return ResponseEntity.badRequest().body(ApiResponse.error(
                        ResponseCode.INVALID_STATE, "Không thể tạo xe (biển số có thể đã tồn tại)"));
            }
            return ResponseEntity.ok(ApiResponse.success("Thêm xe và khởi tạo " + seats + " ghế thành công!", id));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @DeleteMapping("/bus/{id}")
    public ResponseEntity<ApiResponse<Object>> deleteBus(@PathVariable long id) {
        try {
            boolean ok = RmiClientGateway.invoke(rmi -> rmi.deleteBus(id));
            return ResponseEntity.ok(ok ? ApiResponse.success("Đã chuyển xe sang trạng thái NGỪNG HOẠT ĐỘNG!", null)
                    : ApiResponse.error(ResponseCode.NOT_FOUND, "Không tìm thấy xe"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    // ── Incidents Management ─────────────────────────────────────────
    @GetMapping("/incidents")
    public ResponseEntity<ApiResponse<List<IncidentDTO>>> getAllIncidents() {
        try {
            return ResponseEntity.ok(ApiResponse.success("OK", RmiClientGateway.invoke(rmi -> rmi.getAllIncidents())));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, RmiClientGateway.unwrap(e).getMessage()));
        }
    }

    @PostMapping("/incident/resolve")
    public ResponseEntity<ApiResponse<Object>> resolveIncident(@RequestBody Map<String, Object> body) {
        long incidentId = ((Number) body.get("incidentId")).longValue();
        String status = String.valueOf(body.getOrDefault("status", "RESOLVED")).trim();
        try {
            boolean ok = RmiClientGateway.invoke(rmi -> rmi.updateIncidentStatus(incidentId, status));
            return ResponseEntity.ok(ok ? ApiResponse.success("Đã cập nhật trạng thái sự cố!", null)
                    : ApiResponse.error(ResponseCode.NOT_FOUND, "Không tìm thấy sự cố"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, RmiClientGateway.unwrap(e).getMessage()));
        }
    }
}
