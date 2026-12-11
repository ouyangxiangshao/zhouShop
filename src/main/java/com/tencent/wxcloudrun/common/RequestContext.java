package com.tencent.wxcloudrun.common;

/** 请求上下文：承载 openid（云托管网关注入）、管理员标记、绑定快照。服务层只认此对象，不碰 HTTP。 */
public class RequestContext {
    private String openid = "";
    private boolean adminCall = false;
    private UserBindSnap bind;

    public RequestContext() {}

    public RequestContext(String openid) {
        this.openid = openid == null ? "" : openid;
    }

    public String getOpenid() {
        return openid;
    }

    public void setOpenid(String openid) {
        this.openid = openid == null ? "" : openid;
    }

    public boolean isAdminCall() {
        return adminCall;
    }

    public void setAdminCall(boolean adminCall) {
        this.adminCall = adminCall;
    }

    public UserBindSnap getBind() {
        return bind;
    }

    public void setBind(UserBindSnap bind) {
        this.bind = bind;
    }

    /** 绑定快照：QQ + 上次署名，供 needBind 鉴权与水印快照使用 */
    public static class UserBindSnap {
        private String qq;
        private String lastSignature;

        public UserBindSnap() {}

        public UserBindSnap(String qq, String lastSignature) {
            this.qq = qq;
            this.lastSignature = lastSignature == null ? "" : lastSignature;
        }

        public String getQq() {
            return qq;
        }

        public void setQq(String qq) {
            this.qq = qq;
        }

        public String getLastSignature() {
            return lastSignature == null ? "" : lastSignature;
        }

        public void setLastSignature(String lastSignature) {
            this.lastSignature = lastSignature == null ? "" : lastSignature;
        }
    }
}
