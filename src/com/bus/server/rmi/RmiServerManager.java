package com.bus.server.rmi;

import com.bus.common.protocol.ProtocolConstants;
import com.bus.server.rmi.sync.DataSyncServiceImpl;
import com.bus.server.rmi.sync.RmiSyncClient;
import com.bus.server.rmi.sync.SyncContext;
import shared.DataSyncService;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Quản lý vòng đời của RMI Registry và Service Object.
 * Tự động cấu hình `java.rmi.server.hostname` để các máy khác trong cùng mạng LAN
 * có thể kết nối và gọi hàm từ xa thành công.
 */
public class RmiServerManager {
    private static Registry registry;
    private static BusBookingRmiServiceImpl serviceImpl;
    private static DataSyncServiceImpl dataSyncServiceImpl;
    private static boolean isRunning = false;
    private static String serverLanIp = "";

    /**
     * Khởi động RMI Server trên cổng mặc định 1099.
     */
    public static synchronized boolean startServer() {
        return startServer(ProtocolConstants.RMI_REGISTRY_PORT);
    }

    /**
     * Khởi động RMI Server trên cổng chỉ định.
     */
    public static synchronized boolean startServer(int port) {
        if (isRunning) {
            System.out.println("[RMI Server] Đang chạy sẵn sàng tại cổng " + port);
            return true;
        }

        try {
            SyncContext.configureNode(port);

            // 1. Tự động phát hiện địa chỉ IP thật từ card mạng OS (không hardcode, không lấy loopback/ảo làm chính)
            serverLanIp = detectLanIpAddress();

            // Nếu người dùng chưa truyền -Djava.rmi.server.hostname thì tự động gán bằng IP thật (nếu có)
            String existingHostname = System.getProperty("java.rmi.server.hostname");
            if (existingHostname == null || existingHostname.trim().isEmpty() || "localhost".equalsIgnoreCase(existingHostname)) {
                if (serverLanIp != null && !serverLanIp.isBlank()) {
                    System.setProperty("java.rmi.server.hostname", serverLanIp);
                }
            } else {
                serverLanIp = existingHostname.trim();
            }
            SyncContext.setLocalIp(serverLanIp != null ? serverLanIp : "");

            System.out.println("==========================================================");
            System.out.println("   HỆ THỐNG ĐẶT VÉ XE KHÁCH - JAVA RMI SERVER (PORT " + port + ")   ");
            System.out.println("==========================================================");
            System.out.println("[RMI Server] Địa chỉ IP LAN máy chủ: " + serverLanIp);
            System.out.println("[RMI Server] Cấu hình java.rmi.server.hostname = " + System.getProperty("java.rmi.server.hostname"));

            // 2. Khởi tạo hoặc lấy Registry tại cổng chỉ định
            try {
                registry = LocateRegistry.createRegistry(port);
                System.out.println("[RMI Server] Đã tạo mới RMI Registry tại cổng " + port);
            } catch (Exception e) {
                // Nếu Registry đã tồn tại trên cổng đó
                registry = LocateRegistry.getRegistry(port);
                System.out.println("[RMI Server] Sử dụng RMI Registry hiện hữu tại cổng " + port);
            }

            // 3. Khởi tạo đối tượng Remote Implementation trên cùng cổng cố định để không bị Firewall chặn cổng ngẫu nhiên
            serviceImpl = new BusBookingRmiServiceImpl(port);
            registry.rebind(ProtocolConstants.RMI_SERVICE_NAME, serviceImpl);

            dataSyncServiceImpl = new DataSyncServiceImpl(port);
            registry.rebind(DataSyncService.SERVICE_NAME, dataSyncServiceImpl);

            isRunning = true;
            System.out.println("[RMI Server] Đã đăng ký dịch vụ thành công: " + ProtocolConstants.RMI_SERVICE_NAME);
            System.out.println("[RMI Server] Đã đăng ký đồng bộ 2 chiều: " + DataSyncService.SERVICE_NAME + " (Node: " + SyncContext.getLocalNodeId() + " <-> Peer port: " + SyncContext.getPeerPort() + ")");
            System.out.println("[RMI Server] URL kết nối RMI từ máy khác: rmi://" + serverLanIp + ":" + port + "/" + ProtocolConstants.RMI_SERVICE_NAME);
            System.out.println("==========================================================");

            // 4. Tự động kiểm tra và đồng bộ bù từ Server đang chạy (chạy nền & thử lại nếu peer chưa bật)
            RmiSyncClient.startAutoStartupSync();

            // Hook dọn dẹp khi tắt tiến trình
            Runtime.getRuntime().addShutdownHook(new Thread(RmiServerManager::stopServer));

            return true;
        } catch (java.rmi.server.ExportException e) {
            String msg = (e.getMessage() != null) ? e.getMessage() : "";
            System.err.println("[RMI Server] Không thể khởi động RMI trên cổng " + port
                    + " vì đã có tiến trình khác đang giữ cổng này.");
            System.err.println("[RMI Server] Khắc phục: đóng các cửa sổ server cũ (hoặc chạy lệnh 'netstat -ano | findstr :" + port
                    + "' rồi 'taskkill /F /PID <PID>' ), sau đó khởi động lại một tiến trình server duy nhất.");
            System.err.println("[RMI Server] Hoặc đổi cổng bằng biến môi trường RMI_PORT (ví dụ 1100).");
            System.err.println("[RMI Server] Chi tiết kỹ thuật: " + msg);
            return false;
        } catch (Exception e) {
            System.err.println("[RMI Server] Lỗi khởi động RMI Server: " + e.getMessage());
            System.err.println("[RMI Server] Gợi ý: kiểm tra xem cổng " + port + " đã bị tiến trình khác chiếm chưa (netstat -ano | findstr :" + port + ").");
            return false;
        }
    }

    /**
     * Dừng RMI Server và giải phóng tài nguyên.
     */
    public static synchronized void stopServer() {
        if (!isRunning) return;
        try {
            System.out.println("[RMI Server] Đang dừng dịch vụ RMI...");
            if (registry != null) {
                try {
                    registry.unbind(ProtocolConstants.RMI_SERVICE_NAME);
                } catch (Exception ignored) {}
                try {
                    registry.unbind(DataSyncService.SERVICE_NAME);
                } catch (Exception ignored) {}
            }
            if (serviceImpl != null) {
                try {
                    UnicastRemoteObject.unexportObject(serviceImpl, true);
                } catch (Exception ignored) {}
            }
            if (dataSyncServiceImpl != null) {
                try {
                    UnicastRemoteObject.unexportObject(dataSyncServiceImpl, true);
                } catch (Exception ignored) {}
            }
            isRunning = false;
            System.out.println("[RMI Server] Đã dừng thành công.");
        } catch (Exception e) {
            System.err.println("[RMI Server] Lỗi khi dừng RMI Server: " + e.getMessage());
        }
    }

    public static boolean isRunning() {
        return isRunning;
    }

    public static String getServerLanIp() {
        String live = detectLanIpAddress();
        if (live != null && !live.isBlank()) {
            serverLanIp = live;
            return live;
        }
        return serverLanIp;
    }

    /**
     * Phân loại card mạng thật từ OS (tránh nhầm card ảo VirtualBox/VMware/Hyper-V/WARP với Wi-Fi/LAN thật).
     */
    private static String classifyInterface(NetworkInterface ni) {
        String name = ((ni.getDisplayName() != null ? ni.getDisplayName() : "") + " " + ni.getName()).toLowerCase();
        if (name.contains("vmware") || name.contains("vmnet")
                || name.contains("virtualbox") || name.contains("vbox")
                || name.contains("host-only") || name.contains("vethernet")
                || name.contains("hyper-v") || name.contains("wsl")
                || name.contains("docker") || name.contains("bluetooth")
                || name.contains("teredo") || name.contains("loopback")
                || name.contains("npcap") || name.contains("tap-windows")) {
            return "VIRTUAL";
        }
        if (name.contains("radmin") || name.contains("vpn")
                || name.contains("tailscale") || name.contains("zerotier")
                || name.contains("hamachi") || name.contains("wireguard")
                || name.contains("warp") || name.contains("cloudflare")
                || name.contains("openvpn") || name.contains("proton")
                || name.contains("tunnel") || name.contains("nordlynx")) {
            return "VPN";
        }
        return "PHYSICAL";
    }

    private static int kindRank(String kind) {
        if ("PHYSICAL".equals(kind)) return 0;
        if ("VPN".equals(kind)) return 1;
        return 2;
    }

    /**
     * Liệt kê TOÀN BỘ IPv4 thật đang hoạt động trên máy (bỏ loopback 127.x và link-local 169.254.x).
     * Kết quả sắp xếp ưu tiên: PHYSICAL (Wi-Fi/Ethernet thật) -> VPN (Radmin/Tailscale...) -> VIRTUAL.
     */
    public static List<Map<String, Object>> detectAllNetworkInterfaces() {
        List<Map<String, Object>> list = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces == null) return list;
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (ni.isLoopback() || !ni.isUp() || ni.isVirtual()) continue;
                String kind = classifyInterface(ni);
                String display = ni.getDisplayName() != null ? ni.getDisplayName().trim() : ni.getName();

                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (!(addr instanceof Inet4Address)) continue;
                    if (addr.isLoopbackAddress() || addr.isLinkLocalAddress()) continue;
                    String ip = addr.getHostAddress();
                    if (ip == null || ip.startsWith("127.") || ip.startsWith("169.254.")) continue;

                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("name", ni.getName());
                    item.put("displayName", display);
                    item.put("ip", ip);
                    item.put("kind", kind);
                    item.put("kindLabel", "PHYSICAL".equals(kind) ? "LAN/Wi-Fi thật" : ("VPN".equals(kind) ? "VPN" : "Card ảo"));
                    list.add(item);
                }
            }
            list.sort(Comparator.comparingInt(m -> kindRank(String.valueOf(m.get("kind")))));
        } catch (Exception ignored) {}
        return list;
    }

    /**
     * Phát hiện IPv4 thật chính của máy:
     * 1) Ưu tiên card vật lý thật (Wi-Fi / Ethernet) không phải loopback/link-local/ảo/VPN.
     * 2) Nếu không có card vật lý mới lấy card VPN (như Radmin VPN).
     * 3) Không bao giờ tự bịa IP ảo hay ép trả 127.0.0.1 khi không có mạng thật.
     */
    public static String detectLanIpAddress() {
        List<Map<String, Object>> all = detectAllNetworkInterfaces();
        for (Map<String, Object> item : all) {
            if ("PHYSICAL".equals(item.get("kind"))) {
                return String.valueOf(item.get("ip"));
            }
        }
        for (Map<String, Object> item : all) {
            if ("VPN".equals(item.get("kind"))) {
                return String.valueOf(item.get("ip"));
            }
        }
        return "";
    }
}
