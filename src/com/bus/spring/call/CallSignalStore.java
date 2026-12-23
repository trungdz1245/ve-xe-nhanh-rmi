package com.bus.spring.call;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory store cho signaling cuộc gọi giữa các web client.
 *
 * Cơ chế:
 *  - Người gọi POST /api/call/signal  → put(callee, payload)
 *  - Người nhận polling GET            → take(callee) lấy ra 1 lần rồi xóa
 *  - Mỗi entry tự hết hạn sau 60 giây (tránh tràn bộ nhớ nếu callee offline)
 *
 * Thread-safe: dùng ConcurrentHashMap + timestamp check.
 */
public class CallSignalStore {

    /** Thời gian sống tối đa của 1 signal (ms) */
    private static final long TTL_MS = 60_000;

    private record Entry(Map<String, Object> payload, long createdAt) {}

    private static final ConcurrentHashMap<String, Entry> store = new ConcurrentHashMap<>();

    private CallSignalStore() {}

    /**
     * Lưu signal mới nhất gửi tới {@code toUsername}.
     * Ghi đè signal cũ nếu có (mỗi user chỉ cần giữ 1 cuộc gọi pending).
     */
    public static void put(String toUsername, Map<String, Object> payload) {
        store.put(toUsername.toLowerCase(), new Entry(payload, System.currentTimeMillis()));
        purgeExpired();
    }

    /**
     * Lấy signal pending của {@code username} và xóa luôn khỏi store.
     * @return payload nếu có và còn hạn, null nếu không.
     */
    public static Map<String, Object> take(String username) {
        Entry e = store.remove(username.toLowerCase());
        if (e == null) return null;
        if (System.currentTimeMillis() - e.createdAt() > TTL_MS) return null; // hết hạn
        return e.payload();
    }

    /**
     * Xóa các entry đã hết TTL (gọi mỗi khi put để tự dọn).
     */
    private static void purgeExpired() {
        long now = System.currentTimeMillis();
        store.entrySet().removeIf(en -> now - en.getValue().createdAt() > TTL_MS);
    }
}
