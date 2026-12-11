package com.tencent.wxcloudrun.controller;

import com.tencent.wxcloudrun.common.BizError;
import com.tencent.wxcloudrun.common.ErrorCode;
import com.tencent.wxcloudrun.common.RequestContext;
import com.tencent.wxcloudrun.config.ApiResponse;
import com.tencent.wxcloudrun.router.ActionRouter;
import com.tencent.wxcloudrun.util.Masks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 统一 API 入口 POST /api，接收 {action, data} 返回 {code, message, data, requestId}。
 * 与云函数版本契约完全一致，前端 wx.cloud.callContainer 无需改动即可对接。
 *
 * 买家身份由微信云托管网关注入的 X-WX-OPENID 请求头提供（不可伪造）。
 * 小程序 channel: wx.cloud.callContainer → 网关注入 X-WX-OPENID。
 * 管理端 channel: 公网域名 HTTP → 无 openid，通过 __adminSecret 校验。
 */
@RestController
@RequestMapping("/api")
public class ApiController {
    private static final Logger log = LoggerFactory.getLogger(ApiController.class);

    private final ActionRouter router;

    public ApiController(ActionRouter router) {
        this.router = router;
    }

    @PostMapping
    public ResponseEntity<ApiResponse> handle(@RequestBody(required = false) Map<String, Object> body,
                                               @RequestHeader(value = "X-WX-OPENID", required = false) String openid,
                                               @RequestHeader(value = "X-WX-FROM", required = false) String wxFrom,
                                               @RequestHeader(value = "X-Request-Id", required = false) String reqHeaderId) {
        String requestId = reqHeaderId != null && !reqHeaderId.isEmpty()
                ? reqHeaderId : UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long start = System.currentTimeMillis();

        String action = "";
        Map<String, Object> data = new HashMap<>();
        try {
            if (body != null) {
                Object a = body.get("action");
                if (a != null) action = String.valueOf(a);
                Object d = body.get("data");
                if (d instanceof Map) {
                    data = new HashMap<>((Map<String, Object>) d);
                }
            }
            RequestContext ctx = new RequestContext(openid);
            Object result = router.dispatch(action, ctx, data);
            log.info("rid={} action={} openid={} cost={}ms", requestId, action,
                    Masks.mask(openid), System.currentTimeMillis() - start);
            return ResponseEntity.ok(ApiResponse.ok(result, requestId));
        } catch (BizError e) {
            log.warn("rid={} action={} biz-error code={} msg={}", requestId, action, e.getCode(), e.getMessage());
            return ResponseEntity.ok(ApiResponse.error(e.getCode(), e.getMessage(), requestId));
        } catch (Exception e) {
            log.error("rid={} action={} internal-error: {}", requestId, action, e.getMessage(), e);
            return ResponseEntity.ok(ApiResponse.error(ErrorCode.INTERNAL, "服务暂时不可用，请稍后重试", requestId));
        }
    }

    /** 便于浏览器直接测试连通性：GET /api?action=... */
    @GetMapping
    public ResponseEntity<ApiResponse> handleGet(@RequestParam(required = false) String action) {
        String requestId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        if (action == null || action.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.ok(Map.of("hint", "POST {action,data} to this endpoint"), requestId));
        }
        try {
            Object result = router.dispatch(action, new RequestContext(""), new HashMap<>());
            return ResponseEntity.ok(ApiResponse.ok(result, requestId));
        } catch (BizError e) {
            return ResponseEntity.ok(ApiResponse.error(e.getCode(), e.getMessage(), requestId));
        } catch (Exception e) {
            log.error("GET action={} error: {}", action, e.getMessage());
            return ResponseEntity.ok(ApiResponse.error(ErrorCode.INTERNAL, "服务暂时不可用", requestId));
        }
    }

    /** 预检请求 */
    @RequestMapping(method = RequestMethod.OPTIONS)
    public ResponseEntity<Void> options() {
        return ResponseEntity.noContent().build();
    }
}
