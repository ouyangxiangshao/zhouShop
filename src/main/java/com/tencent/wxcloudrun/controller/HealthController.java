package com.tencent.wxcloudrun.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/** 健康检查：/health、/ready，供云托管探活与冒烟测试 */
@RestController
public class HealthController {

    @GetMapping({"/health", "/ready"})
    public Map<String, Object> health() {
        Map<String, Object> out = new HashMap<>();
        out.put("status", "UP");
        out.put("service", "zhoushop-api");
        out.put("time", System.currentTimeMillis());
        return out;
    }
}
