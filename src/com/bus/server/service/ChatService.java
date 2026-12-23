package com.bus.server.service;

import com.bus.common.dto.MessageDTO;
import com.bus.common.dto.NotificationDTO;
import com.bus.common.dto.UserDTO;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.server.network.ClientManager;
import com.bus.server.repository.MessageRepository;
import com.bus.server.repository.NotificationRepository;
import com.bus.server.repository.UserRepository;

import java.util.List;

public class ChatService {
    private final MessageRepository messageRepository = new MessageRepository();
    private final NotificationRepository notificationRepository = new NotificationRepository();
    private final UserRepository userRepository = new UserRepository();

    public MessageDTO sendMessage(MessageDTO msg) {
        long id = messageRepository.saveMessage(msg);
        msg.setMessageId(id);

        if (msg.getTripId() > 0) {
            // Chat nhóm chuyến xe
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_NEW_MESSAGE, msg);
        } else if (msg.getReceiverUsername() != null) {
            // Chat riêng 1-1
            ClientManager.sendEventToUser(msg.getReceiverUsername(), ProtocolConstants.EVENT_NEW_MESSAGE, msg);
            ClientManager.sendEventToUser(msg.getSenderUsername(), ProtocolConstants.EVENT_NEW_MESSAGE, msg);
        }
        return msg;
    }

    public List<MessageDTO> getHistory(long user1Id, Long user2Id, long tripId, int limit) {
        return messageRepository.getHistory(user1Id, user2Id, tripId, limit);
    }

    public void sendNotification(long userId, String title, String content) {
        if (userId <= 0) {
            List<UserDTO> allUsers = userRepository.findAllUsers();
            for (UserDTO u : allUsers) {
                notificationRepository.createNotification(u.getUserId(), title, content);
            }
            NotificationDTO dto = new NotificationDTO();
            dto.setNotificationId(0);
            dto.setUserId(0);
            dto.setTitle(title);
            dto.setContent(content);
            dto.setRead(false);
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_NEW_NOTIFICATION, dto);
            return;
        }

        long id = notificationRepository.createNotification(userId, title, content);
        NotificationDTO dto = new NotificationDTO();
        dto.setNotificationId(id);
        dto.setUserId(userId);
        dto.setTitle(title);
        dto.setContent(content);
        dto.setRead(false);
        ClientManager.broadcastEvent(ProtocolConstants.EVENT_NEW_NOTIFICATION, dto);
    }

    public List<NotificationDTO> getNotifications(long userId) {
        return notificationRepository.findByUserId(userId);
    }

    public boolean markNotificationRead(long notifId) {
        return notificationRepository.markAsRead(notifId);
    }
}
