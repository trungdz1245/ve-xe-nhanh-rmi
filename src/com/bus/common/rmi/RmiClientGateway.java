package com.bus.common.rmi;

import com.bus.common.protocol.ProtocolConstants;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

/**
 * Cổng kết nối Java RMI dùng chung cho Web Gateway (Spring Boot Controllers)
 * và Desktop Swing Client. Tự động cache stub, pre-check TCP nhanh (1.8s)
 * và tự kết nối lại nếu RMI Server khởi động lại hoặc đổi IP.
 */
public final class RmiClientGateway {

    private static volatile String targetHost = System.getProperty("rmi.gateway.host", "127.0.0.1");
    private static volatile int targetPort = parsePort(System.getProperty("rmi.gateway.port",
            System.getProperty("rmi.port", String.valueOf(ProtocolConstants.RMI_REGISTRY_PORT))));
    private static volatile IBusBookingRmiService cachedStub;

    private RmiClientGateway() {}

    private static int parsePort(String s) {
        try {
            int p = Integer.parseInt(s.trim());
            return (p > 0 && p <= 65535) ? p : ProtocolConstants.RMI_REGISTRY_PORT;
        } catch (Exception e) {
            return ProtocolConstants.RMI_REGISTRY_PORT;
        }
    }

    public static synchronized void setTarget(String host, int port) {
        String h = (host != null && !host.isBlank()) ? host.trim() : "127.0.0.1";
        int p = (port > 0 && port <= 65535) ? port : ProtocolConstants.RMI_REGISTRY_PORT;
        if (!h.equals(targetHost) || p != targetPort) {
            targetHost = h;
            targetPort = p;
            cachedStub = null;
        }
    }

    public static String getTargetHost() {
        return targetHost;
    }

    public static int getTargetPort() {
        return targetPort;
    }

    public static String getTargetUrl() {
        return "rmi://" + targetHost + ":" + targetPort + "/" + ProtocolConstants.RMI_SERVICE_NAME;
    }

    public static synchronized IBusBookingRmiService getService() throws RemoteException {
        return getService(targetHost, targetPort);
    }

    public static synchronized IBusBookingRmiService getService(String host, int port) throws RemoteException {
        if (host != null && !host.isBlank() && (!host.trim().equals(targetHost) || port != targetPort)) {
            setTarget(host, port);
        }
        if (cachedStub != null) {
            return cachedStub;
        }
        if (!isTcpReachable(targetHost, targetPort, 1800)) {
            throw new RemoteException("Không thể kết nối tới Java RMI Server tại " + getTargetUrl()
                    + " (chưa bật Server hoặc cổng " + targetPort + " bị chặn).");
        }
        try {
            Registry reg = LocateRegistry.getRegistry(targetHost, targetPort);
            cachedStub = (IBusBookingRmiService) reg.lookup(ProtocolConstants.RMI_SERVICE_NAME);
            return cachedStub;
        } catch (Exception e) {
            cachedStub = null;
            throw new RemoteException("Lỗi tra cứu dịch vụ RMI " + getTargetUrl() + ": " + e.getMessage(), e);
        }
    }

    public static synchronized void invalidate() {
        cachedStub = null;
    }

    /**
     * Kiểm tra định dạng IPv4 hoặc hostname hợp lệ (chặn IP rác như 999.999.999.999, khoảng trắng, chuỗi rỗng).
     */
    public static boolean isValidHost(String host) {
        if (host == null) return false;
        String h = host.trim();
        if (h.isEmpty() || h.length() > 253 || h.contains(" ")) return false;
        if ("localhost".equalsIgnoreCase(h)) return true;
        // Nếu chỉ gồm số và dấu chấm thì bắt buộc đúng 4 octet IPv4 (0..255)
        if (h.matches("^[0-9.]+$")) {
            String[] parts = h.split("\\.", -1);
            if (parts.length != 4) return false;
            for (String p : parts) {
                if (p.isEmpty() || p.length() > 3) return false;
                try {
                    int n = Integer.parseInt(p);
                    if (n < 0 || n > 255) return false;
                } catch (NumberFormatException e) {
                    return false;
                }
            }
            return true;
        }
        // Hostname chuẩn (DNS)
        return h.matches("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$");
    }

    /**
     * Thực thi NGHIÊM NGẶT trên đúng địa chỉ host:port chỉ định (dùng khi đăng nhập/đăng ký):
     * - KHÔNG fallback về 127.0.0.1 hay stub cũ của máy khác.
     * - Luôn kiểm tra TCP thật + lookup Registry thật + ping() thật trước khi gọi nghiệp vụ.
     * - Chỉ cập nhật target toàn cục khi kết nối & xác thực thành công.
     */
    public static <T> T invokeStrict(String host, int port, RmiCall<T> call) throws RemoteException {
        if (!isValidHost(host)) {
            throw new RemoteException("Địa chỉ IP / hostname không hợp lệ: '" + (host != null ? host : "") + "'");
        }
        if (port <= 0 || port > 65535) {
            throw new RemoteException("Cổng RMI không hợp lệ: " + port);
        }
        String h = host.trim();
        String url = "rmi://" + h + ":" + port + "/" + ProtocolConstants.RMI_SERVICE_NAME;
        if (!isTcpReachable(h, port, 1800)) {
            throw new RemoteException("Không kết nối được TCP tới cổng RMI " + port + " trên " + h
                    + " (sai IP, Server chưa bật hoặc Firewall đang chặn).");
        }
        try {
            Registry reg = LocateRegistry.getRegistry(h, port);
            IBusBookingRmiService svc = (IBusBookingRmiService) reg.lookup(ProtocolConstants.RMI_SERVICE_NAME);
            // Ping thật để chắc chắn đúng Java RMI Server Vé xe nhanh đang phản hồi
            svc.ping();
            T result = call.run(svc);
            synchronized (RmiClientGateway.class) {
                targetHost = h;
                targetPort = port;
                cachedStub = svc;
            }
            return result;
        } catch (RemoteException re) {
            throw re;
        } catch (Exception e) {
            throw new RemoteException("Không thể gọi dịch vụ Java RMI tại " + url + ": " + e.getMessage(), e);
        }
    }

    /**
     * Thực thi 1 lời gọi RMI; nếu stub cũ bị stale (do Server restart), tự lookup lại 1 lần.
     */
    public static <T> T invoke(RmiCall<T> call) throws RemoteException {
        try {
            return call.run(getService());
        } catch (java.rmi.ConnectException | java.rmi.NoSuchObjectException | java.rmi.ConnectIOException stale) {
            invalidate();
            return call.run(getService());
        }
    }

    /**
     * Giải nén ngoại lệ gốc được bọc trong RemoteException (để giữ nguyên mã HTTP 403/404/409).
     */
    public static Throwable unwrap(Throwable t) {
        Throwable cur = t;
        int depth = 0;
        while (cur instanceof RemoteException && cur.getCause() != null && depth < 5) {
            cur = cur.getCause();
            depth++;
        }
        return cur;
    }

    public static boolean isTcpReachable(String host, int port, int timeoutMs) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @FunctionalInterface
    public interface RmiCall<T> {
        T run(IBusBookingRmiService service) throws RemoteException;
    }
}
