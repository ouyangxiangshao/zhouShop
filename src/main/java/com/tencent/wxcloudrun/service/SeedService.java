package com.tencent.wxcloudrun.service;

import com.tencent.wxcloudrun.config.AppConfig;
import com.tencent.wxcloudrun.dao.PictureMapper;
import com.tencent.wxcloudrun.dao.SeriesMapper;
import com.tencent.wxcloudrun.domain.Picture;
import com.tencent.wxcloudrun.domain.Series;
import com.tencent.wxcloudrun.storage.CosStorage;
import com.tencent.wxcloudrun.util.Ids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

/**
 * 种子数据导入器：仅在传入 --seed 参数时运行（java -jar app.jar --seed）。
 * 从本地目录读取示例图 → 上传 COS → 写入 series/picture 表。
 * 正式环境请勿带 --seed 启动；正式数据走管理后台录入。
 */
@Component
@ConditionalOnProperty(name = "app.seed", havingValue = "true")
public class SeedService implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SeedService.class);

    private static final List<String> SERIES_TITLES = Arrays.asList("可爱小兔", "狗狗猫猫", "奶油萌宠");
    private static final int BUNDLE_PRICE = 233;
    private static final int PRICE = 99;
    private static final String[] PIC_NAMES = {"可爱一", "可爱二", "可爱三", "可爱四", "可爱五", "可爱六", "可爱七", "可爱八", "可爱九"};

    @Value("${app.seed-dir:./seed/previews}")
    private String previewDir;
    @Value("${app.seed-origin-dir:./seed/originals}")
    private String originDir;

    private final CosStorage storage;
    private final SeriesMapper seriesMapper;
    private final PictureMapper pictureMapper;
    private final AppConfig cfg;

    public SeedService(CosStorage storage, SeriesMapper seriesMapper, PictureMapper pictureMapper, AppConfig cfg) {
        this.storage = storage;
        this.seriesMapper = seriesMapper;
        this.pictureMapper = pictureMapper;
        this.cfg = cfg;
    }

    @Override
    public void run(ApplicationArguments args) {
        cfg.requireCos();
        long now = System.currentTimeMillis();
        Path previewRoot = Paths.get(previewDir);
        Path originRoot = Paths.get(originDir);
        log.info("开始导入种子数据 preview={} origin={}", previewRoot.toAbsolutePath(), originRoot.toAbsolutePath());

        // 封面：第 1 期第一张预览图
        String coverKey = cfg.getCosOutPrefix() + "seed/cover_1.png";
        byte[] coverBytes = read(previewRoot.resolve("preview_1.png"));
        storage.uploadBytes(coverKey, coverBytes, "image/png");

        for (int si = 0; si < SERIES_TITLES.size(); si++) {
            Series s = new Series();
            s.setId(Ids.docId());
            s.setTitle(SERIES_TITLES.get(si));
            s.setCoverUrl(coverKey);
            s.setBundlePrice(BUNDLE_PRICE);
            s.setPicCount(PIC_NAMES.length);
            s.setSort(si + 1);
            s.setStatus("online");
            s.setCreateTime(now);
            s.setUpdateTime(now);
            seriesMapper.create(s);

            for (int i = 0; i < PIC_NAMES.length; i++) {
                int n = i + 1;
                String pvKey = cfg.getCosOutPrefix() + "seed/preview_" + (si + 1) + "_" + n + ".png";
                String ogKey = cfg.getCosOriginPrefix() + "series" + (si + 1) + "/origin_" + n + ".png";
                storage.uploadBytes(pvKey, read(previewRoot.resolve("preview_" + n + ".png")), "image/png");
                storage.uploadBytes(ogKey, read(originRoot.resolve("origin_" + n + ".png")), "image/png");

                Picture p = new Picture();
                p.setId(Ids.docId());
                p.setSeriesId(s.getId());
                p.setName(PIC_NAMES[i]);
                p.setPreviewUrl(pvKey);
                p.setOriginUrl(ogKey); // 私有：仅后端合成读取
                p.setPrice(PRICE);
                p.setSort(i);
                p.setCreateTime(now);
                p.setUpdateTime(now);
                pictureMapper.create(p);
            }
        }
        log.info("种子数据导入完成：{} 期 / {} 张插画", SERIES_TITLES.size(), SERIES_TITLES.size() * PIC_NAMES.length);
    }

    private byte[] read(Path p) {
        try {
            return Files.readAllBytes(p);
        } catch (IOException e) {
            throw new IllegalStateException("读取种子图片失败: " + p.toAbsolutePath()
                    + "（请用 --app.seed-dir 和 --app.seed-origin-dir 指定正确目录）", e);
        }
    }
}
