package com.tencent.wxcloudrun.domain;

import lombok.Data;

/** 期/系列 */
@Data
public class Series {
    private String id;
    private String title;
    private String coverUrl;
    private Integer bundlePrice;
    private Integer picCount;
    private Integer sort;
    private String status;
    private Long createTime;
    private Long updateTime;
}
