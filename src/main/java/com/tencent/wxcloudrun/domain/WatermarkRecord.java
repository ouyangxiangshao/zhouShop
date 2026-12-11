package com.tencent.wxcloudrun.domain;

import lombok.Data;

/** 水印合成记录 */
@Data
public class WatermarkRecord {
    private String id;
    private String openid;
    private String picId;
    private String batchId;
    private String signature;
    private String qqSnapshot;
    private String outFileUrl;
    private String status;
    private String errorMsg;
    private Long createTime;
    private Long doneTime;
}
