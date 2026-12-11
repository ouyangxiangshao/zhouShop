package com.tencent.wxcloudrun.dao;

import com.tencent.wxcloudrun.domain.Picture;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface PictureMapper {

    @Select("SELECT * FROM picture WHERE seriesId=#{seriesId} ORDER BY sort ASC LIMIT 500")
    List<Picture> listBySeries(@Param("seriesId") String seriesId);

    @Select("SELECT * FROM picture ORDER BY sort ASC LIMIT 1000")
    List<Picture> listAll();

    @Select("SELECT * FROM picture WHERE id=#{id}")
    Picture get(@Param("id") String id);

    @Select("<script>SELECT * FROM picture WHERE id IN " +
            "<foreach collection='ids' item='i' open='(' separator=',' close=')'>#{i}</foreach>" +
            "</script>")
    List<Picture> getMany(@Param("ids") List<String> ids);

    @Insert("INSERT INTO picture(id,seriesId,name,previewUrl,originUrl,price,sort,createTime,updateTime) " +
            "VALUES(#{id},#{seriesId},#{name},#{previewUrl},#{originUrl},#{price},#{sort},#{createTime},#{updateTime})")
    int create(Picture p);

    @Update("<script>UPDATE picture SET " +
            "<if test='seriesId!=null'>seriesId=#{seriesId},</if>" +
            "<if test='name!=null'>name=#{name},</if>" +
            "<if test='previewUrl!=null'>previewUrl=#{previewUrl},</if>" +
            "<if test='originUrl!=null'>originUrl=#{originUrl},</if>" +
            "<if test='price!=null'>price=#{price},</if>" +
            "<if test='sort!=null'>sort=#{sort},</if>" +
            "updateTime=#{updateTime} WHERE id=#{id}</script>")
    int update(Picture p);

    @Delete("DELETE FROM picture WHERE id=#{id}")
    int remove(@Param("id") String id);
}
