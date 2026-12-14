package com.fenglin.springboottest.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.springboottest.entity.ShopRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ShopRecordMapper extends BaseMapper<ShopRecord> {

    /** 原子消耗一条未使用兑换记录，避免主页与副本并发使用同一物品 */
    @Update("UPDATE star_shop_record SET used = 2 "
            + "WHERE id = #{recordId} AND user_id = #{userId} AND used = 1")
    int consumeOnce(@Param("userId") Long userId, @Param("recordId") Long recordId);
}
