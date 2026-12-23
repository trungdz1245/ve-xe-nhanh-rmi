package com.bus.server.service;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Properties;

/**
 * REST Client giao tiếp với Python AI Engine (mặc định http://127.0.0.1:8090).
 */
public class AiEngineClientService {
    private static String aiBaseUrl = "http://127.0.0.1:8090";
    private static final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .build();
    private static final Gson gson = new Gson();

    static {
        try (InputStream is = AiEngineClientService.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (is != null) {
                Properties props = new Properties();
                props.load(is);
                String val = props.getProperty("ai.engine.url");
                if (val != null && !val.isBlank()) {
                    val = val.trim();
                    if (val.startsWith("${") && val.endsWith("}")) {
                        String inner = val.substring(2, val.length() - 1);
                        int idx = inner.indexOf(':');
                        if (idx >= 0) {
                            String env = System.getenv(inner.substring(0, idx));
                            aiBaseUrl = (env != null && !env.isBlank()) ? env.trim() : inner.substring(idx + 1);
                        }
                    } else {
                        aiBaseUrl = val;
                    }
                }
            }
        } catch (Exception ignored) {}
        String envUrl = System.getenv("AI_ENGINE_URL");
        if (envUrl != null && !envUrl.isBlank()) aiBaseUrl = envUrl.trim();
    }

    public JsonObject post(String endpoint, Map<String, Object> payload) throws Exception {
        String url = aiBaseUrl.endsWith("/") ? aiBaseUrl.substring(0, aiBaseUrl.length() - 1) + endpoint : aiBaseUrl + endpoint;
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(payload), StandardCharsets.UTF_8))
                .timeout(Duration.ofSeconds(10))
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() >= 400) {
            throw new IllegalStateException("AI Engine trả về lỗi HTTP " + resp.statusCode() + ": " + resp.body());
        }
        return JsonParser.parseString(resp.body()).getAsJsonObject();
    }

    public boolean isHealthy() {
        try {
            String url = aiBaseUrl.endsWith("/") ? aiBaseUrl + "health" : aiBaseUrl + "/health";
            HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url)).GET().timeout(Duration.ofSeconds(2)).build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            return resp.statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }
}
