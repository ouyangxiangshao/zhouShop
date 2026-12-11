package com.tencent.wxcloudrun.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** JSON 工具：兼容云函数写入的数组/配置文本 */
public final class Jsons {
    private static final ObjectMapper M = new ObjectMapper();

    private Jsons() {}

    public static String write(Object value) {
        try {
            return M.writeValueAsString(value);
        } catch (Exception e) {
            throw new RuntimeException("JSON 序列化失败", e);
        }
    }

    public static Map<String, Object> readMap(String text) {
        if (text == null || text.trim().isEmpty()) return Collections.emptyMap();
        try {
            return M.readValue(text, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    /** 解析 JSON 数组字符串为 String 列表；兼容 null / 空 / 非数组 */
    public static List<String> readStringList(String text) {
        if (text == null || text.trim().isEmpty()) return new ArrayList<>();
        try {
            List<Object> arr = M.readValue(text, new TypeReference<List<Object>>() {});
            List<String> out = new ArrayList<>();
            for (Object o : arr) {
                if (o != null) out.add(String.valueOf(o));
            }
            return out;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static ObjectMapper mapper() {
        return M;
    }
}
