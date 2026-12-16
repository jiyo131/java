package com.fenglin.springboottest.controller.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 副本对战状态（2026-12-11）：开局与每次出招都返回完整战况。
 * 血量 / 伤害全部由服务端计算，前端只做展示与动画。
 */
@Data
public class DungeonBattle {

    private Long runId;

    private Long dungeonId;

    private String name;

    private String subtitle;

    private String bossName;

    private String bossGlyph;

    private String bossIcon;

    private String bossColor;

    private Integer playerHp = 0;

    private Integer playerMaxHp = 0;

    private Integer playerAtk = 0;

    private Integer bossHp = 0;

    private Integer bossMaxHp = 0;

    private Integer bossAtk = 0;

    /** 当前首领狂怒倍率（每回合 +8%，最高 2.5 倍），前端提示用 */
    private Double bossRage = 1.0;

    /** 1 常势 / 2 半血狂怒；狂怒后攻击额外提高 20% */
    private Integer bossPhase = 1;

    private String bossPhaseText = "常势";

    private Integer roundNo = 0;

    /** 1 战斗中 / 2 通关 / 3 阵亡 / 4 撤退 */
    private Integer status = 1;

    private String statusText;

    /** 本回合战斗日志（逐行展示） */
    private List<String> logs = new ArrayList<>();

    /** 本回合我方造成的伤害 / 受到伤害（做飘字动画用） */
    private Integer dealtDamage = 0;

    private Integer takenDamage = 0;

    private Boolean crit = false;

    /** 通关奖励 */
    private Integer rewardEmotion = 0;

    private Integer rewardCultivation = 0;

    /** 结算后的最新余额 */
    private Integer totalEmotion = 0;

    private Integer totalCultivation = 0;

    private String message;

    /** 当前战斗中可使用的商店物品（一条未使用兑换记录 = 一个可用物品） */
    private List<UsableItem> usableItems = new ArrayList<>();

    /** 副本内可使用的商店物品 */
    @Data
    public static class UsableItem {

        private Long recordId;

        private Long itemId;

        private String name;

        private String glyph;

        private String icon;

        private String color;

        private String category;

        private String categoryText;

        /** 当前战斗中的效果说明 */
        private String effectText;
    }
}
