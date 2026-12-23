package com.bus.spring.controller;

import com.bus.common.dto.MessageDTO;
import com.bus.common.dto.NotificationDTO;
import com.bus.common.dto.UserDTO;
import com.bus.server.repository.UserRepository;
import com.bus.server.service.ChatService;
import com.bus.spring.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ChatController {

    private final ChatService chatService;
    private final UserRepository userRepository;

    public ChatController(ChatService chatService, UserRepository userRepository) {
        this.chatService = chatService;
        this.userRepository = userRepository;
    }

    @GetMapping("/chat/history")
    public ResponseEntity<ApiResponse<List<MessageDTO>>> getChatHistory(
            @RequestParam(defaultValue = "1") long userId,
            @RequestParam(required = false) Long receiverId,
            @RequestParam(required = false) String receiver,
            @RequestParam(defaultValue = "0") long tripId) {

        Long u2 = receiverId;
        if (u2 == null && receiver != null && !receiver.isEmpty()) {
            UserDTO found = userRepository.findByUsername(receiver);
            if (found != null) u2 = found.getUserId();
        }

        List<MessageDTO> list = chatService.getHistory(userId, u2, tripId, 50);
        return ResponseEntity.ok(ApiResponse.success("OK", list));
    }

    @PostMapping("/chat/send")
    public ResponseEntity<ApiResponse<MessageDTO>> sendChat(@RequestBody Map<String, Object> body) {
        MessageDTO msg = new MessageDTO();
        long senderId = body.containsKey("senderId") ? ((Number) body.get("senderId")).longValue() : 0L;
        String senderU = (String) body.get("senderUsername");
        String senderName = (String) body.get("senderName");
        String senderRole = (String) body.get("senderRole");

        if (senderId <= 0) {
            String u = senderU != null ? senderU : "admin";
            UserDTO sUser = userRepository.findByUsername(u);
            if (sUser != null) {
                senderId = sUser.getUserId();
                senderU = sUser.getUsername();
                senderName = sUser.getFullName();
                senderRole = sUser.getRole() != null ? sUser.getRole().name() : "ADMIN";
            } else {
                senderId = 1L;
                senderU = "admin";
                senderName = "Quản Trị Viên";
                senderRole = "ADMIN";
            }
        }

        msg.setSenderId(senderId);
        msg.setSenderUsername(senderU);
        msg.setSenderRole(senderRole);

        Long receiverId = body.containsKey("receiverId") && body.get("receiverId") != null ?
                ((Number) body.get("receiverId")).longValue() : null;
        String receiverU = (String) body.get("receiverUsername");

        if (receiverId == null && receiverU != null && !receiverU.isEmpty()) {
            UserDTO rUser = userRepository.findByUsername(receiverU);
            if (rUser != null) {
                receiverId = rUser.getUserId();
                receiverU = rUser.getUsername();
            }
        }

        msg.setReceiverId(receiverId);
        msg.setReceiverUsername(receiverU);
        msg.setContent((String) body.get("content"));

        if (body.containsKey("tripId") && body.get("tripId") != null) {
            msg.setTripId(((Number) body.get("tripId")).longValue());
        }

        MessageDTO saved = chatService.sendMessage(msg);
        return ResponseEntity.ok(ApiResponse.success("OK", saved));
    }

    @PostMapping("/call/signal")
    public ResponseEntity<ApiResponse<Object>> handleCallSignal(@RequestBody Map<String, Object> body) {
        // Lưu signal vào in-memory store để callee polling lấy
        String to   = (String) body.getOrDefault("to",   "");
        String from = (String) body.getOrDefault("from", "");
        if (!to.isBlank() && !from.isBlank()) {
            com.bus.spring.call.CallSignalStore.put(to, body);
        }
        return ResponseEntity.ok(ApiResponse.success("SIGNAL_OK", null));
    }

    // Polling GET — web client kiểm tra cuộc gọi đến mỗi 3 giây
    @GetMapping("/call/signal")
    public ResponseEntity<ApiResponse<Object>> pollCallSignal(
            @RequestParam(required = false) String user) {
        if (user == null || user.isBlank()) {
            return ResponseEntity.ok(ApiResponse.success("NO_SIGNAL", null));
        }
        Map<String, Object> pending = com.bus.spring.call.CallSignalStore.take(user);
        if (pending != null) {
            return ResponseEntity.ok(ApiResponse.success("RINGING", pending));
        }
        return ResponseEntity.ok(ApiResponse.success("NO_SIGNAL", null));
    }

    @GetMapping("/notifications")
    public ResponseEntity<ApiResponse<List<NotificationDTO>>> getNotifications(
            @RequestParam long userId) {
        List<NotificationDTO> list = chatService.getNotifications(userId);
        return ResponseEntity.ok(ApiResponse.success("OK", list));
    }

    @PostMapping("/notifications/read")
    public ResponseEntity<ApiResponse<Object>> markNotificationRead(@RequestBody Map<String, Object> body) {
        boolean markAll = Boolean.TRUE.equals(body.get("markAll"));
        if (markAll && body.get("userId") instanceof Number numUser) {
            List<NotificationDTO> list = chatService.getNotifications(numUser.longValue());
            int count = 0;
            for (NotificationDTO n : list) {
                if (!n.isRead()) {
                    if (chatService.markNotificationRead(n.getNotificationId())) count++;
                }
            }
            return ResponseEntity.ok(ApiResponse.success("Đã đánh dấu đọc " + count + " thông báo", null));
        }
        if (body.get("notificationId") instanceof Number numId) {
            boolean ok = chatService.markNotificationRead(numId.longValue());
            return ResponseEntity.ok(ApiResponse.success(ok ? "Đã đánh dấu đã đọc" : "Không tìm thấy thông báo", ok));
        }
        return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_REQUEST", "Thiếu notificationId hoặc userId"));
    }
}
