package com.tencent.wxcloudrun.service;

import com.tencent.wxcloudrun.common.Assert;
import com.tencent.wxcloudrun.common.BizError;
import com.tencent.wxcloudrun.common.ErrorCode;
import com.tencent.wxcloudrun.common.RequestContext;
import com.tencent.wxcloudrun.config.AppConfig;
import com.tencent.wxcloudrun.dao.*;
import com.tencent.wxcloudrun.domain.Order;
import com.tencent.wxcloudrun.domain.Picture;
import com.tencent.wxcloudrun.domain.Series;
import com.tencent.wxcloudrun.domain.UserBind;
import com.tencent.wxcloudrun.domain.UserPic;
import com.tencent.wxcloudrun.util.Ids;
import com.tencent.wxcloudrun.util.Jsons;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** 订单与选图结算：算价引擎 / 比价自动切打包 / 幂等支付发权限 / 作废关单 */
@Service
public class OrderService {

    private final SeriesMapper seriesMapper;
    private final PictureMapper pictureMapper;
    private final UserPicMapper userPicMapper;
    private final OrderMapper orderMapper;
    private final UserBindMapper bindMapper;
    private final ConfigService configService;
    private final AppConfig appConfig;

    public OrderService(SeriesMapper seriesMapper, PictureMapper pictureMapper, UserPicMapper userPicMapper,
                        OrderMapper orderMapper, UserBindMapper bindMapper,
                        ConfigService configService, AppConfig appConfig) {
        this.seriesMapper = seriesMapper;
        this.pictureMapper = pictureMapper;
        this.userPicMapper = userPicMapper;
        this.orderMapper = orderMapper;
        this.bindMapper = bindMapper;
        this.configService = configService;
        this.appConfig = appConfig;
    }

    /** 算价结果 */
    public static class Quote {
        public String seriesId;
        public int amount;
        public String buyType;
        public boolean autoSwitched;
        public List<String> picIds;
        public List<String> selectablePicIds;
        public List<String> purchasedPicIds;
        public int bundlePrice;
    }

    /** 统一算价引擎（quote / create 共用，避免逻辑分叉） */
    public Quote calcQuote(String openid, String seriesId, List<String> picIdsInput, String buyTypeInput) {
        Series series = seriesMapper.get(seriesId);
        Assert.isTrue(series != null && "online".equals(series.getStatus()),
                ErrorCode.SERIES_NOT_FOUND, "该期不存在或已下架");

        List<Picture> pictures = pictureMapper.listBySeries(seriesId);
        Assert.isTrue(!pictures.isEmpty(), ErrorCode.PICTURE_NOT_FOUND, "本期暂无插画");

        List<String> allIds = new ArrayList<>();
        Map<String, Integer> priceMap = new HashMap<>();
        for (Picture p : pictures) {
            allIds.add(p.getId());
            priceMap.put(p.getId(), p.getPrice() == null ? 99 : p.getPrice());
        }

        // 已购图不重复扣费：从可购清单中剔除
        List<String> purchased = userPicMapper.getPurchasedPicIds(openid, seriesId);
        Set<String> purchasedSet = new HashSet<>(purchased);
        List<String> selectable = new ArrayList<>();
        for (String id : allIds) if (!purchasedSet.contains(id)) selectable.add(id);

        int bundlePrice = series.getBundlePrice() == null ? 0 : series.getBundlePrice();
        Quote q = new Quote();
        q.seriesId = seriesId;
        q.selectablePicIds = selectable;
        q.purchasedPicIds = purchased;
        q.bundlePrice = bundlePrice;

        if (selectable.isEmpty()) {
            q.amount = 0;
            q.buyType = "single";
            q.autoSwitched = false;
            q.picIds = new ArrayList<>();
            return q;
        }

        String buyType = "package".equals(buyTypeInput) ? "package" : "single";
        List<String> picIds = new ArrayList<>();
        if (picIdsInput != null) {
            for (String id : picIdsInput) {
                if (id != null && allIds.contains(id) && selectable.contains(id) && !picIds.contains(id)) {
                    picIds.add(id);
                }
            }
        }
        if (picIds.isEmpty() && "single".equals(buyType)) {
            throw new BizError(ErrorCode.INVALID_PARAM, "所选插画已购买或不属于本期");
        }

        int singleSum = 0;
        for (String id : picIds) singleSum += priceMap.getOrDefault(id, 0);
        boolean autoSwitched = false;

        // 比价自动切打包：单买合计 > 打包价 → 切 package + 默认本期全部未购图，不弹窗
        if ("single".equals(buyType) && bundlePrice > 0 && singleSum > bundlePrice) {
            buyType = "package";
            picIds = new ArrayList<>(selectable);
            autoSwitched = true;
        }
        if ("package".equals(buyType)) {
            picIds = new ArrayList<>(selectable);
        }

        int amount = "package".equals(buyType) ? bundlePrice : singleSum;
        q.amount = amount;
        q.buyType = buyType;
        q.autoSwitched = autoSwitched;
        q.picIds = picIds;
        return q;
    }

    /** 结算预览 */
    public Map<String, Object> quote(RequestContext ctx, String seriesId, List<String> picIds, String buyType) {
        if (seriesId == null || seriesId.trim().isEmpty()) {
            throw new BizError(ErrorCode.INVALID_PARAM, "缺少参数：seriesId");
        }
        Quote q = calcQuote(ctx.getOpenid(), seriesId, picIds, buyType);
        Map<String, Object> out = new HashMap<>();
        out.put("amount", q.amount);
        out.put("buyType", q.buyType);
        out.put("autoSwitched", q.autoSwitched);
        out.put("picIds", q.picIds);
        out.put("selectablePicIds", q.selectablePicIds);
        out.put("purchasedPicIds", q.purchasedPicIds);
        return out;
    }

    /** 下单：重新算价落库，待支付，不发权限 */
    @Transactional
    public Map<String, Object> create(RequestContext ctx, String seriesId, List<String> picIds, String buyType) {
        if (seriesId == null || seriesId.trim().isEmpty()) {
            throw new BizError(ErrorCode.INVALID_PARAM, "缺少参数：seriesId");
        }
        UserBind bind = bindMapper.getActiveByOpenid(ctx.getOpenid());
        Assert.notNull(bind, ErrorCode.QQ_NOT_BOUND, "请先绑定 QQ 号");

        Quote q = calcQuote(ctx.getOpenid(), seriesId, picIds, buyType);
        Assert.isTrue(!q.picIds.isEmpty() || "package".equals(q.buyType),
                ErrorCode.INVALID_PARAM, "没有可购买的图片");

        // 限购：单 QQ 单期限购（后台可配），已下单/购买本期则拒绝重复下单
        int limit = configService.intVal("limitPerQqSeries", appConfig.getLimitPerQqSeries());
        List<Order> activeOrders = orderMapper.listByOpenid(ctx.getOpenid(), 1000);
        int boughtThisSeries = 0;
        for (Order o : activeOrders) {
            if (seriesId.equals(o.getSeriesId()) && (o.getPayStatus() == 0 || o.getPayStatus() == 1)) {
                boughtThisSeries++;
            }
        }
        if (boughtThisSeries >= limit) {
            throw new BizError(ErrorCode.PURCHASE_LIMIT, "本期已达限购上限");
        }

        long expireMinutes = configService.longVal("orderExpireMinutes", appConfig.getOrderExpireMinutes());
        long now = System.currentTimeMillis();
        String oid = Ids.orderId();

        Order o = new Order();
        o.setId(Ids.docId());
        o.setOrderId(oid);
        o.setOpenid(ctx.getOpenid());
        o.setQqSnapshot(bind.getQq());
        o.setSeriesId(seriesId);
        o.setPicIds(Jsons.write("package".equals(q.buyType) ? Collections.singletonList("all") : q.picIds));
        o.setUnlockPicIds(Jsons.write(q.picIds));
        o.setGrantedPicIds(Jsons.write(new ArrayList<String>()));
        o.setAmount(q.amount);
        o.setBuyType(q.buyType);
        o.setPayStatus(0);
        o.setExpireTime(now + expireMinutes * 60 * 1000);
        o.setCreateTime(now);
        o.setPayTime(0L);
        o.setCloseTime(0L);
        o.setCloseReason("");
        o.setTransactionId("");
        orderMapper.create(o);

        Map<String, Object> out = new HashMap<>();
        out.put("orderId", oid);
        out.put("amount", q.amount);
        out.put("buyType", q.buyType);
        out.put("payStatus", 0);
        out.put("expireTime", o.getExpireTime());
        // 模拟支付模式，真实 JSAPI 接入位预留
        Map<String, Object> payParams = new HashMap<>();
        payParams.put("mock", "wechat".equalsIgnoreCase(appConfig.getPayMode()) ? false : true);
        payParams.put("orderId", oid);
        payParams.put("amount", q.amount);
        out.put("payParams", payParams);
        return out;
    }

    /** 支付回调（模拟）：校验金额/状态 → 幂等发权限。真实支付回调复用本方法内部逻辑。 */
    @Transactional
    public Map<String, Object> pay(RequestContext ctx, String orderId) {
        if (orderId == null || orderId.trim().isEmpty()) {
            throw new BizError(ErrorCode.INVALID_PARAM, "缺少参数：orderId");
        }
        Order order = orderMapper.getByOrderId(orderId);
        Assert.notNull(order, ErrorCode.ORDER_NOT_FOUND, "订单不存在");
        Assert.isTrue(orderId.equals(order.getOrderId()) && order.getOpenid().equals(ctx.getOpenid()),
                ErrorCode.UNAUTHORIZED, "无权操作该订单");

        if (order.getPayStatus() == 1) {
            Map<String, Object> out = new HashMap<>();
            out.put("payStatus", 1);
            out.put("grantedPicIds", Jsons.readStringList(order.getGrantedPicIds()));
            out.put("idempotent", true);
            return out;
        }
        if (order.getPayStatus() == 2) {
            throw new BizError(ErrorCode.ORDER_STATE, "订单已关闭，请重新下单");
        }
        if (System.currentTimeMillis() > (order.getExpireTime() == null ? 0 : order.getExpireTime())) {
            orderMapper.compareAndSetPayStatus(order.getId(), 0, 2,
                    System.currentTimeMillis(), null, System.currentTimeMillis(), "expired");
            throw new BizError(ErrorCode.ORDER_STATE, "订单已超时关闭，请重新下单");
        }

        long now = System.currentTimeMillis();
        String txId = "MOCK" + now;
        int claimed = orderMapper.compareAndSetPayStatus(order.getId(), 0, 1, now, txId, null, null);
        if (claimed == 0) {
            Order fresh = orderMapper.getById(order.getId());
            Map<String, Object> out = new HashMap<>();
            out.put("payStatus", 1);
            out.put("grantedPicIds", fresh == null ? new ArrayList<>() : Jsons.readStringList(fresh.getGrantedPicIds()));
            out.put("idempotent", true);
            return out;
        }

        // 发权限：逐张写 user_pic（唯一索引 + 存在则跳过，幂等）
        List<String> unlockIds = Jsons.readStringList(order.getUnlockPicIds());
        List<Picture> pictures = pictureMapper.getMany(unlockIds);
        Map<String, String> nameMap = new HashMap<>();
        for (Picture p : pictures) nameMap.put(p.getId(), p.getName());

        List<String> granted = new ArrayList<>();
        for (String picId : unlockIds) {
            UserPic owned = userPicMapper.getByOpenidAndPic(ctx.getOpenid(), picId);
            if (owned != null) continue;
            UserPic u = new UserPic();
            u.setId(Ids.docId());
            u.setOpenid(ctx.getOpenid());
            u.setPicId(picId);
            u.setSeriesId(order.getSeriesId());
            u.setBuyType(order.getBuyType());
            u.setWatermarkStatus("none");
            u.setOrderId(order.getOrderId());
            u.setPicName(nameMap.getOrDefault(picId, ""));
            u.setCreateTime(now);
            try {
                userPicMapper.create(u);
                granted.add(picId);
            } catch (Exception ignore) {
                // 唯一键冲突：并发下已发放，跳过
            }
        }
        orderMapper.updateGranted(order.getId(), Jsons.write(granted));

        Map<String, Object> out = new HashMap<>();
        out.put("payStatus", 1);
        out.put("grantedPicIds", granted);
        out.put("idempotent", false);
        return out;
    }

    /** 主动取消/失败作废：不发权限、释放名额 */
    public Map<String, Object> cancel(RequestContext ctx, String orderId) {
        if (orderId == null || orderId.trim().isEmpty()) {
            throw new BizError(ErrorCode.INVALID_PARAM, "缺少参数：orderId");
        }
        Order order = orderMapper.getByOrderId(orderId);
        Assert.notNull(order, ErrorCode.ORDER_NOT_FOUND, "订单不存在");
        Assert.isTrue(order.getOpenid().equals(ctx.getOpenid()), ErrorCode.UNAUTHORIZED, "无权操作该订单");
        Assert.isTrue(order.getPayStatus() == 0, ErrorCode.ORDER_STATE, "订单状态不允许取消");
        orderMapper.compareAndSetPayStatus(order.getId(), 0, 2,
                null, null, System.currentTimeMillis(), "cancelled");
        Map<String, Object> out = new HashMap<>();
        out.put("payStatus", 2);
        return out;
    }

    /** 超时关单（管理端/定时调用） */
    public Map<String, Object> expireSweep() {
        long now = System.currentTimeMillis();
        List<Order> expired = orderMapper.listExpired(now);
        int closed = 0;
        for (Order o : expired) {
            int n = orderMapper.compareAndSetPayStatus(o.getId(), 0, 2, null, null, now, "expired");
            if (n > 0) closed++;
        }
        Map<String, Object> out = new HashMap<>();
        out.put("closed", closed);
        return out;
    }
}
