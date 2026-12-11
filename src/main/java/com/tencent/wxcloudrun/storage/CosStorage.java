package com.tencent.wxcloudrun.storage;

import com.qcloud.cos.COSClient;
import com.qcloud.cos.ClientConfig;
import com.qcloud.cos.auth.BasicCOSCredentials;
import com.qcloud.cos.auth.COSCredentials;
import com.qcloud.cos.http.HttpProtocol;
import com.qcloud.cos.model.*;
import com.qcloud.cos.region.Region;
import com.tencent.wxcloudrun.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.util.Date;

/**
 * 腾讯云 COS 存储适配层：替代云函数的 cloud.uploadFile / downloadFile。
 * - 高清原图 originUrl、水印成品 outFileUrl 存私有对象，返回带签名的临时访问 URL（后端内部读取）。
 * - 预览缩略图 previewUrl、封面 coverUrl 存对象 Key，返回可访问 URL（私有桶统一走签名，公网读桶可直接拼 URL）。
 * - 对外接口只暴露签名 URL / 公网 URL，绝不暴露原图的可下载永久直链。
 */
@Service
public class CosStorage {
    private static final Logger log = LoggerFactory.getLogger(CosStorage.class);
    /** 签名 URL 有效期：1 小时，足够前端下载成品 */
    private static final long SIGN_EXPIRE_SECONDS = 3600L;

    private final AppConfig cfg;
    private COSClient client;
    private volatile boolean ready = false;

    public CosStorage(AppConfig cfg) {
        this.cfg = cfg;
    }

    @PostConstruct
    public void init() {
        try {
            cfg.requireCos();
            COSCredentials cred = new BasicCOSCredentials(cfg.getCosSecretId(), cfg.getCosSecretKey());
            ClientConfig clientConfig = new ClientConfig(new Region(cfg.getCosRegion()));
            clientConfig.setHttpProtocol(HttpProtocol.https);
            this.client = new COSClient(cred, clientConfig);
            this.ready = true;
            log.info("COS 客户端初始化成功 bucket={} region={}", cfg.getCosBucket(), cfg.getCosRegion());
        } catch (Exception e) {
            // 不在启动期抛错：允许本地无 COS 环境下启动并跑通非图片流程；调用图片能力时再明确报错
            this.ready = false;
            log.warn("COS 客户端未初始化（图片能力不可用）: {}", e.getMessage());
        }
    }

    @PreDestroy
    public void destroy() {
        if (client != null) {
            try { client.shutdown(); } catch (Exception ignore) {}
        }
    }

    private void ensureReady() {
        if (!ready || client == null) {
            cfg.requireCos();
            throw new IllegalStateException("COS 存储不可用，请检查 COS_SECRET_ID/COS_SECRET_KEY/COS_BUCKET 配置");
        }
    }

    /** 上传字节数组，返回对象 Key */
    public String uploadBytes(String key, byte[] bytes, String contentType) {
        ensureReady();
        ObjectMetadata meta = new ObjectMetadata();
        meta.setContentLength(bytes.length);
        if (contentType != null && !contentType.isEmpty()) meta.setContentType(contentType);
        PutObjectRequest req = new PutObjectRequest(cfg.getCosBucket(), key, new ByteArrayInputStream(bytes), meta);
        client.putObject(req);
        return key;
    }

    /** 下载对象字节（私有原图仅后端内部读取） */
    public byte[] downloadBytes(String key) {
        ensureReady();
        GetObjectRequest req = new GetObjectRequest(cfg.getCosBucket(), key);
        COSObject obj = client.getObject(req);
        try (InputStream in = obj.getObjectContent(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("下载 COS 对象失败: " + key, e);
        }
    }

    /** 生成带签名的临时访问 URL（用于私有图展示 / 成品下载） */
    public String signedUrl(String key) {
        ensureReady();
        if (key == null || key.isEmpty()) return "";
        // 兼容历史数据：若存的是完整 http(s) URL，直接返回
        if (key.startsWith("http://") || key.startsWith("https://")) return key;
        Date expiration = new Date(System.currentTimeMillis() + SIGN_EXPIRE_SECONDS * 1000);
        // 默认 GET 方法生成下载签名
        URL url = client.generatePresignedUrl(cfg.getCosBucket(), key, expiration);
        return url == null ? "" : url.toString();
    }

    /** 对象是否存在 */
    public boolean exists(String key) {
        ensureReady();
        try {
            return client.doesObjectExist(cfg.getCosBucket(), key);
        } catch (Exception e) {
            return false;
        }
    }
}
