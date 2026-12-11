package com.tencent.wxcloudrun.dao;

import com.tencent.wxcloudrun.domain.Series;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface SeriesMapper {

    @Select("SELECT * FROM series WHERE status='online' ORDER BY sort ASC LIMIT 200")
    List<Series> listOnline();

    @Select("SELECT * FROM series ORDER BY sort ASC LIMIT 200")
    List<Series> listAll();

    @Select("SELECT * FROM series WHERE id=#{id}")
    Series get(@Param("id") String id);

    @Insert("INSERT INTO series(id,title,coverUrl,bundlePrice,picCount,sort,status,createTime,updateTime) " +
            "VALUES(#{id},#{title},#{coverUrl},#{bundlePrice},#{picCount},#{sort},#{status},#{createTime},#{updateTime})")
    int create(Series s);

    @Update("<script>UPDATE series SET " +
            "<if test='title!=null'>title=#{title},</if>" +
            "<if test='coverUrl!=null'>coverUrl=#{coverUrl},</if>" +
            "<if test='bundlePrice!=null'>bundlePrice=#{bundlePrice},</if>" +
            "<if test='picCount!=null'>picCount=#{picCount},</if>" +
            "<if test='sort!=null'>sort=#{sort},</if>" +
            "<if test='status!=null'>status=#{status},</if>" +
            "updateTime=#{updateTime} WHERE id=#{id}</script>")
    int update(Series s);

    @Delete("DELETE FROM series WHERE id=#{id}")
    int remove(@Param("id") String id);
}
