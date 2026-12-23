package com.bus.spring.controller;

import com.bus.common.dto.UserDTO;
import com.bus.common.enums.Role;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.ResponseCode;
import com.bus.common.rmi.RmiActivityLog;
import com.bus.common.rmi.RmiClientGateway;
import com.bus.server.rmi.RmiServerManager;
import com.bus.spring.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.rmi.RemoteException;
import java.util.Map;

/**
 * Web Gateway cho xác thực — kiểm tra NGHIÊM NGẶT địa chỉ IP & cổng Java RMI thật
 * trước khi đăng nhập/đăng ký. Không fallback về 127.0.0.1 hay stub cũ nếu sai IP.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private String resolveClientIp(HttpServletRequest req) {
        if (req == null) return "unknown";
        String ip = req.getRemoteAddr();
        if (ip == null || ip.isBlank()) return "unknown";
        if ("0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)) {
            return "127.0.0.1";
        }
        return ip;
    }

    private int parseRmiPort(Object rawPort) {
        if (rawPort == null || String.valueOf(rawPort).isBlank()) {
            return ProtocolConstants.RMI_REGISTRY_PORT;
        }
        try {
            if (rawPort instanceof Number) {
                return ((Number) rawPort).intValue();
            }
            return Integer.parseInt(String.valueOf(rawPort).trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private boolean isLocalTarget(String targetHost) {
        if ("127.0.0.1".equals(targetHost) || "localhost".equalsIgnoreCase(targetHost)) return true;
        String realLocal = RmiServerManager.getServerLanIp();
        if (realLocal != null && realLocal.equalsIgnoreCase(targetHost)) return true;
        for (Map<String, Object> ni : RmiServerManager.detectAllNetworkInterfaces()) {
            if (targetHost.equalsIgnoreCase(String.valueOf(ni.get("ip")))) return true;
        }
        return false;
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<UserDTO>> login(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        String clientIp = resolveClientIp(request);
        String serverHost = body != null && body.get("serverHost") != null
                ? String.valueOf(body.get("serverHost")).trim() : "";
        int rmiPort = parseRmiPort(body != null ? body.get("rmiPort") : null);
        String u = body != null && body.get("username") != null ? String.valueOf(body.get("username")).trim() : "";
        String p = body != null && body.get("password") != null ? String.valueOf(body.get("password")) : "";

        if (!RmiClientGateway.isValidHost(serverHost)) {
            RmiActivityLog.server().record("loginCheck",
                    "Chặn đăng nhập: IP Server không hợp lệ ('" + serverHost + "')",
                    clientIp, "ERROR", 0);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(ResponseCode.VALIDATION_ERROR,
                            "Vui lòng nhập đúng địa chỉ IP Server thật (không được để trống hoặc sai định dạng)!"));
        }
        if (rmiPort <= 0 || rmiPort > 65535) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(ResponseCode.VALIDATION_ERROR,
                            "Cổng Java RMI không hợp lệ (phải từ 1 đến 65535)!"));
        }

        long t0 = System.currentTimeMillis();
        try {
            UserDTO user = RmiClientGateway.invokeStrict(serverHost, rmiPort, rmi -> rmi.login(u, p));
            long ms = System.currentTimeMillis() - t0;
            if (user != null) {
                RmiActivityLog.server().record("webLogin",
                        "Xác thực thành công '" + u + "' (" + user.getRole() + ") tới rmi://" + serverHost + ":" + rmiPort,
                        clientIp, "OK", ms);
                return ResponseEntity.ok()
                        .header("X-Verified-Rmi-Server", serverHost + ":" + rmiPort)
                        .header("X-Client-Real-Ip", clientIp)
                        .body(ApiResponse.success(
                                "Đăng nhập thành công qua " + serverHost + ":" + rmiPort + " (IP máy bạn: " + clientIp + ")",
                                user));
            } else {
                RmiActivityLog.server().record("webLogin",
                        "Sai thông tin đăng nhập '" + u + "' tại rmi://" + serverHost + ":" + rmiPort,
                        clientIp, "ERROR", ms);
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(ApiResponse.error(ResponseCode.UNAUTHORIZED,
                                "Sai tên đăng nhập hoặc mật khẩu trên Server " + serverHost + ":" + rmiPort + "!"));
            }
        } catch (RemoteException e) {
            long ms = System.currentTimeMillis() - t0;
            Throwable cause = RmiClientGateway.unwrap(e);
            if (cause instanceof RemoteException) {
                if (isLocalTarget(serverHost)) {
                    RmiActivityLog.server().record("loginCheck",
                            "Kết nối RMI thất bại tới " + serverHost + ":" + rmiPort + " — " + cause.getMessage(),
                            clientIp, "ERROR", ms);
                } else {
                    RmiActivityLog.server().record("loginCheck",
                            "Không kết nối được Server đích " + serverHost + ":" + rmiPort,
                            clientIp, "ERROR", ms);
                }
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(ApiResponse.error(ResponseCode.SERVER_ERROR, cause.getMessage()));
            }
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error(ResponseCode.UNAUTHORIZED, cause.getMessage()));
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error(ResponseCode.UNAUTHORIZED, cause.getMessage()));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserDTO>> register(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        String clientIp = resolveClientIp(request);
        String serverHost = body != null && body.get("serverHost") != null
                ? String.valueOf(body.get("serverHost")).trim() : "";
        int rmiPort = parseRmiPort(body != null ? body.get("rmiPort") : null);

        if (!RmiClientGateway.isValidHost(serverHost)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(ResponseCode.VALIDATION_ERROR,
                            "Vui lòng nhập đúng địa chỉ IP Server thật trước khi đăng ký!"));
        }
        if (rmiPort <= 0 || rmiPort > 65535) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(ResponseCode.VALIDATION_ERROR,
                            "Cổng Java RMI không hợp lệ (phải từ 1 đến 65535)!"));
        }

        String u = (String) body.get("username");
        String p = (String) body.get("password");
        String fn = (String) body.getOrDefault("fullName", u);
        String em = (String) body.getOrDefault("email", "");
        String ph = (String) body.getOrDefault("phone", "");
        String rStr = (String) body.getOrDefault("role", "CUSTOMER");
        Role role;
        try {
            role = Role.valueOf(rStr);
        } catch (Exception ignored) {
            role = Role.CUSTOMER;
        }
        final Role finalRole = role;

        long t0 = System.currentTimeMillis();
        try {
            UserDTO user = RmiClientGateway.invokeStrict(serverHost, rmiPort,
                    rmi -> rmi.register(u, p, em, ph, finalRole, fn));
            RmiActivityLog.server().record("webRegister",
                    "Đăng ký thành công '" + u + "' (" + finalRole + ") trên rmi://" + serverHost + ":" + rmiPort,
                    clientIp, "OK", System.currentTimeMillis() - t0);
            return ResponseEntity.ok()
                    .header("X-Verified-Rmi-Server", serverHost + ":" + rmiPort)
                    .header("X-Client-Real-Ip", clientIp)
                    .body(ApiResponse.success("Đăng ký thành công qua " + serverHost + ":" + rmiPort + "!", user));
        } catch (RemoteException e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            if (cause instanceof RemoteException) {
                RmiActivityLog.server().record("registerCheck",
                        "Không kết nối được Server đích " + serverHost + ":" + rmiPort + " khi đăng ký",
                        clientIp, "ERROR", System.currentTimeMillis() - t0);
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(ApiResponse.error(ResponseCode.SERVER_ERROR, cause.getMessage()));
            }
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.DUPLICATE, cause.getMessage()));
        } catch (Exception e) {
            Throwable cause = RmiClientGateway.unwrap(e);
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ResponseCode.DUPLICATE, cause.getMessage()));
        }
    }
}
