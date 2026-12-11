package com.tencent.wxcloudrun.dao;

import com.tencent.wxcloudrun.domain.UserPic;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface UserPicMapper {

    @Select("SELECT * FROM user_pic WHERE openid=#{openid} AND picId=#{picId} LIMIT 1")
    UserPic getByOpenidAndPic(@Param("openid") String openid, @Param("picId") String picId);

    /** 未打水印：none/processing/failed */
    @Select("SELECT * FROM user_pic WHERE openid=#{openid} AND watermarkStatus IN ('none','processing','failed') " +
            "ORDER BY createTime DESC LIMIT 1000")
    List<UserPic> listUnwatermarked(@Param("openid") String openid);

    /** 已打水印：done */
    @Select("SELECT * FROM user_pic WHERE openid=#{openid} AND watermarkStatus='done' " +
            "ORDER BY createTime DESC LIMIT 1000")
    List<UserPic> listWatermarked(@Param("openid") String openid);

    @Select("SELECT picId FROM user_pic WHERE openid=#{openid} AND seriesId=#{seriesId} LIMIT 1000")
    List<String> getPurchasedPicIds(@Param("openid") String openid, @Param("seriesId") String seriesId);

    @Insert("INSERT INTO user_pic(id,openid,picId,seriesId,buyType,watermarkStatus,orderId,picName,createTime) " +
            "VALUES(#{id},#{openid},#{picId},#{seriesId},#{buyType},#{watermarkStatus},#{orderId},#{picName},#{createTime})")
    int create(UserPic u);

    @Update("UPDATE user_pic SET watermarkStatus=#{status}, outFileUrl=#{outFileUrl}, doneTime=#{doneTime} WHERE id=#{id}")
    int markDone(@Param("id") String id, @Param("outFileUrl") String outFileUrl, @Param("doneTime") long doneTime);

    @Update("UPDATE user_pic SET watermarkStatus='processing' WHERE id=#{id}")
    int markProcessing(@Param("id") String id);

    @Update("UPDATE user_pic SET watermarkStatus='failed' WHERE id=#{id}")
    int markFailed(@Param("id") String id);
}
