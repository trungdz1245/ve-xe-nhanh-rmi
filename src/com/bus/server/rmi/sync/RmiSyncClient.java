package com.bus.server.rmi.sync;

import shared.DataSyncService;
import shared.SyncSnapshot;

import java.io.Serializable;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Client gửi sự kiện đồng bộ sang Server RMI đối ứng (1099 <-> 1100).
 * Mọi lời gọi đều được bọc try-catch để server hiện tại chạy độc lập kể cả khi server kia tắt.
 */
public class RmiSyncClient {

    private static final ExecutorService SYNC_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "RmiSyncPushThread");
        t.setDaemon(true);
        return t;
    });

    private static DataSyncService lookupPeer() throws Exception {
        String host = SyncContext.getPeerHost();
        int port = SyncContext.getPeerPort();
        if (host == null || host.isBlank() || port <= 0 || port > 65535) {
            throw new java.rmi.ConnectException("Chưa cấu hình Peer RMI");
        }
        if (!com.bus.common.rmi.RmiClientGateway.isTcpReachable(host, port, 1500)) {
            throw new java.rmi.ConnectException("Cổng RMI đối ứng " + host + ":" + port + " chưa sẵn sàng (timeout 1.5s)");
        }
        Registry registry = LocateRegistry.getRegistry(host, port);
        return (DataSyncService) registry.lookup(DataSyncService.SERVICE_NAME);
    }

    /**
     * Gửi thông báo nhẹ qua Java RMI để Server đối ứng làm mới ngay trạng thái ghế
     * tới toàn bộ Client đang kết nối vào Server đó (dùng cho mô hình 2 Server chung DB).
     */
    public static void notifySeatChanged(long tripId, String reason) {
        if (SyncContext.isApplyingRemote() || tripId <= 0) return;
        pushUpdate("SEAT_REFRESH", new shared.SyncPayload()
                .put("tripId", tripId)
                .put("reason", reason != null ? reason : "UPDATED"));
    }

    public static void pushAdd(String entityType, Serializable data) {
        if (SyncContext.isApplyingRemote() || data == null) return;
        String origin = SyncContext.getLocalNodeId();
        SYNC_EXECUTOR.submit(() -> {
            try {
                lookupPeer().syncAdd(entityType, data, origin);
            } catch (RemoteException e) {
                System.err.println("[RmiSync] Peer (" + SyncContext.getPeerHost() + ":" + SyncContext.getPeerPort() + ") offline khi syncAdd(" + entityType + "): " + e.getMessage());
            } catch (Exception e) {
                System.err.println("[RmiSync] Không thể syncAdd(" + entityType + "): " + e.getMessage());
            }
        });
    }

    public static void pushBatchAdd(String entityType, List<? extends Serializable> items) {
        if (SyncContext.isApplyingRemote() || items == null || items.isEmpty()) return;
        String origin = SyncContext.getLocalNodeId();
        SYNC_EXECUTOR.submit(() -> {
            try {
                lookupPeer().syncBatchAdd(entityType, items, origin);
            } catch (RemoteException e) {
                System.err.println("[RmiSync] Peer offline khi syncBatchAdd(" + entityType + "): " + e.getMessage());
            } catch (Exception e) {
                System.err.println("[RmiSync] Không thể syncBatchAdd(" + entityType + "): " + e.getMessage());
            }
        });
    }

    public static void pushUpdate(String entityType, Serializable data) {
        if (SyncContext.isApplyingRemote() || data == null) return;
        String origin = SyncContext.getLocalNodeId();
        SYNC_EXECUTOR.submit(() -> {
            try {
                lookupPeer().syncUpdate(entityType, data, origin);
            } catch (RemoteException e) {
                System.err.println("[RmiSync] Peer offline khi syncUpdate(" + entityType + "): " + e.getMessage());
            } catch (Exception e) {
                System.err.println("[RmiSync] Không thể syncUpdate(" + entityType + "): " + e.getMessage());
            }
        });
    }

    public static void pushDelete(String entityType, Serializable id) {
        if (SyncContext.isApplyingRemote() || id == null) return;
        String origin = SyncContext.getLocalNodeId();
        SYNC_EXECUTOR.submit(() -> {
            try {
                lookupPeer().syncDelete(entityType, id, origin);
            } catch (RemoteException e) {
                System.err.println("[RmiSync] Peer offline khi syncDelete(" + entityType + "): " + e.getMessage());
            } catch (Exception e) {
                System.err.println("[RmiSync] Không thể syncDelete(" + entityType + "): " + e.getMessage());
            }
        });
    }

    public static void pushBatchDelete(String entityType, List<? extends Serializable> ids) {
        if (SyncContext.isApplyingRemote() || ids == null || ids.isEmpty()) return;
        String origin = SyncContext.getLocalNodeId();
        SYNC_EXECUTOR.submit(() -> {
            try {
                lookupPeer().syncBatchDelete(entityType, ids, origin);
            } catch (RemoteException e) {
                System.err.println("[RmiSync] Peer offline khi syncBatchDelete(" + entityType + "): " + e.getMessage());
            } catch (Exception e) {
                System.err.println("[RmiSync] Không thể syncBatchDelete(" + entityType + "): " + e.getMessage());
            }
        });
    }

    public static void pushClearAll(String entityType) {
        if (SyncContext.isApplyingRemote()) return;
        String origin = SyncContext.getLocalNodeId();
        SYNC_EXECUTOR.submit(() -> {
            try {
                lookupPeer().syncClearAll(entityType, origin);
            } catch (RemoteException e) {
                System.err.println("[RmiSync] Peer offline khi syncClearAll(" + entityType + "): " + e.getMessage());
            } catch (Exception e) {
                System.err.println("[RmiSync] Không thể syncClearAll(" + entityType + "): " + e.getMessage());
            }
        });
    }

    /**
     * Khởi chạy luồng nền đồng bộ bù khi khởi động; nếu server kia chưa bật sẽ tự thử lại định kỳ.
     */
    public static void startAutoStartupSync() {
        String ph = SyncContext.getPeerHost();
        if (ph == null || ph.isBlank() || SyncContext.getPeerPort() <= 0) {
            System.out.println("[RmiSync] Chưa cấu hình Peer RMI — Server chạy độc lập (không thử kết nối IP ảo 127.0.0.1).");
            return;
        }
        Thread t = new Thread(() -> {
            int maxAttempts = 30; // thử trong 5 phút rồi im lặng
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                if (syncFromPeerOnStartup()) {
                    return; // kết nối thành công, dừng retry
                }
                try {
                    Thread.sleep(10000);
                } catch (InterruptedException e) {
                    return;
                }
            }
            System.out.println("[RmiSync] Peer " + SyncContext.getPeerHost() + ":" + SyncContext.getPeerPort()
                    + " không khả dụng sau " + maxAttempts + " lần thử — dừng kiểm tra. Server vẫn hoạt động độc lập bình thường.");
        }, "RmiStartupSyncRetryThread");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Đồng bộ bù toàn phần từ server đối ứng khi vừa khởi động.
     * @return true nếu kết nối và đồng bộ thành công với Peer
     */
    public static boolean syncFromPeerOnStartup() {
        try {
            System.out.println("[RmiSync] Đang kiểm tra dữ liệu từ Peer " + SyncContext.getPeerHost() + ":" + SyncContext.getPeerPort() + "...");
            DataSyncService peer = lookupPeer();
            SyncSnapshot snapshot = peer.getFullData();
            if (snapshot != null) {
                String myFp = SyncContext.getDbFingerprint();
                if (snapshot.getDbFingerprint() != null && snapshot.getDbFingerprint().equals(myFp)) {
                    System.out.println("✅ [RmiSync] Đã kết nối Peer " + snapshot.getSourceNodeId()
                            + " (dùng CHUNG Database — bỏ qua ghi đè snapshot, chỉ dùng RMI để thông báo realtime!).");
                } else {
                    int merged = FullSyncMerger.mergeSnapshot(snapshot);
                    System.out.println("✅ [RmiSync] Đồng bộ bù từ " + snapshot.getSourceNodeId() + " hoàn tất (" + merged + " bản ghi được cập nhật/bổ sung).");
                }
            }
            return true;
        } catch (RemoteException e) {
            System.out.println("[RmiSync] Peer (" + SyncContext.getPeerHost() + ":" + SyncContext.getPeerPort()
                    + ") chưa chạy — sẽ tự thử lại sau 10s (bình thường nếu chỉ chạy 1 server).");
            return false;
        } catch (Exception e) {
            System.out.println("[RmiSync] Bỏ qua đồng bộ bù lúc khởi động: " + e.getMessage());
            return false;
        }
    }
}
