package com.tencent.wxcloudrun.domain;

import lombok.Data;

/** 订单（后端留痕，前端不展示） */
@Data
public class Order {
    private String id;
    private String orderId;
    private String openid;
    private String qqSnapshot;
    private String seriesId;
    /** JSON 数组字符串 */
    private String picIds;
    /** JSON 数组字符串：实际解锁的图 */
    private String unlockPicIds;
    /** JSON 数组字符串：已发放的图 */
    private String grantedPicIds;
    private Integer amount;
    private String buyType;
    private Integer payStatus;
    private Long expireTime;
    private Long createTime;
    private Long payTime;
    private Long closeTime;
    private String closeReason;
    private String transactionId;
}
