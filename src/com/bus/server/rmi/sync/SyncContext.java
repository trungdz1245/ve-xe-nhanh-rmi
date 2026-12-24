package com.bus.server.rmi.sync;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Ngữ cảnh đồng bộ RMI theo từng luồng và định danh Node hiện tại (1099 hoặc 1100).
 * Giúp tách bạch luồng ghi nội bộ (cần đẩy RMI) và luồng nhận từ RMI (không đẩy ngược lại).
 */
public class SyncContext {
    private static final ThreadLocal<Boolean> APPLYING_REMOTE = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static volatile int localPort = 1099;
    private static volatile String localIp = "";
    private static volatile String peerHost = resolvePeerHost();
    private static volatile int peerPort = 0;

    private static String resolvePeerHost() {
        String prop = System.getProperty("rmi.peer.host");
        if (prop != null && !prop.isBlank()) return prop.trim();
        String env = System.getenv("RMI_PEER_HOST");
        return (env != null && !env.isBlank()) ? env.trim() : "";
    }

    public static void configureNode(int port) {
        localPort = port;
        peerHost = resolvePeerHost();
        if (peerHost.isBlank()) {
            peerPort = 0;
            return;
        }
        String propPeerPort = System.getProperty("rmi.peer.port");
        String envPeerPort = (propPeerPort != null && !propPeerPort.isBlank()) ? propPeerPort : System.getenv("RMI_PEER_PORT");
        if (envPeerPort != null && !envPeerPort.isBlank()) {
            try {
                peerPort = Integer.parseInt(envPeerPort.trim());
                return;
            } catch (NumberFormatException ignored) {}
        }
        boolean isLocal = "127.0.0.1".equals(peerHost) || "localhost".equalsIgnoreCase(peerHost);
        if (isLocal) {
            peerPort = (port == 1099) ? 1100 : 1099;
        } else {
            peerPort = 1099;
        }
    }

    public static void setLocalIp(String ip) {
        if (ip != null && !ip.isBlank()) {
            localIp = ip.trim();
        }
    }

    public static int getLocalPort() {
        return localPort;
    }

    public static String getLocalIp() {
        return localIp;
    }

    public static String getLocalNodeId() {
        return "node-" + localIp + ":" + localPort;
    }

    public static String getPeerHost() {
        return peerHost;
    }

    public static int getPeerPort() {
        return peerPort;
    }

    public static synchronized void setPeer(String host, int port) {
        if (host != null && !host.isBlank()) {
            peerHost = host.trim();
        }
        if (port > 0 && port <= 65535) {
            peerPort = port;
        }
    }

    public static boolean isApplyingRemote() {
        return Boolean.TRUE.equals(APPLYING_REMOTE.get());
    }

    public static void beginRemoteApply() {
        APPLYING_REMOTE.set(Boolean.TRUE);
    }

    public static void endRemoteApply() {
        APPLYING_REMOTE.remove();
    }

    public static String nowStr() {
        return LocalDateTime.now().format(DT_FMT);
    }

    /**
     * Mã băm SHA-256 định danh Database mà không bao giờ lộ host/port/username/password qua mạng.
     * Dùng để phân biệt 2 Server dùng chung DB vs 2 Server dùng DB riêng biệt.
     */
    public static String getDbFingerprint() {
        try {
            String raw = com.bus.server.config.DatabaseConfig.getDbPath().toLowerCase();
            if (raw.startsWith("127.0.0.1:")) raw = "localhost:" + raw.substring("127.0.0.1:".length());
            // Nếu DB nằm ở localhost của từng máy, ghép thêm localIp để phân biệt 2 DB độc lập trên 2 máy khác nhau!
            if (raw.startsWith("localhost:") && localIp != null && !localIp.isBlank()) {
                raw = localIp.toLowerCase() + "|" + raw;
            }
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", digest[i]));
            return sb.toString();
        } catch (Exception e) {
            return "unknown";
        }
    }
}
