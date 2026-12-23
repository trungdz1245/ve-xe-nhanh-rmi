package com.bus.common.rmi;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Bộ lưu nhật ký hoạt động Client ⇄ Java RMI ⇄ Server (chỉ lưu thông tin an toàn:
 * thời gian, nguồn IP, tên hàm RMI, tóm tắt nghiệp vụ, độ trễ ms, trạng thái OK/ERROR).
 * TUYỆT ĐỐI không lưu mật khẩu, token, SQL hoặc thông tin nhạy cảm.
 */
public final class RmiActivityLog {
    private static final int MAX_ENTRIES = 150;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final AtomicLong seq = new AtomicLong(0);
    private final Deque<Map<String, Object>> buffer = new ArrayDeque<>();
    private final List<Consumer<Map<String, Object>>> listeners = new CopyOnWriteArrayList<>();

    private static final RmiActivityLog SERVER_LOG = new RmiActivityLog();
    private static final RmiActivityLog CLIENT_LOG = new RmiActivityLog();

    private RmiActivityLog() {}

    public static RmiActivityLog server() {
        return SERVER_LOG;
    }

    public static RmiActivityLog client() {
        return CLIENT_LOG;
    }

    public synchronized Map<String, Object> record(String action, String summary, String source, String status, long durationMs) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", seq.incrementAndGet());
        entry.put("time", LocalTime.now().format(TIME_FMT));
        entry.put("action", action != null ? action : "unknown");
        entry.put("summary", summary != null ? summary : "");
        entry.put("source", (source != null && !source.isBlank()) ? source : "local");
        entry.put("status", status != null ? status : "OK");
        entry.put("durationMs", Math.max(0L, durationMs));

        buffer.addLast(entry);
        while (buffer.size() > MAX_ENTRIES) {
            buffer.removeFirst();
        }
        for (Consumer<Map<String, Object>> listener : listeners) {
            try {
                listener.accept(new LinkedHashMap<>(entry));
            } catch (Exception ignored) {}
        }
        return entry;
    }

    public synchronized List<Map<String, Object>> getSince(long afterId) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> entry : buffer) {
            long id = ((Number) entry.get("id")).longValue();
            if (id > afterId) {
                out.add(new LinkedHashMap<>(entry));
            }
        }
        return out;
    }

    public synchronized void clear() {
        buffer.clear();
    }

    public void addListener(Consumer<Map<String, Object>> listener) {
        if (listener != null) listeners.add(listener);
    }

    public void removeListener(Consumer<Map<String, Object>> listener) {
        listeners.remove(listener);
    }
}
