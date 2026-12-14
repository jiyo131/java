package com.fenglin.springboottest.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 副本对战记录（2026-12-11）：一场一行，全部由服务端按回合推进。
 * 前端只发「这一回合用什么招式」，伤害与血量不接受前端上报。
 */
@Data
@TableName("star_dungeon_run")
public class DungeonRun {

    /** 战斗中 */
    public static final int STATUS_FIGHTING = 1;
    /** 通关 */
    public static final int STATUS_WIN = 2;
    /** 阵亡 */
    public static final int STATUS_LOSE = 3;
    /** 撤退 */
    public static final int STATUS_FLEE = 4;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long dungeonId;

    private Integer playerHp;

    private Integer playerMaxHp;

    private Integer bossHp;

    private Integer bossMaxHp;

    /** 已进行回合数 */
    private Integer roundNo;

    /** 本场功法提供的攻击加成 */
    private Integer attackBonus;

    /** 1 战斗中 / 2 通关 / 3 阵亡 / 4 撤退 */
    private Integer status;

    private Integer damageDealt;

    private Integer damageTaken;

    private LocalDateTime createdAt;

    private LocalDateTime finishedAt;
}
