package com.tencent.wxcloudrun.domain;

import lombok.Data;

/** 插画 */
@Data
public class Picture {
    private String id;
    private String seriesId;
    private String name;
    private String previewUrl;
    private String originUrl;
    private Integer price;
    private Integer sort;
    private Long createTime;
    private Long updateTime;
}
