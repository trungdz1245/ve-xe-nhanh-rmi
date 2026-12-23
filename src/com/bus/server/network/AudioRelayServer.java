package com.bus.server.network;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server chuyển tiếp âm thanh (Voice Audio Relay) qua UDP Socket cổng 8889.
 * Đảm bảo độ trễ thấp và chất lượng đàm thoại thời gian thực cho cuộc gọi thoại.
 */
public class AudioRelayServer extends Thread {
    private final int port;
    private DatagramSocket socket;
    private volatile boolean running = true;
    private final Map<String, SocketAddress> clientEndpoints = new ConcurrentHashMap<>();

    public AudioRelayServer(int port) {
        super("AudioRelayServer-Thread");
        this.port = port;
        setDaemon(true);
    }

    @Override
    public void run() {
        try {
            socket = new DatagramSocket(port);
            System.out.println("[AudioRelayServer] Đang lắng nghe cuộc gọi thoại UDP trên cổng " + port);
            byte[] buffer = new byte[2048];

            while (running) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);

                byte[] data = packet.getData();
                int len = packet.getLength();
                if (len < 2) continue;

                int offset = 0;
                int senderLen = data[offset++] & 0xFF;
                if (offset + senderLen > len) continue;
                String sender = new String(data, offset, senderLen, StandardCharsets.UTF_8);
                offset += senderLen;

                if (offset >= len) continue;
                int targetLen = data[offset++] & 0xFF;
                if (offset + targetLen > len) continue;
                String target = new String(data, offset, targetLen, StandardCharsets.UTF_8);
                offset += targetLen;

                // Ghi nhận địa chỉ UDP của sender
                clientEndpoints.put(sender, packet.getSocketAddress());

                if (!target.isEmpty() && !"PING".equalsIgnoreCase(target)) {
                    SocketAddress targetAddr = clientEndpoints.get(target);
                    if (targetAddr != null) {
                        int audioLen = len - offset;
                        if (audioLen > 0) {
                            byte[] forwardData = new byte[1 + senderLen + audioLen];
                            forwardData[0] = (byte) senderLen;
                            System.arraycopy(data, 1, forwardData, 1, senderLen);
                            System.arraycopy(data, offset, forwardData, 1 + senderLen, audioLen);

                            DatagramPacket forwardPacket = new DatagramPacket(forwardData, forwardData.length, targetAddr);
                            socket.send(forwardPacket);
                        }
                    }
                }
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("[AudioRelayServer] Lỗi UDP: " + e.getMessage());
            }
        } finally {
            if (socket != null && !socket.isClosed()) socket.close();
        }
    }

    public void shutdown() {
        running = false;
        if (socket != null && !socket.isClosed()) socket.close();
    }
}
