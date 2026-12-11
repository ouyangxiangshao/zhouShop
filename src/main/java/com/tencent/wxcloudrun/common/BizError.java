package com.tencent.wxcloudrun.common;

/** 类型化业务异常：携带错误码与面向用户的消息 */
public class BizError extends RuntimeException {
    private final int code;

    public BizError(int code, String message) {
        super(message);
        this.code = code;
    }

    public BizError(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static BizError of(int code, String message) {
        return new BizError(code, message);
    }
}
