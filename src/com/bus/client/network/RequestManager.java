package com.bus.client.network;

import com.bus.common.protocol.Request;
import com.bus.common.protocol.Response;
import com.google.gson.Gson;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class RequestManager {
    private final Map<String, CompletableFuture<Response>> pendingRequests = new ConcurrentHashMap<>();
    private final Gson gson = new Gson();

    @FunctionalInterface
    public interface SocketSender {
        void send(String json) throws IOException;
    }

    public Response sendRequest(Request req, SocketSender sender, long timeoutMs) throws Exception {
        if (req.getRequestId() == null || req.getRequestId().isEmpty()) {
            req.setRequestId(UUID.randomUUID().toString());
        }

        CompletableFuture<Response> future = new CompletableFuture<>();
        pendingRequests.put(req.getRequestId(), future);

        try {
            sender.send(gson.toJson(req));
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException te) {
            pendingRequests.remove(req.getRequestId());
            throw new TimeoutException("Hết thời gian chờ phản hồi từ máy chủ (" + timeoutMs + "ms)");
        } catch (Exception ex) {
            pendingRequests.remove(req.getRequestId());
            throw ex;
        }
    }

    public void complete(String requestId, Response response) {
        CompletableFuture<Response> future = pendingRequests.remove(requestId);
        if (future != null) {
            future.complete(response);
        }
    }
}
