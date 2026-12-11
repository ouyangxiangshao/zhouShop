package com.tencent.wxcloudrun.service;

import com.tencent.wxcloudrun.common.Assert;
import com.tencent.wxcloudrun.common.BizError;
import com.tencent.wxcloudrun.common.ErrorCode;
import com.tencent.wxcloudrun.common.RequestContext;
import com.tencent.wxcloudrun.dao.PictureMapper;
import com.tencent.wxcloudrun.dao.UserBindMapper;
import com.tencent.wxcloudrun.dao.UserPicMapper;
import com.tencent.wxcloudrun.dao.WatermarkMapper;
import com.tencent.wxcloudrun.domain.*;
import com.tencent.wxcloudrun.storage.CosStorage;
import com.tencent.wxcloudrun.util.Ids;
import com.tencent.wxcloudrun.util.Masks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;

/** 藏品双分类与批量水印：移动规则 / 署名校验 / QQ 只读快照 / 部分成功 */
@Service
public class CollectionService {
    private static final Logger log = LoggerFactory.getLogger(CollectionService.class);

    private final UserPicMapper userPicMapper;
    private final WatermarkMapper watermarkMapper;
    private final PictureMapper pictureMapper;
    private final UserBindMapper bindMapper;
    private final AuthService authService;
    private final WatermarkService watermarkService;
    private final CosStorage storage;

    public CollectionService(UserPicMapper userPicMapper, WatermarkMapper watermarkMapper,
                             PictureMapper pictureMapper, UserBindMapper bindMapper,
                             AuthService authService, WatermarkService watermarkService, CosStorage storage) {
        this.userPicMapper = userPicMapper;
        this.watermarkMapper = watermarkMapper;
        this.pictureMapper = pictureMapper;
        this.bindMapper = bindMapper;
        this.authService = authService;
        this.watermarkService = watermarkService;
        this.storage = storage;
    }

    /** D1 藏品列表：双分类，done 展示水印成品图（签名 URL） */
    public Map<String, Object> list(RequestContext ctx, String tabInput) {
        String tab = "done".equals(tabInput) ? "done" : "none";
        List<UserPic> rows = "done".equals(tab)
                ? userPicMapper.listWatermarked(ctx.getOpenid())
                : userPicMapper.listUnwatermarked(ctx.getOpenid());

        // 去重：picId 唯一（打包 + 单买可能重复记录）
        Map<String, UserPic> dedup = new LinkedHashMap<>();
        for (UserPic r : rows) dedup.putIfAbsent(r.getPicId(), r);

        List<Map<String, Object>> list = new ArrayList<>();
        for (UserPic r : dedup.values()) {
            Map<String, Object> m = new HashMap<>();
            m.put("picId", r.getPicId());
            m.put("picName", r.getPicName() == null ? "" : r.getPicName());
            m.put("watermarkStatus", r.getWatermarkStatus());
            m.put("createTime", r.getCreateTime());
            if ("done".equals(tab)) {
                m.put("outFileUrl", storage.signedUrl(r.getOutFileUrl()));
                m.put("previewUrl", "");
            } else {
                m.put("outFileUrl", "");
                // 未打水印阶段展示预览缩略图（从 picture 补全，保证名称与图不错位）
                Picture p = pictureMapper.get(r.getPicId());
                m.put("previewUrl", p == null ? "" : storage.signedUrl(p.getPreviewUrl()));
            }
            list.add(m);
        }

        Map<String, Object> out = new HashMap<>();
        out.put("tab", tab);
        out.put("list", list);
        return out;
    }

    /** D2 表单：署名记忆 + QQ 只读 */
    public Map<String, Object> form(RequestContext ctx) {
        UserBind bind = bindMapper.getActiveByOpenid(ctx.getOpenid());
        Assert.notNull(bind, ErrorCode.QQ_NOT_BOUND, "请先绑定 QQ 号");
        Map<String, Object> out = new HashMap<>();
        out.put("signature", bind.getLastSignature() == null ? "" : bind.getLastSignature());
        out.put("qq", bind.getQq());
        out.put("tiers", Arrays.asList(1, 2, 4));
        out.put("previewText", "透明平铺");
        return out;
    }

    /** D2 批量生成：署名仅汉字+字数档位、QQ 快照只读、逐张合成、部分成功 */
    public Map<String, Object> generate(RequestContext ctx, List<String> picIdsInput,
                                        String signatureInput, Integer tierInput) {
        UserBind bind = bindMapper.getActiveByOpenid(ctx.getOpenid());
        Assert.notNull(bind, ErrorCode.QQ_NOT_BOUND, "请先绑定 QQ 号");

        if (picIdsInput == null || picIdsInput.isEmpty()) {
            throw new BizError(ErrorCode.INVALID_PARAM, "请至少选择一张插画");
        }
        List<String> picIds = new ArrayList<>();
        for (String id : picIdsInput) {
            if (id != null && !id.trim().isEmpty() && !picIds.contains(id.trim())) picIds.add(id.trim());
        }

        String signature = validateSignature(signatureInput, tierInput);
        String qqSnapshot = bind.getQq();
        String batch = Ids.batchId();

        // 逐张校验归属与状态；本批锁定（已有 done 记录拒绝）
        List<UserPic> owned = new ArrayList<>();
        for (String picId : picIds) {
            UserPic up = userPicMapper.getByOpenidAndPic(ctx.getOpenid(), picId);
            Assert.notNull(up, ErrorCode.PICTURE_NOT_OWNED, "该图未购买，无法操作");
            Assert.isTrue(!"done".equals(up.getWatermarkStatus()),
                    ErrorCode.PICTURE_NOT_OWNED, "该图已完成水印，不可重做");
            WatermarkRecord rec = watermarkMapper.getByOpenidAndPic(ctx.getOpenid(), picId);
            Assert.isTrue(!(rec != null && "done".equals(rec.getStatus())),
                    ErrorCode.PICTURE_NOT_OWNED, "该图已锁定署名，不可重做");
            owned.add(up);
        }

        long now = System.currentTimeMillis();
        // 逐张建记录并标记合成中
        for (UserPic up : owned) {
            WatermarkRecord existing = watermarkMapper.getByOpenidAndPic(ctx.getOpenid(), up.getPicId());
            if (existing != null) {
                existing.setBatchId(batch);
                existing.setSignature(signature);
                existing.setQqSnapshot(qqSnapshot);
                existing.setStatus("processing");
                existing.setOutFileUrl("");
                existing.setCreateTime(now);
                existing.setErrorMsg("");
                existing.setDoneTime(null);
                watermarkMapper.update(existing);
            } else {
                WatermarkRecord w = new WatermarkRecord();
                w.setId(Ids.docId());
                w.setOpenid(ctx.getOpenid());
                w.setPicId(up.getPicId());
                w.setBatchId(batch);
                w.setSignature(signature);
                w.setQqSnapshot(qqSnapshot);
                w.setOutFileUrl("");
                w.setStatus("processing");
                w.setCreateTime(now);
                watermarkMapper.create(w);
            }
            userPicMapper.markProcessing(up.getId());
        }

        // 后端逐张合成（同步处理，页面退出不影响后端任务）
        Map<String, String> originMap = new HashMap<>();
        List<Picture> pics = pictureMapper.getMany(picIds);
        for (Picture p : pics) originMap.put(p.getId(), p.getOriginUrl());

        int done = 0;
        int failed = 0;
        String ownerMask = Masks.mask(ctx.getOpenid());
        for (UserPic up : owned) {
            WatermarkRecord rec = watermarkMapper.getByOpenidAndPic(ctx.getOpenid(), up.getPicId());
            String originKey = originMap.get(up.getPicId());
            if (originKey == null || originKey.isEmpty()) {
                markFailed(up, rec, "高清原图缺失");
                failed++;
                continue;
            }
            try {
                String outKey = watermarkService.composite(originKey, signature, qqSnapshot, ownerMask);
                rec.setStatus("done");
                rec.setOutFileUrl(outKey);
                rec.setDoneTime(System.currentTimeMillis());
                watermarkMapper.update(rec);
                userPicMapper.markDone(up.getId(), outKey, System.currentTimeMillis());
                done++;
            } catch (Exception e) {
                log.error("水印合成失败 picId={} err={}", Masks.mask(up.getPicId()), e.getMessage());
                markFailed(up, rec, e.getMessage() == null ? "合成失败" : e.getMessage());
                failed++;
            }
        }

        // 更新署名记忆（下次默认带入）；本批锁定不影响新批换名
        authService.updateSignature(ctx.getOpenid(), signature);

        Map<String, Object> out = new HashMap<>();
        out.put("batchId", batch);
        out.put("total", owned.size());
        out.put("done", done);
        out.put("failed", failed);
        out.put("status", "finished");
        return out;
    }

    /** 进度查询（轮询） */
    public Map<String, Object> progress(RequestContext ctx, String batchId) {
        if (batchId == null || batchId.trim().isEmpty()) {
            throw new BizError(ErrorCode.INVALID_PARAM, "缺少参数：batchId");
        }
        List<WatermarkRecord> rows = watermarkMapper.listByBatch(batchId);
        int done = 0, failed = 0, processing = 0;
        for (WatermarkRecord r : rows) {
            if (!ctx.getOpenid().equals(r.getOpenid())) continue;
            if ("done".equals(r.getStatus())) done++;
            else if ("failed".equals(r.getStatus())) failed++;
            else if ("processing".equals(r.getStatus())) processing++;
        }
        int total = done + failed + processing;
        String status = processing > 0 ? "processing"
                : (failed > 0 && done == 0 ? "failed" : "finished");
        Map<String, Object> out = new HashMap<>();
        out.put("total", total);
        out.put("done", done);
        out.put("failed", failed);
        out.put("processing", processing);
        out.put("status", status);
        return out;
    }

    /** 下载成品：返回水印成品签名 URL（可重复下载），绝不返回原图 */
    public Map<String, Object> download(RequestContext ctx, String picId) {
        if (picId == null || picId.trim().isEmpty()) {
            throw new BizError(ErrorCode.INVALID_PARAM, "缺少参数：picId");
        }
        UserPic up = userPicMapper.getByOpenidAndPic(ctx.getOpenid(), picId);
        Assert.notNull(up, ErrorCode.PICTURE_NOT_OWNED, "该图未购买");
        Assert.isTrue("done".equals(up.getWatermarkStatus()) && up.getOutFileUrl() != null && !up.getOutFileUrl().isEmpty(),
                ErrorCode.PICTURE_NOT_OWNED, "成品尚未生成");
        Map<String, Object> out = new HashMap<>();
        out.put("fileID", storage.signedUrl(up.getOutFileUrl()));
        out.put("picName", up.getPicName() == null ? "" : up.getPicName());
        return out;
    }

    private void markFailed(UserPic up, WatermarkRecord rec, String msg) {
        if (rec != null) {
            rec.setStatus("failed");
            rec.setErrorMsg(msg);
            watermarkMapper.update(rec);
        }
        userPicMapper.markFailed(up.getId());
    }

    /** 署名：仅中文汉字，字数必须等于档位（1/2/4） */
    private String validateSignature(String value, Integer tier) {
        if (value == null || value.trim().isEmpty()) {
            throw new BizError(ErrorCode.INVALID_PARAM, "请填写署名");
        }
        String v = value.trim();
        if (!v.matches("[\\u4e00-\\u9fa5]+")) {
            throw new BizError(ErrorCode.SIGNATURE_NOT_HANZI, "署名只能填写中文汉字");
        }
        if (tier == null || !(tier == 1 || tier == 2 || tier == 4)) {
            throw new BizError(ErrorCode.INVALID_PARAM, "署名档位只能为 1/2/4");
        }
        if (v.length() != tier) {
            throw new BizError(ErrorCode.SIGNATURE_TIER_MISMATCH, "署名字数与所选档位不符");
        }
        return v;
    }
}
