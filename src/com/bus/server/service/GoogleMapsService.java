package com.bus.server.service;

import com.google.gson.*;

import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * Tích hợp Google Maps Platform (Geocoding API, Places API, Routes API v2).
 * TUYỆT ĐỐI không gửi serverApiKey xuống frontend và không giả lập dữ liệu khi thiếu key.
 */
public class GoogleMapsService {
    private static String browserApiKey = "";
    private static String serverApiKey = "";
    private static final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();
    private static final Gson gson = new Gson();

    static {
        loadKeys();
    }

    private static void loadKeys() {
        try (InputStream is = GoogleMapsService.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (is != null) {
                Properties props = new Properties();
                props.load(is);
                browserApiKey = resolve(props.getProperty("google.maps.browser.api.key"), "");
                serverApiKey = resolve(props.getProperty("google.maps.server.api.key"), "");
            }
        } catch (Exception ignored) {}

        String envBrowser = System.getenv("GOOGLE_MAPS_BROWSER_API_KEY");
        if (envBrowser != null && !envBrowser.isBlank()) browserApiKey = envBrowser.trim();
        String envServer = System.getenv("GOOGLE_MAPS_SERVER_API_KEY");
        if (envServer != null && !envServer.isBlank()) serverApiKey = envServer.trim();
    }

    private static String resolve(String val, String def) {
        if (val == null || val.isBlank()) return def;
        val = val.trim();
        if (val.startsWith("${") && val.endsWith("}")) {
            String inner = val.substring(2, val.length() - 1);
            int idx = inner.indexOf(':');
            if (idx >= 0) {
                String envKey = inner.substring(0, idx);
                String fallback = inner.substring(idx + 1);
                String envVal = System.getenv(envKey);
                return (envVal != null && !envVal.isBlank()) ? envVal.trim() : fallback;
            }
            String envVal = System.getenv(inner);
            return (envVal != null && !envVal.isBlank()) ? envVal.trim() : def;
        }
        return val;
    }

    public boolean isBrowserKeyConfigured() {
        return browserApiKey != null && !browserApiKey.isBlank();
    }

    public boolean isServerKeyConfigured() {
        return serverApiKey != null && !serverApiKey.isBlank();
    }

    public Map<String, Object> getFrontendConfig() {
        Map<String, Object> cfg = new LinkedHashMap<>();
        cfg.put("configured", isBrowserKeyConfigured());
        cfg.put("browserApiKey", isBrowserKeyConfigured() ? browserApiKey : "");
        cfg.put("serverRoutesConfigured", isServerKeyConfigured());
        if (!isBrowserKeyConfigured()) {
            cfg.put("message", "Chưa cấu hình GOOGLE_MAPS_BROWSER_API_KEY trong biến môi trường hoặc application.properties.");
        }
        return cfg;
    }

    public Map<String, Object> geocodeAddress(String address) throws Exception {
        if (!isServerKeyConfigured()) {
            throw new IllegalStateException("Chưa cấu hình GOOGLE_MAPS_SERVER_API_KEY để gọi Google Geocoding API.");
        }
        String url = "https://maps.googleapis.com/maps/api/geocode/json?address="
                + URLEncoder.encode(address, StandardCharsets.UTF_8)
                + "&language=vi&region=vn&key=" + URLEncoder.encode(serverApiKey, StandardCharsets.UTF_8);

        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url)).GET().timeout(Duration.ofSeconds(10)).build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        JsonObject json = JsonParser.parseString(resp.body()).getAsJsonObject();
        String status = json.has("status") ? json.get("status").getAsString() : "UNKNOWN";
        if (!"OK".equals(status)) {
            throw new IllegalStateException("Google Geocoding API lỗi: " + status);
        }
        JsonObject first = json.getAsJsonArray("results").get(0).getAsJsonObject();
        JsonObject loc = first.getAsJsonObject("geometry").getAsJsonObject("location");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("formattedAddress", first.get("formatted_address").getAsString());
        out.put("latitude", loc.get("lat").getAsDouble());
        out.put("longitude", loc.get("lng").getAsDouble());
        return out;
    }

    public Map<String, Object> reverseGeocode(double lat, double lng) throws Exception {
        if (!isServerKeyConfigured()) {
            throw new IllegalStateException("Chưa cấu hình GOOGLE_MAPS_SERVER_API_KEY để gọi Google Geocoding API.");
        }
        String url = "https://maps.googleapis.com/maps/api/geocode/json?latlng="
                + lat + "," + lng + "&language=vi&key=" + URLEncoder.encode(serverApiKey, StandardCharsets.UTF_8);

        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url)).GET().timeout(Duration.ofSeconds(10)).build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        JsonObject json = JsonParser.parseString(resp.body()).getAsJsonObject();
        String status = json.has("status") ? json.get("status").getAsString() : "UNKNOWN";
        if (!"OK".equals(status)) {
            throw new IllegalStateException("Google Reverse Geocoding lỗi: " + status);
        }
        JsonObject first = json.getAsJsonArray("results").get(0).getAsJsonObject();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("formattedAddress", first.get("formatted_address").getAsString());
        out.put("latitude", lat);
        out.put("longitude", lng);
        return out;
    }

    /**
     * Gọi Google Routes API v2 (computeRoutes) để lấy khoảng cách thực tế, thời gian dự kiến và encodedPolyline.
     */
    public Map<String, Object> computeRoute(double originLat, double originLng,
                                            double destLat, double destLng,
                                            List<double[]> intermediates) throws Exception {
        if (!isServerKeyConfigured()) {
            throw new IllegalStateException("Chưa cấu hình GOOGLE_MAPS_SERVER_API_KEY để gọi Google Routes API.");
        }

        JsonObject body = new JsonObject();
        body.add("origin", makeWaypoint(originLat, originLng));
        body.add("destination", makeWaypoint(destLat, destLng));
        if (intermediates != null && !intermediates.isEmpty()) {
            JsonArray arr = new JsonArray();
            for (double[] pt : intermediates) {
                arr.add(makeWaypoint(pt[0], pt[1]));
            }
            body.add("intermediates", arr);
        }
        body.addProperty("travelMode", "DRIVE");
        body.addProperty("routingPreference", "TRAFFIC_AWARE");
        body.addProperty("languageCode", "vi-VN");
        body.addProperty("units", "METRIC");

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://routes.googleapis.com/directions/v2:computeRoutes"))
                .header("Content-Type", "application/json")
                .header("X-Goog-Api-Key", serverApiKey)
                .header("X-Goog-FieldMask", "routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline")
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body), StandardCharsets.UTF_8))
                .timeout(Duration.ofSeconds(12))
                .build();

        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 400) {
            throw new IllegalStateException("Google Routes API HTTP " + resp.statusCode() + ": " + resp.body());
        }
        JsonObject json = JsonParser.parseString(resp.body()).getAsJsonObject();
        if (!json.has("routes") || json.getAsJsonArray("routes").isEmpty()) {
            throw new IllegalStateException("Google Routes API không tìm thấy tuyến đường phù hợp.");
        }
        JsonObject route = json.getAsJsonArray("routes").get(0).getAsJsonObject();
        int distanceMeters = route.has("distanceMeters") ? route.get("distanceMeters").getAsInt() : 0;
        String durationStr = route.has("duration") ? route.get("duration").getAsString() : "0s";
        int durationSeconds = parseDurationSeconds(durationStr);
        String encodedPolyline = route.getAsJsonObject("polyline").get("encodedPolyline").getAsString();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("distanceMeters", distanceMeters);
        out.put("distanceKm", Math.round((distanceMeters / 1000.0) * 100.0) / 100.0);
        out.put("durationSeconds", durationSeconds);
        out.put("durationMinutes", Math.max(1, (int) Math.round(durationSeconds / 60.0)));
        out.put("encodedPolyline", encodedPolyline);
        return out;
    }

    private JsonObject makeWaypoint(double lat, double lng) {
        JsonObject latLng = new JsonObject();
        latLng.addProperty("latitude", lat);
        latLng.addProperty("longitude", lng);
        JsonObject location = new JsonObject();
        location.add("latLng", latLng);
        JsonObject wp = new JsonObject();
        wp.add("location", location);
        return wp;
    }

    private int parseDurationSeconds(String s) {
        if (s == null) return 0;
        String digits = s.replace("s", "").trim();
        try {
            return (int) Math.round(Double.parseDouble(digits));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
