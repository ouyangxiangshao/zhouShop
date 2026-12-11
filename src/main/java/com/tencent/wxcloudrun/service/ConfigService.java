package com.tencent.wxcloudrun.service;

import com.tencent.wxcloudrun.dao.ConfigMapper;
import com.tencent.wxcloudrun.util.Jsons;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/** 系统配置服务：从 MySQL sys_config 读写，带默认值兜底（对齐云函数 configDao） */
@Service
public class ConfigService {

    private static final Map<String, Object> DEFAULTS = new HashMap<>();
    static {
        DEFAULTS.put("defaultSinglePrice", 99);
        DEFAULTS.put("orderExpireMinutes", 30);
        DEFAULTS.put("limitPerQqSeries", 1);
        DEFAULTS.put("watermarkFontSize", 48);
        DEFAULTS.put("watermarkOpacity", 0.22);
        DEFAULTS.put("watermarkAngle", -22);
        DEFAULTS.put("watermarkColor", "#ffffff");
        DEFAULTS.put("watermarkGapX", 220);
        DEFAULTS.put("watermarkGapY", 160);
        DEFAULTS.put("watermarkLines", "signature|qq");
    }

    private final ConfigMapper configMapper;

    public ConfigService(ConfigMapper configMapper) {
        this.configMapper = configMapper;
    }

    /** 合并默认值与实际配置 */
    public Map<String, Object> get() {
        Map<String, Object> values = new HashMap<>(DEFAULTS);
        try {
            values.putAll(Jsons.readMap(configMapper.getValues()));
        } catch (Exception ignore) {
            // 数据库未初始化时仍用默认值，保证服务可用
        }
        return values;
    }

    public Map<String, Object> save(Map<String, Object> input) {
        Map<String, Object> merged = get();
        if (input != null) merged.putAll(input);
        long now = System.currentTimeMillis();
        String json = Jsons.write(merged);
        try {
            if (configMapper.updateValues(json, now) == 0) {
                configMapper.upsertValues(json, now);
            }
        } catch (Exception e) {
            throw new RuntimeException("保存配置失败", e);
        }
        return merged;
    }

    public int intVal(String key, int def) {
        Object v = get().get(key);
        if (v == null) return def;
        try {
            return (int) Math.round(Double.parseDouble(String.valueOf(v)));
        } catch (Exception e) {
            return def;
        }
    }

    public long longVal(String key, long def) {
        Object v = get().get(key);
        if (v == null) return def;
        try {
            return Math.round(Double.parseDouble(String.valueOf(v)));
        } catch (Exception e) {
            return def;
        }
    }

    public double doubleVal(String key, double def) {
        Object v = get().get(key);
        if (v == null) return def;
        try {
            return Double.parseDouble(String.valueOf(v));
        } catch (Exception e) {
            return def;
        }
    }

    public String strVal(String key, String def) {
        Object v = get().get(key);
        return v == null ? def : String.valueOf(v);
    }
}
