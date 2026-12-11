package com.tencent.wxcloudrun.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;

/**
 * 集中配置：全部来自环境变量（经 application.yml 映射），启动时校验、快速失败。
 * 密钥只出现在环境变量，绝不硬编码。
 */
@Component
public class AppConfig {

    @Value("${app.admin-secret:}")
    private String adminSecret;
    @Value("${app.http-admin-token:}")
    private String httpAdminToken;
    @Value("${app.pay-mode:mock}")
    private String payMode;

    @Value("${app.order-expire-minutes:30}")
    private long orderExpireMinutes;
    @Value("${app.qq-min-len:5}")
    private int qqMinLen;
    @Value("${app.qq-max-len:12}")
    private int qqMaxLen;
    @Value("${app.limit-per-qq-series:1}")
    private int limitPerQqSeries;

    @Value("${app.watermark.font-file:classpath:fonts/watermark.ttf}")
    private String watermarkFontFile;
    @Value("${app.watermark.font-size:48}")
    private int watermarkFontSize;
    @Value("${app.watermark.color:#ffffff}")
    private String watermarkColor;
    @Value("${app.watermark.opacity:0.22}")
    private double watermarkOpacity;
    @Value("${app.watermark.gap-x:220}")
    private int watermarkGapX;
    @Value("${app.watermark.gap-y:160}")
    private int watermarkGapY;
    @Value("${app.watermark.angle:-22}")
    private double watermarkAngle;
    @Value("${app.watermark.lines:signature|qq}")
    private String watermarkLines;

    @Value("${app.cos.secret-id:}")
    private String cosSecretId;
    @Value("${app.cos.secret-key:}")
    private String cosSecretKey;
    @Value("${app.cos.bucket:}")
    private String cosBucket;
    @Value("${app.cos.region:ap-shanghai}")
    private String cosRegion;
    @Value("${app.cos.origin-prefix:origin/}")
    private String cosOriginPrefix;
    @Value("${app.cos.out-prefix:out/}")
    private String cosOutPrefix;

    /** 缺失的必填配置（仅记录，不在构造期抛错，避免本地无意调用时整体启动失败；真正使用时再校验） */
    private final List<String> missing = new ArrayList<>();

    @PostConstruct
    public void validate() {
        if (adminSecret == null || adminSecret.isEmpty()) missing.add("ADMIN_SECRET");
        if (cosSecretId == null || cosSecretId.isEmpty()) missing.add("COS_SECRET_ID");
        if (cosSecretKey == null || cosSecretKey.isEmpty()) missing.add("COS_SECRET_KEY");
        if (cosBucket == null || cosBucket.isEmpty()) missing.add("COS_BUCKET");
        if (!missing.isEmpty()) {
            System.out.println("[WARN] 以下环境变量未配置，相关功能将不可用: " + String.join(", ", missing));
        }
    }

    public void requireCos() {
        List<String> lack = new ArrayList<>();
        if (isBlank(cosSecretId)) lack.add("COS_SECRET_ID");
        if (isBlank(cosSecretKey)) lack.add("COS_SECRET_KEY");
        if (isBlank(cosBucket)) lack.add("COS_BUCKET");
        if (!lack.isEmpty()) {
            throw new IllegalStateException("图片存储未配置，缺少环境变量: " + String.join(", ", lack));
        }
    }

    public void requireAdminSecret() {
        if (isBlank(adminSecret)) {
            throw new IllegalStateException("环境变量 ADMIN_SECRET 未配置，管理端功能不可用");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    // ---- getters ----
    public String getAdminSecret() { return adminSecret; }
    public String getHttpAdminToken() { return httpAdminToken; }
    public String getPayMode() { return payMode; }
    public long getOrderExpireMinutes() { return orderExpireMinutes; }
    public int getQqMinLen() { return qqMinLen; }
    public int getQqMaxLen() { return qqMaxLen; }
    public int getLimitPerQqSeries() { return limitPerQqSeries; }
    public String getWatermarkFontFile() { return watermarkFontFile; }
    public int getWatermarkFontSize() { return watermarkFontSize; }
    public String getWatermarkColor() { return watermarkColor; }
    public double getWatermarkOpacity() { return watermarkOpacity; }
    public int getWatermarkGapX() { return watermarkGapX; }
    public int getWatermarkGapY() { return watermarkGapY; }
    public double getWatermarkAngle() { return watermarkAngle; }
    public String getWatermarkLines() { return watermarkLines; }
    public String getCosSecretId() { return cosSecretId; }
    public String getCosSecretKey() { return cosSecretKey; }
    public String getCosBucket() { return cosBucket; }
    public String getCosRegion() { return cosRegion; }
    public String getCosOriginPrefix() { return cosOriginPrefix; }
    public String getCosOutPrefix() { return cosOutPrefix; }
    public List<String> getMissing() { return missing; }
}
