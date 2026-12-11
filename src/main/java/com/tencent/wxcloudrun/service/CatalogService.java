package com.tencent.wxcloudrun.service;

import com.tencent.wxcloudrun.common.BizError;
import com.tencent.wxcloudrun.common.ErrorCode;
import com.tencent.wxcloudrun.common.RequestContext;
import com.tencent.wxcloudrun.dao.PictureMapper;
import com.tencent.wxcloudrun.dao.SeriesMapper;
import com.tencent.wxcloudrun.dao.UserPicMapper;
import com.tencent.wxcloudrun.domain.Picture;
import com.tencent.wxcloudrun.domain.Series;
import com.tencent.wxcloudrun.storage.CosStorage;
import org.springframework.stereotype.Service;

import java.util.*;

/** 浏览：B1 期封面列表 + C1 选图结算页数据（绝不返回 originUrl） */
@Service
public class CatalogService {

    private final SeriesMapper seriesMapper;
    private final PictureMapper pictureMapper;
    private final UserPicMapper userPicMapper;
    private final CosStorage storage;

    public CatalogService(SeriesMapper seriesMapper, PictureMapper pictureMapper,
                          UserPicMapper userPicMapper, CosStorage storage) {
        this.seriesMapper = seriesMapper;
        this.pictureMapper = pictureMapper;
        this.userPicMapper = userPicMapper;
        this.storage = storage;
    }

    /** B1 首页：期封面列表 */
    public Map<String, Object> seriesList() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Series s : seriesMapper.listOnline()) {
            Map<String, Object> m = new HashMap<>();
            m.put("_id", s.getId());
            m.put("title", s.getTitle());
            m.put("coverUrl", storage.signedUrl(s.getCoverUrl()));
            m.put("bundlePrice", s.getBundlePrice() == null ? 0 : s.getBundlePrice());
            int count = s.getPicCount() != null ? s.getPicCount() : pictureMapper.listBySeries(s.getId()).size();
            m.put("picCount", count);
            m.put("sort", s.getSort() == null ? 0 : s.getSort());
            list.add(m);
        }
        Map<String, Object> out = new HashMap<>();
        out.put("list", list);
        return out;
    }

    /** C1 选图结算页：返回预览图（签名 URL），不返回高清原图地址 */
    public Map<String, Object> seriesDetail(RequestContext ctx, String seriesId) {
        if (seriesId == null || seriesId.trim().isEmpty()) {
            throw new BizError(ErrorCode.INVALID_PARAM, "缺少参数：seriesId");
        }
        Series series = seriesMapper.get(seriesId);
        if (series == null || !"online".equals(series.getStatus())) {
            throw new BizError(ErrorCode.SERIES_NOT_FOUND, "该期不存在或已下架");
        }

        List<Picture> pictures = pictureMapper.listBySeries(seriesId);
        List<String> purchased = userPicMapper.getPurchasedPicIds(ctx.getOpenid(), seriesId);
        Set<String> purchasedSet = new HashSet<>(purchased);

        List<Map<String, Object>> picList = new ArrayList<>();
        for (Picture p : pictures) {
            Map<String, Object> m = new HashMap<>();
            m.put("_id", p.getId());
            m.put("name", p.getName());
            m.put("previewUrl", storage.signedUrl(p.getPreviewUrl()));
            m.put("price", p.getPrice() == null ? 99 : p.getPrice());
            m.put("purchased", purchasedSet.contains(p.getId()));
            picList.add(m);
        }

        Map<String, Object> s = new HashMap<>();
        s.put("_id", series.getId());
        s.put("title", series.getTitle());
        s.put("coverUrl", storage.signedUrl(series.getCoverUrl()));
        s.put("bundlePrice", series.getBundlePrice() == null ? 0 : series.getBundlePrice());

        Map<String, Object> out = new HashMap<>();
        out.put("series", s);
        out.put("pictures", picList);
        out.put("purchasedPicIds", purchased);
        return out;
    }
}
