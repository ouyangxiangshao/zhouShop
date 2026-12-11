package com.tencent.wxcloudrun;

import com.tencent.wxcloudrun.common.BizError;
import com.tencent.wxcloudrun.common.ErrorCode;
import com.tencent.wxcloudrun.common.RequestContext;
import com.tencent.wxcloudrun.config.ApiResponse;
import com.tencent.wxcloudrun.controller.ApiController;
import com.tencent.wxcloudrun.router.ActionRouter;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 控制器层契约测试：验证响应结构、openid 头传递、业务错误码映射 */
class ApiControllerTest {

    @Test
    void successResponseShape() {
        ActionRouter router = mock(ActionRouter.class);
        when(router.dispatch(anyString(), any(RequestContext.class), anyMap()))
                .thenReturn(Map.of("list", "x"));

        ApiController c = new ApiController(router);
        Map<String, Object> body = new HashMap<>();
        body.put("action", "series.list");
        body.put("data", new HashMap<>());

        ResponseEntity<ApiResponse> resp = c.handle(body, "oABC123XYZ", "小程序", null);
        assertEquals(200, resp.getStatusCodeValue());
        ApiResponse out = resp.getBody();
        assertNotNull(out);
        assertEquals(0, out.getCode());
        assertEquals("ok", out.getMessage());
        assertNotNull(out.getRequestId());
        assertEquals("x", ((Map<?, ?>) out.getData()).get("list"));

        // openid 来自网关注入的 X-WX-OPENID，须原样传入上下文
        ArgumentCaptor<RequestContext> ctxCap = ArgumentCaptor.forClass(RequestContext.class);
        verify(router).dispatch(eq("series.list"), ctxCap.capture(), anyMap());
        assertEquals("oABC123XYZ", ctxCap.getValue().getOpenid());
    }

    @Test
    void bizErrorMappedToCode() {
        ActionRouter router = mock(ActionRouter.class);
        when(router.dispatch(anyString(), any(RequestContext.class), anyMap()))
                .thenThrow(new BizError(ErrorCode.QQ_NOT_BOUND, "请先绑定 QQ 号"));

        ApiController c = new ApiController(router);
        Map<String, Object> body = Map.of("action", "order.create", "data", new HashMap<>());
        ResponseEntity<ApiResponse> resp = c.handle(body, "", "", null);
        ApiResponse out = resp.getBody();
        assertNotNull(out);
        assertEquals(ErrorCode.QQ_NOT_BOUND, out.getCode());
        assertEquals("请先绑定 QQ 号", out.getMessage());
    }

    @Test
    void unknownExceptionMappedToInternal() {
        ActionRouter router = mock(ActionRouter.class);
        when(router.dispatch(anyString(), any(RequestContext.class), anyMap()))
                .thenThrow(new RuntimeException("db down"));

        ApiController c = new ApiController(router);
        ResponseEntity<ApiResponse> resp = c.handle(Map.of("action", "x", "data", new HashMap<>()), "", "", null);
        assertNotNull(resp.getBody());
        assertEquals(ErrorCode.INTERNAL, resp.getBody().getCode());
    }
}
