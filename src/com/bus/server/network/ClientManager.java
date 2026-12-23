package com.bus.server.network;

import com.bus.common.dto.UserDTO;
import com.bus.common.protocol.Event;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quản lý danh sách các Client đang kết nối tới Server.
 * Phục vụ gửi Broadcast Events và truyền gói tin tới từng Client theo username/role.
 */
public class ClientManager {
    private static final Map<String, ClientHandler> onlineClients = new ConcurrentHashMap<>();
    private static final Gson gson = new Gson();

    public static void registerClient(String username, ClientHandler handler) {
        onlineClients.put(username, handler);
        System.out.println("[ClientManager] User [" + username + "] đã Online. Tổng số: " + onlineClients.size());
    }

    public static void unregisterClient(String username) {
        if (username == null) return;
        onlineClients.remove(username);
        System.out.println("[ClientManager] User [" + username + "] đã Offline. Tổng số: " + onlineClients.size());
    }

    /**
     * Hủy đăng ký an toàn khi 1 tài khoản đăng nhập trên nhiều thiết bị/tab:
     * chỉ xóa đúng handler đã ngắt kết nối, không làm mất phiên thiết bị còn lại.
     */
    public static void unregisterClient(String username, ClientHandler handler) {
        if (username == null) return;
        if (onlineClients.remove(username, handler)) {
            System.out.println("[ClientManager] User [" + username + "] đã Offline. Tổng số: " + onlineClients.size());
        }
    }

    public static ClientHandler getHandler(String username) {
        return onlineClients.get(username);
    }

    public static void broadcastEvent(String eventName, Object data) {
        Event event = new Event(eventName, gson.toJsonTree(data));
        String json = gson.toJson(event);
        for (Map.Entry<String, ClientHandler> entry : onlineClients.entrySet()) {
            ClientHandler handler = entry.getValue();
            if (handler == null || !handler.sendMessage(json)) {
                onlineClients.remove(entry.getKey(), handler);
            }
        }
    }

    public static void sendEventToUser(String username, String eventName, Object data) {
        ClientHandler handler = onlineClients.get(username);
        if (handler != null) {
            Event event = new Event(eventName, gson.toJsonTree(data));
            if (!handler.sendMessage(gson.toJson(event))) {
                onlineClients.remove(username, handler);
            }
        }
    }

    public static int getOnlineCount() {
        return onlineClients.size();
    }

    public static Map<String, String> getOnlineUsers() {
        Map<String, String> map = new HashMap<>();
        for (Map.Entry<String, ClientHandler> entry : onlineClients.entrySet()) {
            UserDTO u = entry.getValue().getCurrentUser();
            if (u != null) {
                map.put(entry.getKey(), u.getFullName() + " (" + u.getRole() + ")");
            }
        }
        return map;
    }
}
