package com.tencent.wxcloudrun.util;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

/** 订单号 / 批次号 / 记录 id 生成（时间 + 随机，可读且够用） */
public final class Ids {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private Ids() {}

    public static String orderId() {
        String ts = LocalDateTime.now().format(TS);
        int rand = ThreadLocalRandom.current().nextInt(0, 1_000_000);
        return "QH" + ts + String.format("%06d", rand);
    }

    public static String batchId() {
        int rand = ThreadLocalRandom.current().nextInt(0, 10_000);
        return "WM" + System.currentTimeMillis() + String.format("%04d", rand);
    }

    /** 数据库文档主键：时间戳(36进制) + 随机，短且基本唯一 */
    public static String docId() {
        return Long.toString(System.currentTimeMillis(), 36)
                + Long.toString(ThreadLocalRandom.current().nextLong(0, 0x1_0000_0000L), 36);
    }
}
