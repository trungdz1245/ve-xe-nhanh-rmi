package com.bus.spring.controller;

import com.bus.common.dto.SeatDTO;
import com.bus.common.dto.TripDTO;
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
 * Web Gateway cho tra cứu chuyến & giữ ghế — chuyển tiếp trực tiếp qua Java RMI Server.
 */
@RestController
@RequestMapping("/api")
public class TripController {

    private final UserRepository userRepository;

    public TripController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping("/trips/search")
    public ResponseEntity<ApiResponse<List<TripDTO>>> searchTrips(
            @RequestParam(required = false) String departure,
            @RequestParam(required = false) String dep,
            @RequestParam(required = false) String destination,
            @RequestParam(required = false) String dest,
            @RequestParam(required = false) String date) {
        String from = (departure != null && !departure.isBlank()) ? departure : dep;
        String to = (destination != null && !destination.isBlank()) ? destination : dest;
        if ("all".equalsIgnoreCase(from) || "".equals(from)) from = null;
        if ("all".equalsIgnoreCase(to) || "".equals(to)) to = null;
        if ("".equals(date)) date = null;

        final String fFrom = from;
        final String fTo = to;
        final String fDate = date;
        try {
            List<TripDTO> list = RmiClientGateway.invoke(rmi -> rmi.searchTrips(fFrom, fTo, fDate));
            return ResponseEntity.ok(ApiResponse.success("OK", list));
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, cause.getMessage()));
        }
    }

    @GetMapping("/trips/seats")
    public ResponseEntity<ApiResponse<List<SeatDTO>>> getSeatMap(@RequestParam(defaultValue = "1") long tripId) {
        try {
            List<SeatDTO> seats = RmiClientGateway.invoke(rmi -> rmi.getSeatMap(tripId));
            return ResponseEntity.ok(ApiResponse.success("OK", seats));
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, cause.getMessage()));
        }
    }

    @PostMapping("/seats/hold")
    public ResponseEntity<ApiResponse<Object>> holdSeats(@RequestBody Map<String, Object> body) {
        long tripId = ((Number) body.get("tripId")).longValue();
        long custId = body.containsKey("userId") ? ((Number) body.get("userId")).longValue() : 1L;
        List<?> rawSeatIds = (List<?>) body.get("seatIds");
        List<Long> seatIds = new ArrayList<>();
        if (rawSeatIds != null) {
            for (Object obj : rawSeatIds) {
                seatIds.add(((Number) obj).longValue());
            }
        }

        Long realCustId = userRepository.getCustomerIdByUserId(custId);
        if (realCustId == null) realCustId = custId;
        final long finalCustId = realCustId;

        try {
            boolean ok = RmiClientGateway.invoke(rmi -> rmi.holdSeats(tripId, seatIds, finalCustId));
            if (ok) {
                return ResponseEntity.ok(ApiResponse.success("Giữ ghế thành công trong 5 phút!", null));
            } else {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(ApiResponse.error(ResponseCode.SEAT_UNAVAILABLE, "Một số ghế đã có người giữ hoặc đặt!"));
            }
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(ResponseCode.SEAT_UNAVAILABLE, cause.getMessage()));
        }
    }

    @PostMapping("/seats/release")
    public ResponseEntity<ApiResponse<Object>> releaseSeats(@RequestBody Map<String, Object> body) {
        long tripId = ((Number) body.get("tripId")).longValue();
        long custId = body.containsKey("userId") ? ((Number) body.get("userId")).longValue() : 1L;
        List<?> rawSeatIds = (List<?>) body.get("seatIds");
        List<Long> seatIds = new ArrayList<>();
        if (rawSeatIds != null) {
            for (Object obj : rawSeatIds) {
                seatIds.add(((Number) obj).longValue());
            }
        }

        Long realCustId = userRepository.getCustomerIdByUserId(custId);
        if (realCustId == null) realCustId = custId;
        final long finalCustId = realCustId;

        try {
            RmiClientGateway.invoke(rmi -> {
                rmi.releaseSeats(tripId, seatIds, finalCustId);
                return Boolean.TRUE;
            });
            return ResponseEntity.ok(ApiResponse.success("Đã giải phóng ghế", null));
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, cause.getMessage()));
        }
    }
}
