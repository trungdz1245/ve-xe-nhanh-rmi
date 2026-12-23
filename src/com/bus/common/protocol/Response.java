package com.bus.common.protocol;

import com.google.gson.JsonElement;

public class Response {
    private String requestId;
    private String status; // SUCCESS hoặc ERROR
    private String code;   // SUCCESS, UNAUTHORIZED, NOT_FOUND, ...
    private String message;
    private JsonElement data;

    public Response() {}

    public Response(String requestId, String status, String code, String message, JsonElement data) {
        this.requestId = requestId;
        this.status = status;
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static Response success(String requestId, String message, JsonElement data) {
        return new Response(requestId, ProtocolConstants.STATUS_SUCCESS, ResponseCode.SUCCESS, message, data);
    }

    public static Response error(String requestId, String code, String message) {
        return new Response(requestId, ProtocolConstants.STATUS_ERROR, code, message, null);
    }

    public static Response error(String requestId, int code, String message) {
        return new Response(requestId, ProtocolConstants.STATUS_ERROR, String.valueOf(code), message, null);
    }

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public JsonElement getData() { return data; }
    public void setData(JsonElement data) { this.data = data; }

    public boolean isSuccess() {
        return ProtocolConstants.STATUS_SUCCESS.equalsIgnoreCase(status);
    }
}
