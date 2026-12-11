package com.fenglin.springboottest.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 涂山秘境副本模板（2026-12-11）。
 * 一行 = 一个副本：首领属性 + 境界门槛 + 每日次数 + 通关奖励。
 */
@Data
@TableName("star_dungeon")
public class Dungeon {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 副本编码（唯一） */
    private String code;

    private String name;

    private String subtitle;

    private String description;

    /** 首领名称 */
    private String bossName;

    /** 首领图标（emoji），bossIcon 为空时回退 */
    private String bossGlyph;

    /** 首领立绘（/avatars/xxx.jpg） */
    private String bossIcon;

    /** 副本主色（驱动卡片与血条光效） */
    private String bossColor;

    private Integer bossHp;

    /** 首领基础攻击（每回合 +8% 狂怒，最高 2.5 倍） */
    private Integer bossAtk;

    /** 进入门槛（累计修为） */
    private Integer minCultivation;

    private Integer rewardEmotion;

    private Integer rewardCultivation;

    /** 每日挑战次数 */
    private Integer dailyLimit;

    private Integer sortNo;

    /** 1 开放 / 0 关闭 */
    private Integer status;

    private LocalDateTime createdAt;
}
