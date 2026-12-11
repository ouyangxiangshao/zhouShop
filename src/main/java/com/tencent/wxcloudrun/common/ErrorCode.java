package com.tencent.wxcloudrun.common;

/** 业务错误码（与 docs/ARCHITECTURE.md、前端 ERROR_TEXT 一致，不得随意变更） */
public final class ErrorCode {
    public static final int OK = 0;
    public static final int INVALID_PARAM = 1001;
    public static final int UNAUTHORIZED = 1002;
    public static final int QQ_NOT_BOUND = 1003;
    public static final int QQ_FORMAT = 2001;
    public static final int QQ_TAKEN = 2002;
    public static final int QQ_ALREADY_BOUND = 2003;
    public static final int SERIES_NOT_FOUND = 3001;
    public static final int PICTURE_NOT_FOUND = 3002;
    public static final int ORDER_NOT_FOUND = 4001;
    public static final int ORDER_STATE = 4002;
    public static final int AMOUNT_MISMATCH = 4003;
    public static final int PURCHASE_LIMIT = 4004;
    public static final int SIGNATURE_NOT_HANZI = 5001;
    public static final int SIGNATURE_TIER_MISMATCH = 5002;
    public static final int PICTURE_NOT_OWNED = 5003;
    public static final int ADMIN_UNAUTHORIZED = 6001;
    public static final int INTERNAL = 9001;

    private ErrorCode() {}
}
