package com.tencent.wxcloudrun.service;

import com.tencent.wxcloudrun.common.BizError;
import com.tencent.wxcloudrun.common.ErrorCode;
import com.tencent.wxcloudrun.dao.*;
import com.tencent.wxcloudrun.domain.*;
import com.tencent.wxcloudrun.storage.CosStorage;
import com.tencent.wxcloudrun.util.Ids;
import com.tencent.wxcloudrun.util.Jsons;
import org.springframework.stereotype.Service;

import java.util.*;

/** 管理端：总览统计、期/插画/订单/绑定/水印管理、系统配置（需管理密钥，路由层已校验） */
@Service
public class AdminService {

    private final SeriesMapper seriesMapper;
    private final PictureMapper pictureMapper;
    private final OrderMapper orderMapper;
    private final UserBindMapper bindMapper;
    private final WatermarkMapper watermarkMapper;
    private final ConfigService configService;
    private final OrderService orderService;
    private final CosStorage storage;

    public AdminService(SeriesMapper seriesMapper, PictureMapper pictureMapper, OrderMapper orderMapper,
                        UserBindMapper bindMapper, WatermarkMapper watermarkMapper, ConfigService configService,
                        OrderService orderService, CosStorage storage) {
        this.seriesMapper = seriesMapper;
        this.pictureMapper = pictureMapper;
        this.orderMapper = orderMapper;
        this.bindMapper = bindMapper;
        this.watermarkMapper = watermarkMapper;
        this.configService = configService;
        this.orderService = orderService;
        this.storage = storage;
    }

    public Map<String, Object> login() {
        return one("role", "admin");
    }

    public Map<String, Object> overview() {
        OrderMapper.SalesAgg sales = orderMapper.aggregateSales();
        Map<String, Object> out = new HashMap<>();
        out.put("paidOrders", sales == null || sales.getPaidOrders() == null ? 0 : sales.getPaidOrders());
        out.put("totalAmount", sales == null || sales.getTotalAmount() == null ? 0 : sales.getTotalAmount());
        out.put("pendingOrders", orderMapper.countByStatus(0));
        out.put("closedOrders", orderMapper.countByStatus(2));
        out.put("boundUsers", bindMapper.countBound());
        out.put("watermarkDone", watermarkMapper.countByStatus("done"));
        out.put("watermarkTotal", watermarkMapper.countAll());
        return out;
    }

    // ---- 期管理 ----
    public Map<String, Object> seriesList() {
        return one("list", seriesMapper.listAll());
    }

    public Map<String, Object> seriesCreate(Map<String, Object> d) {
        Series s = new Series();
        s.setId(Ids.docId());
        s.setTitle(str(d.get("title"), "title"));
        s.setCoverUrl(str(d.get("coverUrl"), ""));
        s.setBundlePrice(num(d.get("bundlePrice"), 0).intValue());
        s.setPicCount(num(d.get("picCount"), 0).intValue());
        s.setSort(num(d.get("sort"), 0).intValue());
        s.setStatus("offline".equals(d.get("status")) ? "offline" : "online");
        s.setCreateTime(System.currentTimeMillis());
        s.setUpdateTime(s.getCreateTime());
        seriesMapper.create(s);
        return one("_id", s.getId());
    }

    public Map<String, Object> seriesUpdate(Map<String, Object> d) {
        Series s = new Series();
        s.setId(str(d.get("_id"), "_id"));
        if (d.containsKey("title")) s.setTitle(String.valueOf(d.get("title")));
        if (d.containsKey("coverUrl")) s.setCoverUrl(String.valueOf(d.get("coverUrl")));
        if (d.containsKey("bundlePrice")) s.setBundlePrice(num(d.get("bundlePrice"), 0).intValue());
        if (d.containsKey("picCount")) s.setPicCount(num(d.get("picCount"), 0).intValue());
        if (d.containsKey("sort")) s.setSort(num(d.get("sort"), 0).intValue());
        if (d.containsKey("status")) s.setStatus(String.valueOf(d.get("status")));
        s.setUpdateTime(System.currentTimeMillis());
        seriesMapper.update(s);
        return one("ok", true);
    }

    public Map<String, Object> seriesRemove(Map<String, Object> d) {
        seriesMapper.remove(str(d.get("_id"), "_id"));
        return one("ok", true);
    }

    // ---- 插画管理 ----
    public Map<String, Object> pictureList(Map<String, Object> d) {
        List<Picture> list;
        String seriesId = d == null ? null : (String) d.get("seriesId");
        if (seriesId != null && !seriesId.trim().isEmpty()) list = pictureMapper.listBySeries(seriesId);
        else list = pictureMapper.listAll();
        // 管理端查看：originUrl 返回签名 URL 便于核对；预览同样签名
        List<Map<String, Object>> out = new ArrayList<>();
        for (Picture p : list) {
            Map<String, Object> m = Jsons.readMap(Jsons.write(p));
            m.put("previewUrl", storage.signedUrl(p.getPreviewUrl()));
            m.put("originUrl", storage.signedUrl(p.getOriginUrl()));
            out.add(m);
        }
        return one("list", out);
    }

    public Map<String, Object> pictureCreate(Map<String, Object> d) {
        Picture p = new Picture();
        p.setId(Ids.docId());
        p.setSeriesId(str(d.get("seriesId"), "seriesId"));
        p.setName(str(d.get("name"), "name"));
        p.setPreviewUrl(str(d.get("previewUrl"), ""));
        p.setOriginUrl(str(d.get("originUrl"), ""));
        p.setPrice(num(d.get("price"), 99).intValue());
        p.setSort(num(d.get("sort"), 0).intValue());
        p.setCreateTime(System.currentTimeMillis());
        p.setUpdateTime(p.getCreateTime());
        pictureMapper.create(p);
        return one("_id", p.getId());
    }

    public Map<String, Object> pictureUpdate(Map<String, Object> d) {
        Picture p = new Picture();
        p.setId(str(d.get("_id"), "_id"));
        if (d.containsKey("seriesId")) p.setSeriesId(String.valueOf(d.get("seriesId")));
        if (d.containsKey("name")) p.setName(String.valueOf(d.get("name")));
        if (d.containsKey("previewUrl")) p.setPreviewUrl(String.valueOf(d.get("previewUrl")));
        if (d.containsKey("originUrl")) p.setOriginUrl(String.valueOf(d.get("originUrl")));
        if (d.containsKey("price")) p.setPrice(num(d.get("price"), 99).intValue());
        if (d.containsKey("sort")) p.setSort(num(d.get("sort"), 0).intValue());
        p.setUpdateTime(System.currentTimeMillis());
        pictureMapper.update(p);
        return one("ok", true);
    }

    public Map<String, Object> pictureRemove(Map<String, Object> d) {
        pictureMapper.remove(str(d.get("_id"), "_id"));
        return one("ok", true);
    }

    // ---- 订单 ----
    public Map<String, Object> orderList(Map<String, Object> d) {
        int limit = num(d == null ? null : d.get("limit"), 200).intValue();
        return one("list", orderMapper.listAll(limit));
    }

    public Map<String, Object> expireSweep() {
        return orderService.expireSweep();
    }

    // ---- 绑定 / 解绑 ----
    public Map<String, Object> bindList(Map<String, Object> d) {
        int limit = num(d == null ? null : d.get("limit"), 200).intValue();
        return one("list", bindMapper.listAll(limit));
    }

    public Map<String, Object> unbind(Map<String, Object> d) {
        String id = str(d.get("_id"), "_id");
        UserBind b = bindMapper.getById(id);
        if (b == null) throw new BizError(ErrorCode.INVALID_PARAM, "绑定记录不存在");
        long ts = System.currentTimeMillis();
        bindMapper.unbind(id, b.getQq() + "__unbound__" + ts, ts);
        return one("ok", true);
    }

    // ---- 配置 ----
    public Map<String, Object> configGet() {
        return one("values", configService.get());
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> configSave(Map<String, Object> d) {
        Object v = d == null ? null : d.get("values");
        Map<String, Object> values = v instanceof Map ? (Map<String, Object>) v : new HashMap<>();
        return one("values", configService.save(values));
    }

    // ---- 水印记录 ----
    public Map<String, Object> watermarkList(Map<String, Object> d) {
        int limit = num(d == null ? null : d.get("limit"), 200).intValue();
        List<WatermarkRecord> list = watermarkMapper.listAll(limit);
        for (WatermarkRecord w : list) w.setOutFileUrl(storage.signedUrl(w.getOutFileUrl()));
        return one("list", list);
    }

    // ---- helpers ----
    private static String str(Object v, String field) {
        if (v == null || String.valueOf(v).trim().isEmpty()) {
            throw new BizError(ErrorCode.INVALID_PARAM, "缺少参数：" + field);
        }
        return String.valueOf(v).trim();
    }

    private static Number num(Object v, Number def) {
        if (v == null) return def;
        try {
            return Double.parseDouble(String.valueOf(v));
        } catch (Exception e) {
            return def;
        }
    }

    private static Map<String, Object> one(String key, Object value) {
        Map<String, Object> m = new HashMap<>();
        m.put(key, value);
        return m;
    }
}
