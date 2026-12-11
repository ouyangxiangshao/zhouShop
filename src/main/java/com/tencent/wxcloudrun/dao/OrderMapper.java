package com.tencent.wxcloudrun.dao;

import com.tencent.wxcloudrun.domain.Order;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface OrderMapper {

    @Select("SELECT * FROM `order` WHERE orderId=#{orderId} LIMIT 1")
    Order getByOrderId(@Param("orderId") String orderId);

    @Select("SELECT * FROM `order` WHERE id=#{id}")
    Order getById(@Param("id") String id);

    @Insert("INSERT INTO `order`(id,orderId,openid,qqSnapshot,seriesId,picIds,unlockPicIds,grantedPicIds," +
            "amount,buyType,payStatus,expireTime,createTime,payTime,closeTime,closeReason,transactionId) " +
            "VALUES(#{id},#{orderId},#{openid},#{qqSnapshot},#{seriesId},#{picIds},#{unlockPicIds},#{grantedPicIds}," +
            "#{amount},#{buyType},#{payStatus},#{expireTime},#{createTime},#{payTime},#{closeTime},#{closeReason},#{transactionId})")
    int create(Order o);

    /** 幂等抢占：仅当 payStatus 处于 from 时更新为 to，返回命中行数 */
    @Update("UPDATE `order` SET payStatus=#{to}, payTime=#{payTime}, transactionId=#{transactionId}, " +
            "closeTime=#{closeTime}, closeReason=#{closeReason} " +
            "WHERE id=#{id} AND payStatus=#{from}")
    int compareAndSetPayStatus(@Param("id") String id, @Param("from") int from, @Param("to") int to,
                               @Param("payTime") Long payTime, @Param("transactionId") String transactionId,
                               @Param("closeTime") Long closeTime, @Param("closeReason") String closeReason);

    @Update("UPDATE `order` SET grantedPicIds=#{grantedPicIds} WHERE id=#{id}")
    int updateGranted(@Param("id") String id, @Param("grantedPicIds") String grantedPicIds);

    /** 超时未支付单：payStatus=0 且 expireTime < now */
    @Select("SELECT * FROM `order` WHERE payStatus=0 AND expireTime < #{now} LIMIT 1000")
    List<Order> listExpired(@Param("now") long now);

    @Select("SELECT * FROM `order` WHERE openid=#{openid} ORDER BY createTime DESC LIMIT #{limit}")
    List<Order> listByOpenid(@Param("openid") String openid, @Param("limit") int limit);

    @Select("SELECT * FROM `order` ORDER BY createTime DESC LIMIT #{limit}")
    List<Order> listAll(@Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM `order` WHERE payStatus=#{status}")
    int countByStatus(@Param("status") int status);

    @Select("SELECT COUNT(*) AS paidOrders, COALESCE(SUM(amount),0) AS totalAmount FROM `order` WHERE payStatus=1")
    SalesAgg aggregateSales();

    /** 销售额聚合结果 */
    class SalesAgg {
        private Integer paidOrders;
        private Long totalAmount;
        public Integer getPaidOrders() { return paidOrders; }
        public void setPaidOrders(Integer v) { this.paidOrders = v; }
        public Long getTotalAmount() { return totalAmount; }
        public void setTotalAmount(Long v) { this.totalAmount = v; }
    }
}
