package com.bus.common.protocol;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public class Request {
    private String requestId;
    private String action;
    private String token;
    private JsonElement data;

    public Request() {}

    public Request(String requestId, String action, String token, JsonElement data) {
        this.requestId = requestId;
        this.action = action;
        this.token = token;
        this.data = data;
    }

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public JsonElement getData() { return data; }
    public void setData(JsonElement data) { this.data = data; }

    public JsonObject getDataAsJsonObject() {
        if (data != null && data.isJsonObject()) {
            return data.getAsJsonObject();
        }
        return new JsonObject();
    }
}
