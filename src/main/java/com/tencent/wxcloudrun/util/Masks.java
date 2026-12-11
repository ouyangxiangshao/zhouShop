package com.tencent.wxcloudrun.util;

/** 敏感信息打码：日志中 openid/QQ 只保留首尾 */
public final class Masks {
    private Masks() {}

    public static String mask(String value) {
        if (value == null) return "";
        int n = value.length();
        if (n <= 4) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < n; i++) sb.append('*');
            return sb.toString();
        }
        return value.substring(0, 2) + repeat('*', n - 4) + value.substring(n - 2);
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }
}
