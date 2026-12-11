package com.tencent.wxcloudrun.service;

import com.tencent.wxcloudrun.common.BizError;
import com.tencent.wxcloudrun.common.ErrorCode;
import com.tencent.wxcloudrun.common.RequestContext;
import com.tencent.wxcloudrun.config.AppConfig;
import com.tencent.wxcloudrun.dao.UserBindMapper;
import com.tencent.wxcloudrun.domain.UserBind;
import com.tencent.wxcloudrun.util.Ids;
import com.tencent.wxcloudrun.util.Jsons;
import com.tencent.wxcloudrun.util.Masks;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/** 登录与 QQ 绑定：双向唯一、绑定后不可更改（全部逻辑在后端） */
@Service
public class AuthService {

    private final UserBindMapper bindMapper;
    private final AppConfig cfg;

    public AuthService(UserBindMapper bindMapper, AppConfig cfg) {
        this.bindMapper = bindMapper;
        this.cfg = cfg;
    }

    /** 登录：返回身份与绑定状态 */
    public Map<String, Object> login(RequestContext ctx) {
        UserBind bind = bindMapper.getActiveByOpenid(ctx.getOpenid());
        Map<String, Object> out = new HashMap<>();
        out.put("openidMasked", Masks.mask(ctx.getOpenid()));
        out.put("needBind", bind == null);
        if (bind == null) {
            out.put("bind", null);
        } else {
            Map<String, Object> b = new HashMap<>();
            b.put("qq", bind.getQq());
            b.put("bindTime", bind.getBindTime());
            b.put("lastSignature", bind.getLastSignature() == null ? "" : bind.getLastSignature());
            out.put("bind", b);
        }
        return out;
    }

    /** 绑定 QQ：纯数字、长度校验、双向唯一、绑定后不可更改 */
    public Map<String, Object> setQQ(RequestContext ctx, String qqInput) {
        String qq = validateQQ(qqInput);

        if (bindMapper.getActiveByOpenid(ctx.getOpenid()) != null) {
            throw new BizError(ErrorCode.QQ_ALREADY_BOUND, "您已绑定，不可更改");
        }
        if (bindMapper.countActiveByQQ(qq) > 0) {
            throw new BizError(ErrorCode.QQ_TAKEN, "该 QQ 号已被绑定");
        }

        UserBind b = new UserBind();
        b.setId(Ids.docId());
        b.setOpenid(ctx.getOpenid());
        b.setQq(qq);
        b.setBindTime(System.currentTimeMillis());
        b.setSource("mini");
        b.setStatus("bound");
        b.setLastSignature("");

        try {
            bindMapper.create(b);
        } catch (DuplicateKeyException e) {
            // 唯一索引并发兜底
            throw new BizError(ErrorCode.QQ_TAKEN, "该 QQ 号已被绑定", e);
        }

        Map<String, Object> out = new HashMap<>();
        out.put("qq", qq);
        out.put("bindTime", b.getBindTime());
        return out;
    }

    private String validateQQ(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new BizError(ErrorCode.QQ_FORMAT, "QQ 号格式不正确");
        }
        String v = String.valueOf(value).trim();
        if (!v.matches("\\d+") || v.length() < cfg.getQqMinLen() || v.length() > cfg.getQqMaxLen()) {
            throw new BizError(ErrorCode.QQ_FORMAT, "QQ 号格式不正确（" + cfg.getQqMinLen() + "-" + cfg.getQqMaxLen() + " 位数字）");
        }
        return v;
    }

    /** 获取当前有效绑定（水印快照使用） */
    public UserBind getActiveBind(String openid) {
        return bindMapper.getActiveByOpenid(openid);
    }

    /** 更新上次署名（水印生成成功后调用，供下次默认带入） */
    public void updateSignature(String openid, String signature) {
        UserBind bind = bindMapper.getActiveByOpenid(openid);
        if (bind != null) {
            bindMapper.updateSignature(bind.getId(), signature);
        }
    }
}
