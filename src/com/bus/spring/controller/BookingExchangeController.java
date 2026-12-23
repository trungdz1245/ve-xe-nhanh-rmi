package com.bus.spring.controller;

import com.bus.common.dto.BookingDTO;
import com.bus.common.protocol.ResponseCode;
import com.bus.server.repository.UserRepository;
import com.bus.server.service.BookingExchangeService;
import com.bus.server.service.CustomerService;
import com.bus.spring.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Endpoint đổi vé xe:  POST /api/bookings/exchange
 *
 * Request body:
 * {
 *   "oldBookingId": 5,
 *   "userId":       2,
 *   "newTripId":    3,
 *   "newSeatIds":   [7, 8]
 * }
 *
 * Response:
 * {
 *   "status": "SUCCESS",
 *   "data": {
 *     "newBooking": { ...BookingDTO... },
 *     "priceDiff":  50000,          // > 0 = phụ thu, < 0 = hoàn trả
 *     "message":    "Đổi vé thành công!"
 *   }
 * }
 */
@RestController
@RequestMapping("/api")
public class BookingExchangeController {

    private final BookingExchangeService exchangeService;
    private final UserRepository userRepository;

    public BookingExchangeController(BookingExchangeService exchangeService,
                                     UserRepository userRepository) {
        this.exchangeService = exchangeService;
        this.userRepository = userRepository;
    }

    @PostMapping("/bookings/exchange")
    public ResponseEntity<ApiResponse<Map<String, Object>>> exchangeBooking(
            @RequestBody Map<String, Object> body) {

        // ---- parse params ----
        if (!body.containsKey("oldBookingId") || !body.containsKey("newTripId") || !body.containsKey("newSeatIds")) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, "Thiếu tham số bắt buộc: oldBookingId, newTripId, newSeatIds"));
        }

        long oldBookingId = ((Number) body.get("oldBookingId")).longValue();
        long newTripId    = ((Number) body.get("newTripId")).longValue();
        long userId       = body.containsKey("userId") ? ((Number) body.get("userId")).longValue() : 1L;

        List<Long> newSeatIds = new ArrayList<>();
        for (Object o : (List<?>) body.get("newSeatIds")) {
            newSeatIds.add(((Number) o).longValue());
        }
        if (newSeatIds.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, "newSeatIds không được trống"));
        }

        Long customerId = userRepository.getCustomerIdByUserId(userId);
        if (customerId == null) customerId = userId;

        // ---- thực hiện đổi vé ----
        try {
            BookingExchangeService.ExchangeResult result =
                    exchangeService.exchange(oldBookingId, customerId, newTripId, newSeatIds);

            BookingDTO newB = result.newBooking;
            BigDecimal diff = result.priceDiff;

            String msg;
            if (diff != null && diff.compareTo(BigDecimal.ZERO) > 0) {
                msg = "Đổi vé thành công! Phụ thu chênh lệch: " + formatVND(diff);
            } else if (diff != null && diff.compareTo(BigDecimal.ZERO) < 0) {
                msg = "Đổi vé thành công! Hoàn trả chênh lệch: " + formatVND(diff.abs());
            } else {
                msg = "Đổi vé thành công!";
            }

            Map<String, Object> data = new HashMap<>();
            data.put("newBooking", newB);
            data.put("priceDiff",  diff != null ? diff : BigDecimal.ZERO);
            data.put("message",    msg);

            return ResponseEntity.ok(ApiResponse.success(msg, data));

        } catch (SecurityException e) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error(ResponseCode.UNAUTHORIZED, e.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, "Lỗi hệ thống khi đổi vé: " + e.getMessage()));
        }
    }

    /** GET /api/bookings/exchange/eligible?bookingId=5 — kiểm tra vé có đủ điều kiện đổi không */
    @GetMapping("/bookings/exchange/eligible")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkEligible(
            @RequestParam long bookingId,
            @RequestParam(defaultValue = "1") long userId) {

        Long customerId = userRepository.getCustomerIdByUserId(userId);
        if (customerId == null) customerId = userId;

        try {
            com.bus.server.repository.BookingRepository repo =
                    new com.bus.server.repository.BookingRepository();
            BookingDTO b = repo.findById(bookingId);

            Map<String, Object> resp = new HashMap<>();
            if (b == null) {
                resp.put("eligible", false);
                resp.put("reason", "Vé không tồn tại");
            } else if (b.getCustomerId() != customerId) {
                resp.put("eligible", false);
                resp.put("reason", "Bạn không có quyền đổi vé này");
            } else if (b.getStatus() != com.bus.common.enums.BookingStatus.CONFIRMED) {
                resp.put("eligible", false);
                resp.put("reason", "Chỉ có thể đổi vé ở trạng thái CONFIRMED. Trạng thái hiện tại: " + b.getStatus());
            } else {
                resp.put("eligible", true);
                resp.put("reason", "Vé đủ điều kiện đổi");
                resp.put("booking", b);
            }
            return ResponseEntity.ok(ApiResponse.success("OK", resp));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, e.getMessage()));
        }
    }

    private String formatVND(BigDecimal amount) {
        java.text.NumberFormat nf = java.text.NumberFormat.getInstance(new java.util.Locale("vi", "VN"));
        return nf.format(amount) + " ₫";
    }
}
