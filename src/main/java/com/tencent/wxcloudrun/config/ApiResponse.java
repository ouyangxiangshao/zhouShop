package com.tencent.wxcloudrun.config;

import lombok.Data;

import java.util.HashMap;

/** 统一响应结构 {code, message, data, requestId}，与云函数版本契约一致 */
@Data
public final class ApiResponse {
    private int code;
    private String message;
    private Object data;
    private String requestId;

    public static ApiResponse ok(Object data, String requestId) {
        ApiResponse r = new ApiResponse();
        r.setCode(0);
        r.setMessage("ok");
        r.setData(data == null ? new HashMap<>() : data);
        r.setRequestId(requestId == null ? "" : requestId);
        return r;
    }

    public static ApiResponse error(int code, String message, String requestId) {
        ApiResponse r = new ApiResponse();
        r.setCode(code);
        r.setMessage(message);
        r.setData(new HashMap<>());
        r.setRequestId(requestId == null ? "" : requestId);
        return r;
    }
}
