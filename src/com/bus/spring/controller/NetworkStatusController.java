package com.bus.spring.controller;

import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.rmi.RmiActivityLog;
import com.bus.common.rmi.RmiClientGateway;
import com.bus.server.config.DatabaseConfig;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.network.ClientManager;
import com.bus.server.rmi.RmiServerManager;
import com.bus.server.rmi.sync.SyncContext;
import com.bus.spring.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST API giám sát mạng LAN, gọi kiểm thử Java RMI trực tiếp và dữ liệu SQL tổng quan.
 */
@RestController
@RequestMapping("/api")
public class NetworkStatusController {

    private String resolveClientIp(HttpServletRequest req) {
        if (req == null) return "unknown";
        String ip = req.getRemoteAddr();
        if (ip == null || ip.isBlank()) return "unknown";
        if ("0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)) {
            return "127.0.0.1";
        }
        return ip;
    }

    @GetMapping("/network/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getNetworkStatus(HttpServletRequest request) {
        Map<String, Object> info = new LinkedHashMap<>();
        List<Map<String, Object>> interfaces = RmiServerManager.detectAllNetworkInterfaces();
        String localIp = RmiServerManager.getServerLanIp();
        if (localIp != null && !localIp.isBlank()) {
            SyncContext.setLocalIp(localIp);
        } else {
            localIp = "";
        }
        int rmiPort = SyncContext.getLocalPort();
        String peerHost = SyncContext.getPeerHost();
        int peerPort = SyncContext.getPeerPort();
        boolean peerConfigured = peerHost != null && !peerHost.isBlank() && peerPort > 0;

        info.put("nodeId", SyncContext.getLocalNodeId());
        info.put("localIp", localIp);
        info.put("hasRealLanIp", !localIp.isBlank());
        info.put("clientIp", resolveClientIp(request));
        info.put("interfaces", interfaces);
        info.put("httpPort", 8080);
        info.put("tcpPort", ProtocolConstants.DEFAULT_PORT);
        info.put("udpPort", ProtocolConstants.AUDIO_PORT);
        info.put("rmiPort", rmiPort);
        info.put("peerConfigured", peerConfigured);
        info.put("peerHost", peerConfigured ? peerHost : "");
        info.put("peerPort", peerConfigured ? peerPort : 0);
        info.put("peerOnline", peerConfigured && isTcpReachable(peerHost, peerPort, 400));
        info.put("tcpClientsOnline", ClientManager.getOnlineCount());
        info.put("onlineUsers", ClientManager.getOnlineUsers());

        long dbStart = System.currentTimeMillis();
        boolean dbOk = false;
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("SELECT 1");
            dbOk = true;
        } catch (Exception ignored) {}
        info.put("dbEngine", "MySQL (XAMPP)");
        info.put("dbTarget", DatabaseConfig.getDbPath());
        info.put("dbOnline", dbOk);
        info.put("dbLatencyMs", System.currentTimeMillis() - dbStart);
        info.put("lanWebUrl", !localIp.isBlank() ? "http://" + localIp + ":8080/index.html" : "");
        info.put("rmiUrl", !localIp.isBlank() ? "rmi://" + localIp + ":" + rmiPort + "/" + ProtocolConstants.RMI_SERVICE_NAME : "");

        return ResponseEntity.ok(ApiResponse.success("OK", info));
    }

    /**
     * Thực hiện lời gọi Java RMI Client thực tế tới Registry host:port (dùng test 2 máy LAN).
     */
    @GetMapping("/network/rmi-test")
    public ResponseEntity<ApiResponse<Map<String, Object>>> testRmiCall(
            @RequestParam(required = false) String host,
            @RequestParam(required = false) Integer port) {
        String targetHost = (host != null && !host.isBlank()) ? host.trim() : SyncContext.getLocalIp();
        int targetPort = (port != null && port > 0) ? port : SyncContext.getLocalPort();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("targetUrl", "rmi://" + targetHost + ":" + targetPort + "/" + ProtocolConstants.RMI_SERVICE_NAME);

        long start = System.currentTimeMillis();
        try {
            Registry reg = LocateRegistry.getRegistry(targetHost, targetPort);
            com.bus.common.rmi.IBusBookingRmiService svc =
                    (com.bus.common.rmi.IBusBookingRmiService) reg.lookup(ProtocolConstants.RMI_SERVICE_NAME);
            String pong = svc.ping();
            String serverInfo = svc.getServerInfo();
            List<?> routes = svc.getAllRoutes();
            List<?> buses = svc.getAllBuses();
            List<?> trips = svc.getAllTrips();
            Map<String, Object> stats = svc.getDashboardStats();

            out.put("connected", true);
            out.put("latencyMs", System.currentTimeMillis() - start);
            out.put("ping", pong);
            out.put("serverInfo", serverInfo);
            out.put("routesCount", routes != null ? routes.size() : 0);
            out.put("busesCount", buses != null ? buses.size() : 0);
            out.put("tripsCount", trips != null ? trips.size() : 0);
            out.put("stats", stats);
            return ResponseEntity.ok(ApiResponse.success("Gọi Java RMI thành công!", out));
        } catch (Exception e) {
            out.put("connected", false);
            out.put("latencyMs", System.currentTimeMillis() - start);
            out.put("error", e.getMessage());
            return ResponseEntity.ok(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.SERVER_ERROR,
                    "Không kết nối được RMI tại " + targetHost + ":" + targetPort + " — " + e.getMessage()));
        }
    }

    /**
     * Dữ liệu tổng quan thực tế từ SQL cho trang chủ (không hardcode tuyến/giá/hotline).
     */
    @GetMapping("/public/overview")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPublicOverview() {
        Map<String, Object> data = new LinkedHashMap<>();
        List<Map<String, Object>> featuredTrips = new ArrayList<>();
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM routes")) {
                data.put("routeCount", rs.next() ? rs.getInt(1) : 0);
            }
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM trips WHERE status != 'CANCELLED'")) {
                data.put("tripCount", rs.next() ? rs.getInt(1) : 0);
            }
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM buses WHERE status = 'ACTIVE'")) {
                data.put("busCount", rs.next() ? rs.getInt(1) : 0);
            }
            data.put("pickupCount", 0);
            try (ResultSet rs = stmt.executeQuery("SELECT phone, email FROM users WHERE role = 'ADMIN' ORDER BY user_id ASC LIMIT 1")) {
                if (rs.next()) {
                    data.put("hotline", rs.getString("phone"));
                    data.put("supportEmail", rs.getString("email"));
                }
            }
            String topSql = "SELECT t.trip_id, r.departure, r.destination, b.bus_type, b.total_seats, t.ticket_price, t.departure_time, " +
                    "(SELECT COUNT(*) FROM trip_seat_status tss WHERE tss.trip_id = t.trip_id AND tss.status = 'AVAILABLE') AS avail " +
                    "FROM trips t JOIN routes r ON t.route_id = r.route_id JOIN buses b ON t.bus_id = b.bus_id " +
                    "WHERE t.status != 'CANCELLED' ORDER BY t.departure_time ASC LIMIT 4";
            try (ResultSet rs = stmt.executeQuery(topSql)) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("tripId", rs.getLong("trip_id"));
                    row.put("departure", rs.getString("departure"));
                    row.put("destination", rs.getString("destination"));
                    row.put("busType", rs.getString("bus_type"));
                    row.put("ticketPrice", rs.getBigDecimal("ticket_price"));
                    row.put("departureTime", rs.getString("departure_time"));
                    row.put("availableSeats", rs.getInt("avail"));
                    featuredTrips.add(row);
                }
            }
            data.put("featuredTrips", featuredTrips);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return ResponseEntity.ok(ApiResponse.success("OK", data));
    }

    /**
     * Danh sách tài khoản hỗ trợ Chat thực tế từ SQL (không hardcode receiverId=1).
     */
    @GetMapping("/chat/contacts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getChatContacts() {
        List<Map<String, Object>> list = new ArrayList<>();
        String sql = "SELECT u.user_id, u.username, u.role, COALESCE(c.full_name, d.full_name, u.username) AS full_name, u.phone " +
                "FROM users u LEFT JOIN customers c ON u.user_id = c.user_id LEFT JOIN drivers d ON u.user_id = d.user_id " +
                "WHERE u.status = 'ACTIVE' ORDER BY FIELD(u.role,'ADMIN','DRIVER','CUSTOMER'), u.user_id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("userId", rs.getLong("user_id"));
                row.put("username", rs.getString("username"));
                row.put("role", rs.getString("role"));
                row.put("fullName", rs.getString("full_name"));
                row.put("phone", rs.getString("phone"));
                list.add(row);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return ResponseEntity.ok(ApiResponse.success("OK", list));
    }

    /**
     * Danh sách tài xế thực tế (driver_id) từ bảng drivers trong MySQL để Admin phân công chuyến.
     */
    @GetMapping("/admin/drivers")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getDrivers() {
        List<Map<String, Object>> list = new ArrayList<>();
        String sql = "SELECT d.driver_id, d.user_id, d.full_name, d.license_number, d.license_type, u.phone " +
                "FROM drivers d JOIN users u ON d.user_id = u.user_id WHERE d.employment_status = 'ACTIVE' ORDER BY d.driver_id ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("driverId", rs.getLong("driver_id"));
                row.put("userId", rs.getLong("user_id"));
                row.put("fullName", rs.getString("full_name"));
                row.put("licenseNumber", rs.getString("license_number"));
                row.put("licenseType", rs.getString("license_type"));
                row.put("phone", rs.getString("phone"));
                list.add(row);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return ResponseEntity.ok(ApiResponse.success("OK", list));
    }

    /**
     * Lấy dữ liệu tuyến/chuyến/xe trực tiếp từ bất kỳ Server nào qua Java RMI (IP LAN) để hiển thị ngay trên giao diện Client.
     */
    @GetMapping("/network/activity-logs")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getActivityLogs(
            @RequestParam(required = false) String host,
            @RequestParam(defaultValue = "1099") int port,
            @RequestParam(defaultValue = "0") long afterId) {
        String ip = (host != null && !host.isBlank()) ? host.trim() : RmiServerManager.getServerLanIp();
        if (ip == null || ip.isBlank()) {
            ip = "127.0.0.1";
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("host", ip);
        out.put("port", port);
        if (!RmiClientGateway.isValidHost(ip)) {
            out.put("connected", false);
            out.put("logs", new ArrayList<>());
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.VALIDATION_ERROR,
                    "IP không hợp lệ: " + ip));
        }
        if (!isTcpReachable(ip, port, 1200)) {
            out.put("connected", false);
            out.put("logs", new ArrayList<>());
            return ResponseEntity.ok(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.SERVER_ERROR,
                    "Không kết nối được RMI tại " + ip + ":" + port));
        }
        try {
            Registry reg = LocateRegistry.getRegistry(ip, port);
            com.bus.common.rmi.IBusBookingRmiService svc =
                    (com.bus.common.rmi.IBusBookingRmiService) reg.lookup(ProtocolConstants.RMI_SERVICE_NAME);
            List<Map<String, Object>> logs = svc.getRecentActivityLogs(afterId);
            out.put("connected", true);
            out.put("logs", logs != null ? logs : new ArrayList<>());
            return ResponseEntity.ok(ApiResponse.success("OK", out));
        } catch (Exception e) {
            out.put("connected", false);
            out.put("logs", new ArrayList<>());
            return ResponseEntity.ok(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.SERVER_ERROR,
                    "Lỗi đọc nhật ký RMI: " + e.getMessage()));
        }
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/network/activity-logs")
    public ResponseEntity<ApiResponse<Object>> clearActivityLogs(
            @RequestParam(required = false) String host,
            @RequestParam(defaultValue = "1099") int port) {
        String ip = (host != null && !host.isBlank()) ? host.trim() : "127.0.0.1";
        try {
            if (isTcpReachable(ip, port, 1200)) {
                Registry reg = LocateRegistry.getRegistry(ip, port);
                com.bus.common.rmi.IBusBookingRmiService svc =
                        (com.bus.common.rmi.IBusBookingRmiService) reg.lookup(ProtocolConstants.RMI_SERVICE_NAME);
                svc.clearActivityLogs();
            }
            return ResponseEntity.ok(ApiResponse.success("Đã xóa nhật ký hiển thị trên " + ip + ":" + port, null));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.SERVER_ERROR, e.getMessage()));
        }
    }

    @GetMapping("/network/rmi-gateway")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRmiGatewayStatus() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("targetHost", com.bus.common.rmi.RmiClientGateway.getTargetHost());
        out.put("targetPort", com.bus.common.rmi.RmiClientGateway.getTargetPort());
        out.put("targetUrl", com.bus.common.rmi.RmiClientGateway.getTargetUrl());
        long t0 = System.currentTimeMillis();
        try {
            String pong = com.bus.common.rmi.RmiClientGateway.invoke(com.bus.common.rmi.IBusBookingRmiService::ping);
            out.put("connected", true);
            out.put("latencyMs", Math.max(1, System.currentTimeMillis() - t0));
            out.put("ping", pong);
            return ResponseEntity.ok(ApiResponse.success("Web Gateway đang kết nối qua Java RMI!", out));
        } catch (Exception e) {
            out.put("connected", false);
            out.put("latencyMs", Math.max(1, System.currentTimeMillis() - t0));
            out.put("error", com.bus.common.rmi.RmiClientGateway.unwrap(e).getMessage());
            return ResponseEntity.ok(ApiResponse.error(com.bus.common.protocol.ResponseCode.SERVER_ERROR,
                    "RMI Gateway chưa kết nối: " + out.get("error")));
        }
    }

    @PostMapping("/network/rmi-target")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateRmiTarget(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        String clientIp = resolveClientIp(request);
        String host = body != null && body.get("host") != null ? String.valueOf(body.get("host")).trim() : "";
        int rmiPort = ProtocolConstants.RMI_REGISTRY_PORT;
        if (body != null && body.get("rmiPort") != null && !String.valueOf(body.get("rmiPort")).isBlank()) {
            try {
                rmiPort = Integer.parseInt(String.valueOf(body.get("rmiPort")).trim());
            } catch (NumberFormatException ignored) {
                return ResponseEntity.badRequest().body(ApiResponse.error(
                        com.bus.common.protocol.ResponseCode.VALIDATION_ERROR, "Cổng RMI không hợp lệ!"));
            }
        }
        if (!RmiClientGateway.isValidHost(host) || rmiPort <= 0 || rmiPort > 65535) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.VALIDATION_ERROR,
                    "Địa chỉ IP thật hoặc cổng RMI không hợp lệ (ví dụ không được trống hoặc sai định dạng)!"));
        }

        String targetUrl = "rmi://" + host + ":" + rmiPort + "/" + ProtocolConstants.RMI_SERVICE_NAME;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("targetHost", host);
        out.put("targetPort", rmiPort);
        out.put("targetUrl", targetUrl);
        out.put("clientIp", clientIp);

        long t0 = System.currentTimeMillis();
        if (!isTcpReachable(host, rmiPort, 1800)) {
            out.put("connected", false);
            out.put("latencyMs", Math.max(1, System.currentTimeMillis() - t0));
            out.put("error", "Cổng RMI " + rmiPort + " tại " + host + " không phản hồi (sai IP, chưa bật Server hoặc bị Firewall chặn).");
            RmiActivityLog.server().record("connectCheck",
                    "Kiểm tra thất bại tới " + host + ":" + rmiPort + " (không phản hồi)",
                    clientIp, "ERROR", Math.max(1, System.currentTimeMillis() - t0));
            return ResponseEntity.ok(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.SERVER_ERROR, String.valueOf(out.get("error"))));
        }

        try {
            Registry reg = LocateRegistry.getRegistry(host, rmiPort);
            com.bus.common.rmi.IBusBookingRmiService svc =
                    (com.bus.common.rmi.IBusBookingRmiService) reg.lookup(ProtocolConstants.RMI_SERVICE_NAME);
            String pong = svc.ping();
            String serverInfo = svc.getServerInfo();
            RmiClientGateway.setTarget(host, rmiPort);
            long ms = Math.max(1, System.currentTimeMillis() - t0);
            out.put("connected", true);
            out.put("latencyMs", ms);
            out.put("ping", pong);
            out.put("serverInfo", serverInfo);
            RmiActivityLog.server().record("connectCheck",
                    "Xác minh thành công kết nối Java RMI tới " + host + ":" + rmiPort,
                    clientIp, "OK", ms);
            return ResponseEntity.ok(ApiResponse.success("Đã kết nối Java RMI tới " + host + ":" + rmiPort, out));
        } catch (Exception e) {
            long ms = Math.max(1, System.currentTimeMillis() - t0);
            out.put("connected", false);
            out.put("latencyMs", ms);
            out.put("error", e.getMessage());
            RmiActivityLog.server().record("connectCheck",
                    "Lỗi tra cứu RMI tại " + host + ":" + rmiPort,
                    clientIp, "ERROR", ms);
            return ResponseEntity.ok(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.SERVER_ERROR,
                    "Lỗi tra cứu RMI tại " + host + ":" + rmiPort + " — " + e.getMessage()));
        }
    }

    @GetMapping("/network/rmi-data")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRemoteRmiData(
            @RequestParam String host,
            @RequestParam(defaultValue = "1099") int port) {
        String ip = host.trim();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("host", ip);
        out.put("port", port);

        long start = System.currentTimeMillis();
        if (!isTcpReachable(ip, port, 1800)) {
            out.put("connected", false);
            out.put("latencyMs", System.currentTimeMillis() - start);
            out.put("error", "Cổng RMI " + port + " tại " + ip + " không phản hồi (chưa bật Server hoặc Firewall chặn).");
            return ResponseEntity.ok(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.SERVER_ERROR,
                    String.valueOf(out.get("error"))));
        }
        try {
            Registry reg = LocateRegistry.getRegistry(ip, port);
            com.bus.common.rmi.IBusBookingRmiService svc =
                    (com.bus.common.rmi.IBusBookingRmiService) reg.lookup(ProtocolConstants.RMI_SERVICE_NAME);
            out.put("connected", true);
            out.put("latencyMs", Math.max(1, System.currentTimeMillis() - start));
            out.put("serverInfo", svc.getServerInfo());
            out.put("routes", svc.getAllRoutes());
            out.put("trips", svc.getAllTrips());
            out.put("buses", svc.getAllBuses());
            out.put("stats", svc.getDashboardStats());
            return ResponseEntity.ok(ApiResponse.success("Đã lấy dữ liệu từ Server " + ip + ":" + port + " qua Java RMI!", out));
        } catch (Exception e) {
            out.put("connected", false);
            out.put("latencyMs", System.currentTimeMillis() - start);
            out.put("error", e.getMessage());
            return ResponseEntity.ok(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.SERVER_ERROR,
                    "Lỗi gọi RMI tới " + ip + ":" + port + " — " + e.getMessage()));
        }
    }

    /**
     * Kiểm tra tổng hợp cả 3 giao thức (TCP PING 8888 + Java RMI 1099 + HTTP 8080) tới IP bất kỳ (Máy A / Máy B).
     */
    @GetMapping("/network/probe")
    public ResponseEntity<ApiResponse<Map<String, Object>>> probeServer(
            @RequestParam String host,
            @RequestParam(defaultValue = "8080") int httpPort,
            @RequestParam(defaultValue = "8888") int tcpPort,
            @RequestParam(defaultValue = "1099") int rmiPort) {
        String ip = host != null ? host.trim() : "";
        if (!RmiClientGateway.isValidHost(ip)) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.VALIDATION_ERROR,
                    "Địa chỉ IP / hostname không hợp lệ: '" + ip + "'"));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("host", ip);
        result.put("httpPort", httpPort);
        result.put("tcpPort", tcpPort);
        result.put("rmiPort", rmiPort);

        // 1. TCP Socket JSON PING
        Map<String, Object> tcp = new LinkedHashMap<>();
        long t0 = System.currentTimeMillis();
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, tcpPort), 2500);
            s.setSoTimeout(2500);
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            w.write("{\"requestId\":\"probe-" + t0 + "\",\"action\":\"PING\",\"data\":{}}\n");
            w.flush();
            String resp = r.readLine();
            tcp.put("online", resp != null && !resp.isBlank());
            tcp.put("latencyMs", Math.max(1, System.currentTimeMillis() - t0));
            tcp.put("reply", resp != null ? (resp.length() > 120 ? resp.substring(0, 120) : resp) : "");
        } catch (Exception e) {
            tcp.put("online", false);
            tcp.put("latencyMs", System.currentTimeMillis() - t0);
            tcp.put("error", e.getMessage());
        }
        result.put("tcp", tcp);

        // 2. Java RMI Lookup + Ping + Data counts (pre-check TCP 1.8s để không bị treo khi Máy B offline!)
        Map<String, Object> rmi = new LinkedHashMap<>();
        long r0 = System.currentTimeMillis();
        if (!isTcpReachable(ip, rmiPort, 1800)) {
            rmi.put("online", false);
            rmi.put("latencyMs", System.currentTimeMillis() - r0);
            rmi.put("error", "Cổng RMI " + rmiPort + " không phản hồi (chưa bật Server hoặc bị Firewall chặn)");
        } else {
            try {
                Registry reg = LocateRegistry.getRegistry(ip, rmiPort);
                com.bus.common.rmi.IBusBookingRmiService svc =
                        (com.bus.common.rmi.IBusBookingRmiService) reg.lookup(ProtocolConstants.RMI_SERVICE_NAME);
                rmi.put("online", true);
                rmi.put("latencyMs", Math.max(1, System.currentTimeMillis() - r0));
                rmi.put("ping", svc.ping());
                rmi.put("serverInfo", svc.getServerInfo());
                rmi.put("routesCount", svc.getAllRoutes() != null ? svc.getAllRoutes().size() : 0);
                rmi.put("tripsCount", svc.getAllTrips() != null ? svc.getAllTrips().size() : 0);
                rmi.put("busesCount", svc.getAllBuses() != null ? svc.getAllBuses().size() : 0);
            } catch (Exception e) {
                rmi.put("online", false);
                rmi.put("latencyMs", System.currentTimeMillis() - r0);
                rmi.put("error", e.getMessage());
            }
        }
        result.put("rmi", rmi);

        // 3. HTTP Web Server
        Map<String, Object> http = new LinkedHashMap<>();
        long h0 = System.currentTimeMillis();
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL("http://" + ip + ":" + httpPort + "/api/trips/search").openConnection();
            conn.setConnectTimeout(2500);
            conn.setReadTimeout(2500);
            int code = conn.getResponseCode();
            http.put("online", code >= 200 && code < 400);
            http.put("httpCode", code);
            http.put("latencyMs", Math.max(1, System.currentTimeMillis() - h0));
            http.put("url", "http://" + ip + ":" + httpPort + "/customer.html");
            conn.disconnect();
        } catch (Exception e) {
            http.put("online", false);
            http.put("latencyMs", System.currentTimeMillis() - h0);
            http.put("error", e.getMessage());
        }
        result.put("http", http);

        boolean anyOk = Boolean.TRUE.equals(tcp.get("online"))
                || Boolean.TRUE.equals(rmi.get("online"))
                || Boolean.TRUE.equals(http.get("online"));
        return ResponseEntity.ok(ApiResponse.success(
                anyOk ? "Đã kiểm tra kết nối tới " + ip : "Không thể kết nối tới " + ip, result));
    }

    /**
     * Cập nhật IP Server đối ứng (Máy B) ngay khi đang chạy để đồng bộ RMI 2 chiều A <-> B không cần restart.
     */
    @PostMapping("/network/peer-config")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updatePeerConfig(@RequestBody Map<String, Object> body) {
        String peerHost = body.get("peerHost") != null ? String.valueOf(body.get("peerHost")).trim() : "";
        int peerPort = body.get("peerPort") != null ? ((Number) body.get("peerPort")).intValue() : 1099;
        boolean syncNow = Boolean.TRUE.equals(body.get("syncNow"));
        if (peerHost.isEmpty() || peerPort <= 0 || peerPort > 65535) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    com.bus.common.protocol.ResponseCode.VALIDATION_ERROR, "IP hoặc cổng RMI đối ứng không hợp lệ!"));
        }
        SyncContext.setPeer(peerHost, peerPort);
        boolean synced = false;
        if (syncNow) {
            synced = com.bus.server.rmi.sync.RmiSyncClient.syncFromPeerOnStartup();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("peerHost", SyncContext.getPeerHost());
        out.put("peerPort", SyncContext.getPeerPort());
        out.put("peerOnline", isTcpReachable(peerHost, peerPort, 800));
        out.put("syncedNow", synced);
        return ResponseEntity.ok(ApiResponse.success(
                "Đã cấu hình Peer RMI: " + peerHost + ":" + peerPort + (syncNow ? (synced ? " & đồng bộ thành công!" : " (peer chưa sẵn sàng đồng bộ)") : ""),
                out));
    }

    private boolean isTcpReachable(String host, int port, int timeoutMs) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
