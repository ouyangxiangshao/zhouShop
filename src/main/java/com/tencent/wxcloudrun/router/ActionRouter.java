package com.tencent.wxcloudrun.router;

import com.tencent.wxcloudrun.common.*;
import com.tencent.wxcloudrun.config.AppConfig;
import com.tencent.wxcloudrun.domain.UserBind;
import com.tencent.wxcloudrun.service.*;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 路由层：action → {handler, auth} 映射 + 鉴权分发。不写业务逻辑。
 * auth: public 登录前 | buyer 需 openid | bind 需 openid+绑定QQ | admin 需管理密钥
 */
@Component
public class ActionRouter {

    /** 处理器函数式接口 */
    @FunctionalInterface
    public interface Handler {
        Object handle(RequestContext ctx, Map<String, Object> data);
    }

    private static class Route {
        final Handler handler;
        final String auth;
        Route(Handler handler, String auth) {
            this.handler = handler;
            this.auth = auth;
        }
    }

    private final Map<String, Route> routes = new HashMap<>();
    private final AuthService authService;
    private final CatalogService catalogService;
    private final OrderService orderService;
    private final CollectionService collectionService;
    private final AdminService adminService;
    private final AppConfig cfg;

    public ActionRouter(AuthService authService, CatalogService catalogService, OrderService orderService,
                        CollectionService collectionService, AdminService adminService, AppConfig cfg) {
        this.authService = authService;
        this.catalogService = catalogService;
        this.orderService = orderService;
        this.collectionService = collectionService;
        this.adminService = adminService;
        this.cfg = cfg;
        register();
    }

    private void register() {
        // 买家/公开
        add("auth.login", "public", (c, d) -> authService.login(c));
        add("bind.setQQ", "buyer", (c, d) -> authService.setQQ(c, (String) d.get("qq")));
        add("series.list", "buyer", (c, d) -> catalogService.seriesList());
        add("series.detail", "buyer", (c, d) -> catalogService.seriesDetail(c, (String) d.get("seriesId")));
        add("order.quote", "bind", (c, d) -> orderService.quote(c, (String) d.get("seriesId"),
                strList(d.get("picIds")), (String) d.get("buyType")));
        add("order.create", "bind", (c, d) -> orderService.create(c, (String) d.get("seriesId"),
                strList(d.get("picIds")), (String) d.get("buyType")));
        add("order.pay", "buyer", (c, d) -> orderService.pay(c, (String) d.get("orderId")));
        add("order.cancel", "buyer", (c, d) -> orderService.cancel(c, (String) d.get("orderId")));
        add("collection.list", "buyer", (c, d) -> collectionService.list(c, (String) d.get("tab")));
        add("watermark.form", "bind", (c, d) -> collectionService.form(c));
        add("watermark.generate", "bind", (c, d) -> collectionService.generate(c,
                strList(d.get("picIds")), (String) d.get("signature"), toInt(d.get("tier"))));
        add("watermark.progress", "buyer", (c, d) -> collectionService.progress(c, (String) d.get("batchId")));
        add("collection.download", "buyer", (c, d) -> collectionService.download(c, (String) d.get("picId")));

        // 管理端
        add("admin.login", "admin", (c, d) -> adminService.login());
        add("admin.overview", "admin", (c, d) -> adminService.overview());
        add("admin.series.list", "admin", (c, d) -> adminService.seriesList());
        add("admin.series.create", "admin", (c, d) -> adminService.seriesCreate(d));
        add("admin.series.update", "admin", (c, d) -> adminService.seriesUpdate(d));
        add("admin.series.remove", "admin", (c, d) -> adminService.seriesRemove(d));
        add("admin.picture.list", "admin", (c, d) -> adminService.pictureList(d));
        add("admin.picture.create", "admin", (c, d) -> adminService.pictureCreate(d));
        add("admin.picture.update", "admin", (c, d) -> adminService.pictureUpdate(d));
        add("admin.picture.remove", "admin", (c, d) -> adminService.pictureRemove(d));
        add("admin.order.list", "admin", (c, d) -> adminService.orderList(d));
        add("admin.order.expireSweep", "admin", (c, d) -> adminService.expireSweep());
        add("admin.bind.list", "admin", (c, d) -> adminService.bindList(d));
        add("admin.bind.unbind", "admin", (c, d) -> adminService.unbind(d));
        add("admin.config.get", "admin", (c, d) -> adminService.configGet());
        add("admin.config.save", "admin", (c, d) -> adminService.configSave(d));
        add("admin.watermark.list", "admin", (c, d) -> adminService.watermarkList(d));
    }

    private void add(String action, String auth, Handler handler) {
        routes.put(action, new Route(handler, auth));
    }

    /** 分发：鉴权 → 执行。返回业务数据对象（由 Controller 包统一响应）。 */
    public Object dispatch(String action, RequestContext ctx, Map<String, Object> data) {
        Route route = routes.get(action);
        if (route == null) {
            throw new BizError(ErrorCode.INVALID_PARAM, "未知操作：" + (action == null ? "(empty)" : action));
        }
        switch (route.auth) {
            case "admin":
                requireAdmin(ctx, data);
                break;
            case "buyer":
                requireBuyer(ctx, false);
                break;
            case "bind":
                requireBuyer(ctx, true);
                break;
            default:
                break; // public
        }
        return route.handler.handle(ctx, data);
    }

    private void requireBuyer(RequestContext ctx, boolean needBind) {
        if (ctx.getOpenid() == null || ctx.getOpenid().isEmpty()) {
            throw new BizError(ErrorCode.UNAUTHORIZED, "登录状态失效，请重新进入小程序");
        }
        if (needBind) {
            UserBind bind = authService.getActiveBind(ctx.getOpenid());
            if (bind == null) throw new BizError(ErrorCode.QQ_NOT_BOUND, "请先绑定 QQ 号");
            ctx.setBind(new RequestContext.UserBindSnap(bind.getQq(), bind.getLastSignature()));
        }
    }

    private void requireAdmin(RequestContext ctx, Map<String, Object> data) {
        cfg.requireAdminSecret();
        Object secret = data.get("__adminSecret");
        // HTTP 直连通道：未配置 HTTP_ADMIN_TOKEN 时以 ADMIN_SECRET 校验
        String expected = cfg.getAdminSecret();
        if (secret == null || !expected.equals(String.valueOf(secret))) {
            throw new BizError(ErrorCode.ADMIN_UNAUTHORIZED, "管理员验证失败");
        }
        ctx.setAdminCall(true);
    }

    private static List<String> strList(Object v) {
        List<String> out = new ArrayList<>();
        if (v instanceof List) {
            for (Object o : (List<?>) v) {
                if (o != null) {
                    String s = String.valueOf(o).trim();
                    if (!s.isEmpty()) out.add(s);
                }
            }
        }
        return out;
    }

    private static Integer toInt(Object v) {
        if (v == null) return null;
        try {
            return (int) Math.round(Double.parseDouble(String.valueOf(v)));
        } catch (Exception e) {
            return null;
        }
    }
}
