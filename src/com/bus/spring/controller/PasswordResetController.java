package com.bus.spring.controller;

import com.bus.common.protocol.ResponseCode;
import com.bus.server.service.PasswordResetService;
import com.bus.spring.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * API quên mật khẩu — 3 endpoint:
 *
 *  POST /api/auth/forgot-password
 *      Body: { "email": "user@example.com" }
 *      → Luôn trả SUCCESS (không tiết lộ email tồn tại hay không)
 *
 *  GET  /api/auth/reset-password/validate?token=<TOKEN>
 *      → Kiểm tra token còn hiệu lực
 *
 *  POST /api/auth/reset-password
 *      Body: { "token": "...", "newPassword": "..." }
 *      → Đặt lại mật khẩu, đánh dấu token đã dùng
 */
@RestController
@RequestMapping("/api/auth")
public class PasswordResetController {

    private final PasswordResetService resetService;

    public PasswordResetController(PasswordResetService resetService) {
        this.resetService = resetService;
    }

    // ── BƯỚC 1: Yêu cầu đặt lại mật khẩu ───────────────────────────

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@RequestBody Map<String, Object> body) {
        String email = (String) body.getOrDefault("email", "");
        if (email.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, "Email không được để trống."));
        }

        // Luôn trả SUCCESS dù email có tồn tại hay không (bảo mật)
        resetService.requestReset(email.trim());

        return ResponseEntity.ok(ApiResponse.success(
                "Nếu email này tồn tại trong hệ thống, bạn sẽ nhận được hướng dẫn đặt lại mật khẩu trong vài phút.",
                null));
    }

    // ── BƯỚC 2: Xác thực token ───────────────────────────────────────

    @GetMapping("/reset-password/validate")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> validateToken(
            @RequestParam String token) {

        if (token == null || token.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, "Token không được để trống."));
        }

        boolean valid = resetService.validateToken(token.trim());
        Map<String, Boolean> data = Map.of("valid", valid);

        if (valid) {
            return ResponseEntity.ok(ApiResponse.success("Token hợp lệ.", data));
        } else {
            return ResponseEntity.ok(ApiResponse.error(ResponseCode.INVALID_STATE,
                    "Token không hợp lệ hoặc đã hết hạn (tối đa 30 phút)."));
        }
    }

    // ── BƯỚC 3: Đặt lại mật khẩu ────────────────────────────────────

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@RequestBody Map<String, Object> body) {
        String token       = (String) body.getOrDefault("token", "");
        String newPassword = (String) body.getOrDefault("newPassword", "");

        if (token.isBlank() || newPassword.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, "token và newPassword không được để trống."));
        }

        try {
            boolean ok = resetService.resetPassword(token.trim(), newPassword);
            if (ok) {
                return ResponseEntity.ok(ApiResponse.success(
                        "Đặt lại mật khẩu thành công! Hãy đăng nhập bằng mật khẩu mới.", null));
            } else {
                return ResponseEntity.badRequest().body(ApiResponse.error(ResponseCode.INVALID_STATE,
                        "Token không hợp lệ hoặc đã hết hạn. Vui lòng yêu cầu đặt lại mật khẩu mới."));
            }
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.INVALID_STATE, e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(ResponseCode.SERVER_ERROR, "Lỗi hệ thống: " + e.getMessage()));
        }
    }
}
