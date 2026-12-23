package com.bus.client.network;

import com.bus.common.protocol.Event;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.Request;
import com.bus.common.protocol.Response;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Quản lý kết nối TCP Socket Client với Server theo giao thức Newline-Delimited JSON.
 * Hỗ trợ chuyển đổi IP Server (Máy A <-> Máy B) tức thì không bị giữ socket cũ.
 */
public class SocketClient {
    private static SocketClient instance;
    private final String host;
    private final int port;
    private Socket socket;
    private BufferedReader in;
    private BufferedWriter out;
    private volatile boolean connected = false;

    private final RequestManager requestManager = new RequestManager();
    private final Map<String, List<Consumer<Event>>> eventListeners = new ConcurrentHashMap<>();
    private final Gson gson = new Gson();

    public static synchronized SocketClient getInstance(String host, int port) {
        String targetHost = (host != null && !host.isBlank()) ? host.trim() : ProtocolConstants.DEFAULT_HOST;
        boolean sameTarget = instance != null
                && instance.port == port
                && targetHost.equalsIgnoreCase(instance.host);
        if (instance == null || !sameTarget || !instance.isConnected()) {
            if (instance != null && (!sameTarget || !instance.isConnected())) {
                instance.disconnect();
            }
            instance = new SocketClient(targetHost, port);
        }
        return instance;
    }

    public static synchronized SocketClient getInstance() {
        if (instance == null) {
            instance = new SocketClient(ProtocolConstants.DEFAULT_HOST, ProtocolConstants.DEFAULT_PORT);
        }
        return instance;
    }

    public static synchronized void resetInstance() {
        if (instance != null) {
            instance.disconnect();
            instance = null;
        }
    }

    public static String getCurrentServerLabel() {
        if (instance == null) return "Chưa kết nối";
        return instance.host + ":" + instance.port;
    }

    /**
     * Kiểm tra TCP PING độc lập tới bất kỳ IP:port nào (không ảnh hưởng phiên hiện tại).
     * Trả về độ trễ (ms) nếu thành công, hoặc -1 nếu lỗi.
     */
    public static long pingServerMs(String targetHost, int targetPort, int timeoutMs) {
        long start = System.currentTimeMillis();
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(targetHost.trim(), targetPort), timeoutMs);
            s.setSoTimeout(timeoutMs);
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            Request pingReq = new Request("ping-" + start, ProtocolConstants.ACTION_PING, null, new JsonObject());
            w.write(new Gson().toJson(pingReq));
            w.write("\n");
            w.flush();
            String respLine = r.readLine();
            if (respLine != null && !respLine.isBlank()) {
                return Math.max(1, System.currentTimeMillis() - start);
            }
            return -1;
        } catch (Exception e) {
            return -1;
        }
    }

    public SocketClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public boolean connect() {
        return connect(4000);
    }

    public boolean connect(int timeoutMs) {
        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            connected = true;

            Thread readerThread = new Thread(this::readLoop, "SocketClient-Reader-" + host);
            readerThread.setDaemon(true);
            readerThread.start();

            System.out.println("[SocketClient] Đã kết nối TCP tới " + host + ":" + port);
            return true;
        } catch (IOException e) {
            System.err.println("[SocketClient] Không thể kết nối tới Server " + host + ":" + port + " — " + e.getMessage());
            connected = false;
            return false;
        }
    }

    private void readLoop() {
        try {
            String line;
            while (connected && (line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                JsonObject obj = JsonParser.parseString(line).getAsJsonObject();

                // 1. Phân biệt Response của Request
                if (obj.has("requestId") && !obj.get("requestId").isJsonNull()) {
                    String reqId = obj.get("requestId").getAsString();
                    Response res = gson.fromJson(obj, Response.class);
                    requestManager.complete(reqId, res);
                }

                // 2. Phân biệt Event do Server chủ động gửi
                if (obj.has("type") && "EVENT".equalsIgnoreCase(obj.get("type").getAsString())) {
                    Event ev = gson.fromJson(obj, Event.class);
                    dispatchEvent(ev);
                }
            }
        } catch (IOException e) {
            if (connected) {
                System.err.println("[SocketClient] Mất kết nối tới Server: " + e.getMessage());
            }
        } finally {
            disconnect();
        }
    }

    private void dispatchEvent(Event ev) {
        if (ev == null || ev.getEvent() == null) return;
        List<Consumer<Event>> listeners = eventListeners.get(ev.getEvent());
        if (listeners != null) {
            for (Consumer<Event> listener : new ArrayList<>(listeners)) {
                try {
                    listener.accept(ev);
                } catch (Exception ex) {
                    ex.printStackTrace();
                }
            }
        }
    }

    public Response sendRequest(Request req) throws Exception {
        return sendRequest(req, 10000);
    }

    public Response sendRequest(Request req, long timeoutMs) throws Exception {
        if (!connected) throw new IllegalStateException("Chưa kết nối tới máy chủ " + host + ":" + port);
        return requestManager.sendRequest(req, this::writeLine, timeoutMs);
    }

    public synchronized void sendAsync(Request req) {
        try {
            writeLine(gson.toJson(req));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private synchronized void writeLine(String json) throws IOException {
        if (out != null) {
            out.write(json);
            out.write("\n");
            out.flush();
        }
    }

    public void addEventListener(String eventName, Consumer<Event> listener) {
        eventListeners.computeIfAbsent(eventName, k -> new CopyOnWriteArrayList<>()).add(listener);
    }

    public void removeEventListener(String eventName, Consumer<Event> listener) {
        List<Consumer<Event>> list = eventListeners.get(eventName);
        if (list != null) list.remove(listener);
    }

    public void disconnect() {
        connected = false;
        try {
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException ignored) {}
    }

    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }

    public String getHost() { return host; }
    public int getPort() { return port; }
}
