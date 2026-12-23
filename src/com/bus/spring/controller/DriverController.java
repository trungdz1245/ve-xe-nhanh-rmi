package com.bus.spring.controller;

import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.TripDTO;
import com.bus.common.enums.TripStatus;
import com.bus.common.protocol.ResponseCode;
import com.bus.server.repository.UserRepository;
import com.bus.server.service.DriverService;
import com.bus.spring.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/driver")
public class DriverController {

    private final DriverService driverService;
    private final UserRepository userRepository;

    public DriverController(DriverService driverService, UserRepository userRepository) {
        this.driverService = driverService;
        this.userRepository = userRepository;
    }

    @GetMapping("/trips")
    public ResponseEntity<ApiResponse<List<TripDTO>>> getDriverTrips(@RequestParam(defaultValue = "1") long userId) {
        Long driverId = userRepository.getDriverIdByUserId(userId);
        if (driverId == null) driverId = userId;

        List<TripDTO> list = driverService.getDriverTrips(driverId);
        return ResponseEntity.ok(ApiResponse.success("OK", list));
    }

    @GetMapping("/passengers")
    public ResponseEntity<ApiResponse<List<BookingDTO>>> getTripPassengers(
            @RequestParam(defaultValue = "1") long tripId,
            @RequestParam(defaultValue = "1") long userId) {
        Long driverId = userRepository.getDriverIdByUserId(userId);
        if (driverId == null) driverId = userId;

        List<BookingDTO> list = driverService.getTripPassengers(tripId, driverId);
        return ResponseEntity.ok(ApiResponse.success("OK", list));
    }

    @PostMapping("/boarding")
    public ResponseEntity<ApiResponse<Object>> updateBoarding(@RequestBody Map<String, Object> body) {
        long detailId = ((Number) body.get("detailId")).longValue();
        boolean boarded = (Boolean) body.get("boarded");
        boolean ok = driverService.updateBoarding(detailId, boarded);
        if (ok) {
            return ResponseEntity.ok(ApiResponse.success("Cập nhật điểm danh thành công!", null));
        } else {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, "Lỗi cập nhật"));
        }
    }

    @PostMapping("/status")
    public ResponseEntity<ApiResponse<Object>> updateTripStatus(@RequestBody Map<String, Object> body) {
        long tripId = ((Number) body.get("tripId")).longValue();
        long userId = body.containsKey("userId") ? ((Number) body.get("userId")).longValue() : 1L;
        TripStatus status = TripStatus.valueOf((String) body.get("status"));

        Long driverId = userRepository.getDriverIdByUserId(userId);
        if (driverId == null) driverId = userId;

        boolean ok = driverService.updateTripStatus(tripId, driverId, status);
        if (ok) {
            return ResponseEntity.ok(ApiResponse.success("Cập nhật trạng thái chuyến xe thành công!", null));
        } else {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, "Không thể cập nhật trạng thái"));
        }
    }

    @PostMapping("/payment/collect")
    public ResponseEntity<ApiResponse<Object>> collectPayment(@RequestBody Map<String, Object> body) {
        if (body.get("bookingId") == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ResponseCode.VALIDATION_ERROR, "Thiếu bookingId"));
        }
        long bookingId = ((Number) body.get("bookingId")).longValue();
        long userId = body.containsKey("userId") && body.get("userId") != null ? ((Number) body.get("userId")).longValue() : 1L;
        Long driverId = userRepository.getDriverIdByUserId(userId);
        if (driverId == null) driverId = userId;
        try {
            boolean ok = driverService.collectOnBoardPayment(bookingId, driverId);
            return ok
                    ? ResponseEntity.ok(ApiResponse.success("Đã xác nhận thu tiền khi lên xe!", null))
                    : ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                            .body(ApiResponse.error(ResponseCode.INVALID_STATE, "Không thể xác nhận thu tiền"));
        } catch (SecurityException se) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error(ResponseCode.FORBIDDEN, se.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, e.getMessage()));
        }
    }

    @PostMapping("/incident")
    public ResponseEntity<ApiResponse<Long>> reportIncident(@RequestBody Map<String, Object> body) {
        long tripId = ((Number) body.get("tripId")).longValue();
        long userId = body.containsKey("userId") ? ((Number) body.get("userId")).longValue() : 1L;
        String desc = (String) body.get("description");

        Long driverId = userRepository.getDriverIdByUserId(userId);
        if (driverId == null) driverId = userId;

        long id = driverService.reportIncident(tripId, driverId, desc);
        return ResponseEntity.ok(ApiResponse.success("Báo cáo sự cố thành công!", id));
    }
}
