package com.fenglin.springboottest.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.springboottest.entity.DungeonRun;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DungeonRunMapper extends BaseMapper<DungeonRun> {

    /** 在同一事务内锁定玩家行，串行化该玩家的开战、出招、物品与撤退操作。 */
    @Select("SELECT id FROM star_user WHERE id = #{userId} FOR UPDATE")
    int lockPlayer(@Param("userId") Long userId);
}
