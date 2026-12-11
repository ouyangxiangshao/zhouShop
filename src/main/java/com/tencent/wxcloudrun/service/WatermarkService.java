package com.tencent.wxcloudrun.service;

import com.tencent.wxcloudrun.config.AppConfig;
import com.tencent.wxcloudrun.storage.CosStorage;
import com.tencent.wxcloudrun.util.Ids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;

/**
 * 中文水印合成（对齐云函数 utils/watermark.js 的固定模板）：
 * - 底图必须是高清原图（调用方传 originUrl Key），严禁缩略图；
 * - 固定模板：字号/颜色/透明度/间距/角度/行数来自配置，用户不可改；
 * - 等比例叠加，不拉伸、不修改原图；平铺汉字署名 + QQ 快照，旋转 -22°；
 * - 输出未压缩 PNG 成品，上传 COS 私有目录，返回对象 Key。
 * 中文渲染使用随包 fonts/watermark.ttf（含中文字形）。
 */
@Service
public class WatermarkService {
    private static final Logger log = LoggerFactory.getLogger(WatermarkService.class);

    private final AppConfig cfg;
    private final CosStorage storage;
    private final ResourceLoader resourceLoader;
    private Font cjkFont;

    public WatermarkService(AppConfig cfg, CosStorage storage, ResourceLoader resourceLoader) {
        this.cfg = cfg;
        this.storage = storage;
        this.resourceLoader = resourceLoader;
    }

    private synchronized Font font(int size) {
        if (cjkFont == null) {
            try {
                String loc = cfg.getWatermarkFontFile();
                InputStream in;
                if (loc != null && loc.startsWith("classpath:")) {
                    Resource res = resourceLoader.getResource(loc);
                    in = res.getInputStream();
                } else if (loc != null && new File(loc).exists()) {
                    in = new java.io.FileInputStream(loc);
                } else {
                    Resource res = resourceLoader.getResource("classpath:fonts/watermark.ttf");
                    in = res.getInputStream();
                }
                Font base = Font.createFont(Font.TRUETYPE_FONT, in);
                cjkFont = base.deriveFont(Font.PLAIN, size);
                in.close();
            } catch (Exception e) {
                log.warn("中文字体加载失败，回退系统字体: {}", e.getMessage());
                cjkFont = new Font(Font.SANS_SERIF, Font.PLAIN, size);
            }
        }
        return cjkFont.deriveFont((float) size);
    }

    /**
     * 合成水印并返回成品 COS Key。
     * @param originKey 高清原图 COS Key（私有，仅后端读取）
     * @param signature 署名（已校验汉字）
     * @param qqSnapshot 初始绑定 QQ 快照
     * @param ownerMask 打码后的 openid，用于成品目录隔离
     */
    public String composite(String originKey, String signature, String qqSnapshot, String ownerMask) {
        cfg.requireCos();
        byte[] src = storage.downloadBytes(originKey);

        BufferedImage origin;
        try {
            origin = ImageIO.read(new ByteArrayInputStream(src));
        } catch (Exception e) {
            throw new RuntimeException("高清原图解析失败: " + originKey, e);
        }
        if (origin == null) {
            throw new RuntimeException("高清原图格式不支持: " + originKey);
        }
        int width = origin.getWidth();
        int height = origin.getHeight();

        int fontSize = cfg.getWatermarkFontSize();
        int gapX = Math.max(140, cfg.getWatermarkGapX());
        int gapY = Math.max(100, cfg.getWatermarkGapY());
        float opacity = (float) Math.min(1.0, Math.max(0.0, cfg.getWatermarkOpacity()));
        Color color = parseColor(cfg.getWatermarkColor());
        double angleRad = Math.toRadians(cfg.getWatermarkAngle());

        String[] linesCfg = cfg.getWatermarkLines().split("\\|");
        StringBuilder textB = new StringBuilder();
        for (String k : linesCfg) {
            String part;
            if ("signature".equals(k)) part = signature;
            else if ("qq".equals(k)) part = qqSnapshot;
            else part = k;
            if (part != null && !part.isEmpty()) {
                if (textB.length() > 0) textB.append("  ");
                textB.append(part);
            }
        }
        String text = textB.toString();

        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            // 1) 先画高清原图（等比例，不变形、不修改）
            g.drawImage(origin, 0, 0, width, height, null);
            // 2) 叠加平铺半透明水印层
            Font f = font(fontSize);
            g.setFont(f);
            g.setColor(color);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, opacity));
            FontRenderContext frc = g.getFontRenderContext();
            double textW = Math.max(20, f.getStringBounds(text, frc).getWidth());
            int diag = (int) Math.ceil(Math.sqrt((double) width * width + (double) height * height));

            AffineTransform old = g.getTransform();
            g.rotate(angleRad, width / 2.0, height / 2.0);
            int row = 0;
            for (double y = -diag / 2.0; y < diag / 2.0 + height; y += gapY) {
                double offset = (row % 2) * ((gapX + textW) / 2.0);
                for (double x = -diag / 2.0; x < diag / 2.0 + width; x += gapX + textW) {
                    g.drawString(text, (float) (x + offset), (float) y);
                }
                row++;
            }
            g.setTransform(old);
        } finally {
            g.dispose();
        }

        byte[] png;
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            ImageIO.write(out, "png", bos); // PNG 无损未压缩
            png = bos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("水印成品编码失败", e);
        }

        String dir = sanitizeDir(ownerMask);
        String key = cfg.getCosOutPrefix() + dir + "/" + System.currentTimeMillis() + "-" + Ids.docId() + ".png";
        storage.uploadBytes(key, png, "image/png");
        log.info("水印合成完成 origin={} -> out={} bytes={}", originKey, key, png.length);
        return key;
    }

    private static Color parseColor(String hex) {
        try {
            String h = hex.startsWith("#") ? hex.substring(1) : hex;
            if (h.length() == 6) {
                return new Color(Integer.parseInt(h, 16));
            }
        } catch (Exception ignore) {}
        return Color.WHITE;
    }

    private static String sanitizeDir(String s) {
        if (s == null || s.isEmpty()) return "common";
        return s.replaceAll("[^A-Za-z0-9_\\-]", "_");
    }
}
