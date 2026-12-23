package com.bus.spring.dto;

import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.ResponseCode;

public class ApiResponse<T> {
    private String requestId;
    private String status;
    private String code;
    private String message;
    private T data;

    public ApiResponse() {}

    public ApiResponse(String requestId, String status, String code, String message, T data) {
        this.requestId = requestId;
        this.status = status;
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(null, ProtocolConstants.STATUS_SUCCESS, ResponseCode.SUCCESS, message, data);
    }

    public static <T> ApiResponse<T> error(String code, String message) {
        return new ApiResponse<>(null, ProtocolConstants.STATUS_ERROR, code, message, null);
    }

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public T getData() { return data; }
    public void setData(T data) { this.data = data; }
}
