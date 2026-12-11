package com.tencent.wxcloudrun.common;

/** 边界断言：条件不满足即抛业务异常 */
public final class Assert {
    private Assert() {}

    public static void isTrue(boolean condition, int code, String message) {
        if (!condition) throw new BizError(code, message);
    }

    public static void notNull(Object value, int code, String message) {
        if (value == null) throw new BizError(code, message);
    }

    public static void fail(int code, String message) {
        throw new BizError(code, message);
    }
}
