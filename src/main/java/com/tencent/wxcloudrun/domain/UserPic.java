package com.tencent.wxcloudrun.domain;

import lombok.Data;

/** 用户藏品 */
@Data
public class UserPic {
    private String id;
    private String openid;
    private String picId;
    private String seriesId;
    private String buyType;
    private String watermarkStatus;
    private String orderId;
    private String picName;
    private String outFileUrl;
    private Long createTime;
    private Long doneTime;
}
