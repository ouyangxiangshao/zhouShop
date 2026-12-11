package com.tencent.wxcloudrun.dao;

import com.tencent.wxcloudrun.domain.UserBind;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface UserBindMapper {

    @Select("SELECT * FROM user_bind WHERE openid=#{openid} AND status='bound' ORDER BY bindTime DESC LIMIT 1")
    UserBind getActiveByOpenid(@Param("openid") String openid);

    @Select("SELECT COUNT(*) FROM user_bind WHERE qq=#{qq} AND status='bound'")
    int countActiveByQQ(@Param("qq") String qq);

    @Insert("INSERT INTO user_bind(id,openid,qq,bindTime,source,status,lastSignature) " +
            "VALUES(#{id},#{openid},#{qq},#{bindTime},#{source},#{status},#{lastSignature})")
    int create(UserBind b);

    @Update("UPDATE user_bind SET lastSignature=#{lastSignature} WHERE id=#{id}")
    int updateSignature(@Param("id") String id, @Param("lastSignature") String signature);

    @Select("SELECT * FROM user_bind ORDER BY bindTime DESC LIMIT #{limit}")
    List<UserBind> listAll(@Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM user_bind WHERE status='bound'")
    int countBound();

    @Select("SELECT * FROM user_bind WHERE id=#{id}")
    UserBind getById(@Param("id") String id);

    /** 解绑：改状态 + 释放 QQ 唯一键（追加后缀） */
    @Update("UPDATE user_bind SET status='unbound', unbindTime=#{unbindTime}, unbindBy='admin', " +
            "qq=#{newQq} WHERE id=#{id}")
    int unbind(@Param("id") String id, @Param("newQq") String newQq, @Param("unbindTime") long unbindTime);
}
