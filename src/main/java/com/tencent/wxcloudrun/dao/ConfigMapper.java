package com.tencent.wxcloudrun.dao;

import org.apache.ibatis.annotations.*;

/** 系统配置 DAO（价格/超时/限购/水印模板，后台可配） */
@Mapper
public interface ConfigMapper {

    @Select("SELECT valuesJson FROM sys_config WHERE id='global'")
    String getValues();

    @Update("UPDATE sys_config SET valuesJson=#{values}, updateTime=#{updateTime} WHERE id='global'")
    int updateValues(@Param("values") String values, @Param("updateTime") long updateTime);

    @Insert("INSERT INTO sys_config(id,valuesJson,createTime,updateTime) VALUES('global',#{values},#{now},#{now}) " +
            "ON DUPLICATE KEY UPDATE valuesJson=VALUES(valuesJson), updateTime=VALUES(updateTime)")
    int upsertValues(@Param("values") String values, @Param("now") long now);
}
