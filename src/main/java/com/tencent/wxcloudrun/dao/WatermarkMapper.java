package com.tencent.wxcloudrun.dao;

import com.tencent.wxcloudrun.domain.WatermarkRecord;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface WatermarkMapper {

    @Select("SELECT * FROM watermark_record WHERE openid=#{openid} AND picId=#{picId} LIMIT 1")
    WatermarkRecord getByOpenidAndPic(@Param("openid") String openid, @Param("picId") String picId);

    @Select("SELECT * FROM watermark_record WHERE batchId=#{batchId} LIMIT 500")
    List<WatermarkRecord> listByBatch(@Param("batchId") String batchId);

    @Select("SELECT * FROM watermark_record ORDER BY createTime DESC LIMIT #{limit}")
    List<WatermarkRecord> listAll(@Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM watermark_record WHERE status=#{status}")
    int countByStatus(@Param("status") String status);

    @Select("SELECT COUNT(*) FROM watermark_record")
    int countAll();

    @Insert("INSERT INTO watermark_record(id,openid,picId,batchId,signature,qqSnapshot,outFileUrl,status,createTime) " +
            "VALUES(#{id},#{openid},#{picId},#{batchId},#{signature},#{qqSnapshot},#{outFileUrl},#{status},#{createTime})")
    int create(WatermarkRecord w);

    @Update("<script>UPDATE watermark_record SET " +
            "<if test='batchId!=null'>batchId=#{batchId},</if>" +
            "<if test='signature!=null'>signature=#{signature},</if>" +
            "<if test='qqSnapshot!=null'>qqSnapshot=#{qqSnapshot},</if>" +
            "<if test='outFileUrl!=null'>outFileUrl=#{outFileUrl},</if>" +
            "<if test='status!=null'>status=#{status},</if>" +
            "<if test='errorMsg!=null'>errorMsg=#{errorMsg},</if>" +
            "<if test='doneTime!=null'>doneTime=#{doneTime},</if>" +
            "<if test='createTime!=null'>createTime=#{createTime},</if>" +
            "id=id WHERE id=#{id}</script>")
    int update(WatermarkRecord w);
}
