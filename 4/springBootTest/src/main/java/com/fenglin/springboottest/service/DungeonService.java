package com.fenglin.springboottest.service;

import com.fenglin.springboottest.controller.dto.DungeonBattle;
import com.fenglin.springboottest.controller.dto.DungeonOverview;

/**
 * 涂山秘境 · 副本对战（2026-12-11，独立页面 /dungeon）。
 *
 * 服务端权威：血量、伤害、胜负全部由后端按回合结算，前端只发「这一回合用什么招式」，
 * 因此不存在前端改伤害刷奖励的口子（与打地鼠「只信命中次数」同一思路）。
 */
public interface DungeonService {

    /** 秘境面板：我的战力 + 副本列表（含剩余次数 / 解锁状态）+ 最近战绩 */
    DungeonOverview overview(Long userId);

    /** 开一场副本：校验境界门槛与每日次数，创建对战记录 */
    DungeonBattle start(Long userId, Long dungeonId);

    /** 查询最近一场进行中的对战，用于刷新页面后恢复；没有则返回 null */
    DungeonBattle activeBattle(Long userId);

    /** 出一招：action = attack 攻击 / guard 御守 / power 全力一击 */
    DungeonBattle act(Long userId, Long runId, String action);

    /** 在战斗中使用一件商店物品，消耗兑换记录并占用一个回合 */
    DungeonBattle useItem(Long userId, Long runId, Long recordId);

    /** 中途撤退（不消耗额外次数，本场记为撤退） */
    DungeonBattle flee(Long userId, Long runId);
}
