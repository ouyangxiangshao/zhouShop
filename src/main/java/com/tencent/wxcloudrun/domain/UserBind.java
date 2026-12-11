package com.tencent.wxcloudrun.domain;

import lombok.Data;

/** 微信-QQ 绑定 */
@Data
public class UserBind {
    private String id;
    private String openid;
    private String qq;
    private Long bindTime;
    private String source;
    private String status;
    private String lastSignature;
    private Long unbindTime;
    private String unbindBy;
}
