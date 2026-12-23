package com.bus.spring.controller;

import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.PaymentDTO;
import com.bus.common.dto.SeatDTO;
import com.bus.common.protocol.ResponseCode;
import com.bus.common.rmi.RmiClientGateway;
import com.bus.server.repository.UserRepository;
import com.bus.spring.dto.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Web Gateway cho đặt vé, giữ chỗ, thanh toán QR 30p / trả khi lên xe và hủy vé.
 * Toàn bộ nghiệp vụ được chuyển tiếp qua Java RMI Server (IBusBookingRmiService).
 */
@RestController
@RequestMapping("/api")
public class BookingController {

    private final UserRepository userRepository;

    public BookingController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @PostMapping("/bookings/create")
    public ResponseEntity<ApiResponse<BookingDTO>> createBooking(
            @RequestHeader(value = "Idempotency-Key", required = false) String headerKey,
            @RequestBody Map<String, Object> body) {
        if (body.get("tripId") == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ResponseCode.VALIDATION_ERROR, "Thiếu thông tin tripId"));
        }
        long tripId = ((Number) body.get("tripId")).longValue();
        long userId = 1L;
        if (body.containsKey("userId") && body.get("userId") != null) {
            userId = ((Number) body.get("userId")).longValue();
        } else if (body.containsKey("customerId") && body.get("customerId") != null) {
            userId = ((Number) body.get("customerId")).longValue();
        }

        String idempotencyKey = (headerKey != null && !headerKey.isBlank()) ? headerKey
                : (body.get("idempotencyKey") != null ? String.valueOf(body.get("idempotencyKey")) : null);

        List<?> rawSeatIds = (List<?>) body.get("seatIds");
        List<Long> seatIds = new ArrayList<>();
        if (rawSeatIds != null) {
            for (Object obj : rawSeatIds) {
                seatIds.add(((Number) obj).longValue());
            }
        }

        // Cho phép gửi mã ghế "seats" (ví dụ: ["A01", "A02"]) — KHÔNG tự ý chọn ghế ngẫu nhiên
        if (seatIds.isEmpty() && body.containsKey("seats")) {
            try {
                List<?> seatCodes = (List<?>) body.get("seats");
                List<SeatDTO> seatMap = RmiClientGateway.invoke(rmi -> rmi.getSeatMap(tripId));
                if (seatCodes != null && seatMap != null) {
                    for (Object sc : seatCodes) {
                        String code = String.valueOf(sc).trim();
                        for (SeatDTO s : seatMap) {
                            if (code.equalsIgnoreCase(s.getSeatNumber())) {
                                seatIds.add(s.getSeatId());
                                break;
                            }
                        }
                    }
                }
            } catch (Exception e) {
                Throwable cause = RmiClientGateway.unwrap(e);
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(ApiResponse.error(ResponseCode.SERVER_ERROR, cause.getMessage()));
            }
        }

        if (seatIds.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.VALIDATION_ERROR, "Vui lòng chọn ít nhất 1 ghế hợp lệ!"));
        }

        Long custId = userRepository.getCustomerIdByUserId(userId);
        if (custId == null) custId = userId;
        final long finalCustId = custId;
        final String finalKey = idempotencyKey;

        try {
            BookingDTO b = RmiClientGateway.invoke(rmi -> rmi.createBooking(finalCustId, tripId, seatIds, finalKey));
            return ResponseEntity.ok(ApiResponse.success("Tạo đơn đặt vé thành công!", b));
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(ResponseCode.SEAT_UNAVAILABLE, cause.getMessage()));
        }
    }

    @GetMapping("/bookings/lookup")
    public ResponseEntity<ApiResponse<BookingDTO>> lookupBooking(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String idempotencyKey) {
        try {
            BookingDTO b = null;
            if (code != null && !code.isBlank()) {
                final String c = code.trim();
                b = RmiClientGateway.invoke(rmi -> rmi.findBookingByCode(c));
            } else if (idempotencyKey != null && !idempotencyKey.isBlank()) {
                final String k = idempotencyKey.trim();
                b = RmiClientGateway.invoke(rmi -> rmi.findBookingByIdempotencyKey(k));
            }
            if (b == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(ResponseCode.NOT_FOUND, "Không tìm thấy đơn vé phù hợp."));
            }
            return ResponseEntity.ok(ApiResponse.success("OK", b));
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, cause.getMessage()));
        }
    }

    @GetMapping("/bookings/detail")
    public ResponseEntity<ApiResponse<BookingDTO>> getBookingDetail(
            @RequestParam long bookingId,
            @RequestParam(defaultValue = "0") long userId) {
        try {
            BookingDTO b = RmiClientGateway.invoke(rmi -> rmi.findBookingById(bookingId));
            if (b == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(ResponseCode.NOT_FOUND, "Không tìm thấy đơn vé."));
            }
            if (userId > 0) {
                Long custId = userRepository.getCustomerIdByUserId(userId);
                if (custId == null) custId = userId;
                if (b.getCustomerId() != custId) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .body(ApiResponse.error(ResponseCode.FORBIDDEN, "Bạn không có quyền xem đơn vé này."));
                }
            }
            return ResponseEntity.ok(ApiResponse.success("OK", b));
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, cause.getMessage()));
        }
    }

    @GetMapping("/bookings/my")
    public ResponseEntity<ApiResponse<List<BookingDTO>>> getMyBookings(@RequestParam(defaultValue = "1") long userId) {
        Long custId = userRepository.getCustomerIdByUserId(userId);
        if (custId == null) custId = userId;
        final long finalCustId = custId;

        try {
            List<BookingDTO> list = RmiClientGateway.invoke(rmi -> rmi.getBookingHistory(finalCustId));
            return ResponseEntity.ok(ApiResponse.success("OK", list));
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, cause.getMessage()));
        }
    }

    @PostMapping("/bookings/cancel")
    public ResponseEntity<ApiResponse<Object>> cancelBooking(@RequestBody Map<String, Object> body) {
        long bookingId = ((Number) body.get("bookingId")).longValue();
        long userId = body.containsKey("userId") ? ((Number) body.get("userId")).longValue() : 1L;
        Long custId = userRepository.getCustomerIdByUserId(userId);
        if (custId == null) custId = userId;
        final long finalCustId = custId;

        try {
            boolean ok = RmiClientGateway.invoke(rmi -> rmi.cancelBooking(bookingId, finalCustId));
            if (ok) {
                return ResponseEntity.ok(ApiResponse.success("Hủy vé thành công!", null));
            } else {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error(ResponseCode.INVALID_STATE, "Không thể hủy đơn vé này"));
            }
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, cause.getMessage()));
        }
    }

    @PostMapping("/payments/create")
    public ResponseEntity<ApiResponse<PaymentDTO>> createPayment(@RequestBody Map<String, Object> body) {
        if (body.get("bookingId") == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ResponseCode.VALIDATION_ERROR, "Thiếu thông tin bookingId"));
        }
        long bookingId = ((Number) body.get("bookingId")).longValue();
        long userId = body.containsKey("userId") && body.get("userId") != null ? ((Number) body.get("userId")).longValue() : 1L;
        String method = body.get("method") != null ? String.valueOf(body.get("method")) : "QR_DIRECT";
        String notifyEmail = body.get("notifyEmail") != null ? String.valueOf(body.get("notifyEmail")).trim() : null;
        Long custId = userRepository.getCustomerIdByUserId(userId);
        if (custId == null) custId = userId;
        final long finalCustId = custId;

        try {
            PaymentDTO pay = RmiClientGateway.invoke(rmi -> rmi.createPayment(bookingId, finalCustId, method, notifyEmail));
            String targetEmail = RmiClientGateway.invoke(rmi -> rmi.resolveNotifyEmail(finalCustId, notifyEmail));
            if ("PAY_ON_BOARD".equalsIgnoreCase(pay.getProvider())) {
                String msg = (targetEmail != null && !targetEmail.isBlank())
                        ? "Đặt chỗ thành công! Đã gửi xác nhận tới " + targetEmail
                        : "Đặt chỗ thành công! Bạn sẽ thanh toán khi lên xe.";
                return ResponseEntity.ok(ApiResponse.success(msg, pay));
            }
            boolean confirm = !body.containsKey("confirmNow") || Boolean.TRUE.equals(body.get("confirmNow"));
            if (confirm) {
                final String txn = pay.getTransactionCode();
                boolean ok = RmiClientGateway.invoke(rmi -> rmi.confirmPayment(bookingId, txn, "QR_DIRECT", notifyEmail));
                if (!ok) {
                    return ResponseEntity.status(HttpStatus.CONFLICT)
                            .body(ApiResponse.error(ResponseCode.INVALID_STATE, "Không thể xác nhận thanh toán đơn vé này."));
                }
                pay.setStatus("SUCCESS");
                pay.setProvider("QR_DIRECT");
                String msg = (targetEmail != null && !targetEmail.isBlank())
                        ? "Thanh toán QR thành công! Đã gửi vé về " + targetEmail
                        : "Thanh toán QR thành công! Đã xuất vé điện tử.";
                return ResponseEntity.ok(ApiResponse.success(msg, pay));
            }
            return ResponseEntity.ok(ApiResponse.success("Đã tạo mã QR thanh toán!", pay));
        } catch (Exception e) {
            return mapPaymentException(e);
        }
    }

    @PostMapping("/payments/confirm-qr")
    public ResponseEntity<ApiResponse<Object>> confirmQrPayment(@RequestBody Map<String, Object> body) {
        if (body.get("bookingId") == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ResponseCode.VALIDATION_ERROR, "Thiếu thông tin bookingId"));
        }
        long bookingId = ((Number) body.get("bookingId")).longValue();
        long userId = body.containsKey("userId") && body.get("userId") != null ? ((Number) body.get("userId")).longValue() : 1L;
        String txnCode = body.get("transactionCode") != null ? String.valueOf(body.get("transactionCode")).trim()
                : ("QR-" + System.currentTimeMillis() + "-" + bookingId);
        String notifyEmail = body.get("notifyEmail") != null ? String.valueOf(body.get("notifyEmail")).trim() : null;
        Long custId = userRepository.getCustomerIdByUserId(userId);
        if (custId == null) custId = userId;
        final long finalCustId = custId;

        try {
            boolean ok = RmiClientGateway.invoke(rmi ->
                    rmi.confirmPaymentForCustomer(bookingId, finalCustId, txnCode, "QR_DIRECT", notifyEmail));
            if (!ok) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(ApiResponse.error(ResponseCode.INVALID_STATE, "Không thể xác nhận thanh toán QR."));
            }
            String targetEmail = RmiClientGateway.invoke(rmi -> rmi.resolveNotifyEmail(finalCustId, notifyEmail));
            String msg = (targetEmail != null && !targetEmail.isBlank())
                    ? "Thanh toán QR thành công! Đã gửi vé điện tử tới " + targetEmail
                    : "Xác nhận thanh toán QR thành công!";
            java.util.Map<String, Object> data = new java.util.HashMap<>();
            data.put("bookingId", bookingId);
            data.put("transactionCode", txnCode);
            data.put("status", "SUCCESS");
            data.put("provider", "QR_DIRECT");
            if (targetEmail != null) data.put("sentEmail", targetEmail);
            return ResponseEntity.ok(ApiResponse.success(msg, data));
        } catch (Exception e) {
            return mapPaymentObjectException(e);
        }
    }

    @PostMapping("/payments/pay-on-board")
    public ResponseEntity<ApiResponse<PaymentDTO>> payOnBoard(@RequestBody Map<String, Object> body) {
        if (body.get("bookingId") == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ResponseCode.VALIDATION_ERROR, "Thiếu thông tin bookingId"));
        }
        long bookingId = ((Number) body.get("bookingId")).longValue();
        long userId = body.containsKey("userId") && body.get("userId") != null ? ((Number) body.get("userId")).longValue() : 1L;
        String notifyEmail = body.get("notifyEmail") != null ? String.valueOf(body.get("notifyEmail")).trim() : null;
        Long custId = userRepository.getCustomerIdByUserId(userId);
        if (custId == null) custId = userId;
        final long finalCustId = custId;

        try {
            PaymentDTO pay = RmiClientGateway.invoke(rmi -> rmi.createPayment(bookingId, finalCustId, "PAY_ON_BOARD", notifyEmail));
            String targetEmail = RmiClientGateway.invoke(rmi -> rmi.resolveNotifyEmail(finalCustId, notifyEmail));
            if (targetEmail != null && !targetEmail.isBlank()) {
                pay.setPaymentUrl("EMAIL:" + targetEmail);
            }
            String msg = (targetEmail != null && !targetEmail.isBlank())
                    ? "Đặt vé thành công! Đã gửi xác nhận tới " + targetEmail
                    : "Đặt vé thành công! Quý khách thanh toán trực tiếp khi lên xe.";
            return ResponseEntity.ok(ApiResponse.success(msg, pay));
        } catch (Exception e) {
            return mapPaymentException(e);
        }
    }

    private ResponseEntity<ApiResponse<PaymentDTO>> mapPaymentException(Exception e) {
        Throwable cause = RmiClientGateway.unwrap(e);
        if (cause instanceof SecurityException) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error(ResponseCode.FORBIDDEN, cause.getMessage()));
        }
        if (cause instanceof IllegalArgumentException) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(ResponseCode.NOT_FOUND, cause.getMessage()));
        }
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error(ResponseCode.INVALID_STATE, cause.getMessage()));
    }

    private ResponseEntity<ApiResponse<Object>> mapPaymentObjectException(Exception e) {
        Throwable cause = RmiClientGateway.unwrap(e);
        if (cause instanceof SecurityException) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error(ResponseCode.FORBIDDEN, cause.getMessage()));
        }
        if (cause instanceof IllegalArgumentException) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(ResponseCode.NOT_FOUND, cause.getMessage()));
        }
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error(ResponseCode.INVALID_STATE, cause.getMessage()));
    }
}
