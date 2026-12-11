package com.fenglin.springboottest.controller.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 涂山秘境面板（2026-12-11）：我的战力 + 副本列表 + 战绩。
 */
@Data
public class DungeonOverview {

    /** 当前情绪值 */
    private Integer emotion = 0;

    /** 累计修为（决定战力与境界门槛） */
    private Integer cultivation = 0;

    /** 当前境界名 */
    private String realmTitle;

    /** 我方血量上限 / 攻击（按修为换算，前端战力预览用） */
    private Integer playerMaxHp = 0;

    private Integer playerAtk = 0;

    /** 通关场次 / 挑战总场次 */
    private Integer winCount = 0;

    private Integer runCount = 0;

    /** 今日剩余挑战次数（所有副本合计） */
    private Integer todayRemain = 0;

    private List<DungeonCard> dungeons = new ArrayList<>();

    /** 最近战绩（倒序，最多 8 条） */
    private List<RecordRow> records = new ArrayList<>();

    private String serverTime;

    /** 单个副本卡片 */
    @Data
    public static class DungeonCard {

        private Long id;

        private String code;

        private String name;

        private String subtitle;

        private String description;

        private String bossName;

        private String bossGlyph;

        private String bossIcon;

        private String bossColor;

        private Integer bossHp;

        private Integer bossAtk;

        private Integer minCultivation;

        /** 门槛对应的境界名（如「筑基期」） */
        private String minRealmTitle;

        private Integer rewardEmotion;

        private Integer rewardCultivation;

        private Integer dailyLimit;

        /** 今日剩余次数 */
        private Integer remainAttempts = 0;

        /** 修为是否够门槛 */
        private Boolean unlocked = false;

        /** 未解锁提示，如「需累计修为 180（金丹期）」 */
        private String lockHint;

        /** 历史通关次数 */
        private Integer clearCount = 0;
    }

    /** 一条战绩 */
    @Data
    public static class RecordRow {

        private Long id;

        private String name;

        private String bossName;

        private String bossGlyph;

        private String bossIcon;

        private String bossColor;

        /** 2 通关 / 3 阵亡 / 4 撤退 */
        private Integer result;

        private String resultText;

        private Integer roundNo;

        private Integer damageDealt;

        private Integer rewardEmotion;

        private Integer rewardCultivation;

        private String finishedAt;
    }
}
