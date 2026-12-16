package com.fenglin.springboottest.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fenglin.springboottest.common.Categories;
import com.fenglin.springboottest.common.RealmLadder;
import com.fenglin.springboottest.controller.dto.DungeonBattle;
import com.fenglin.springboottest.controller.dto.DungeonOverview;
import com.fenglin.springboottest.entity.Dungeon;
import com.fenglin.springboottest.entity.DungeonRun;
import com.fenglin.springboottest.entity.ShopItem;
import com.fenglin.springboottest.entity.ShopRecord;
import com.fenglin.springboottest.entity.UserCultivation;
import com.fenglin.springboottest.entity.UserEmotion;
import com.fenglin.springboottest.mapper.DungeonMapper;
import com.fenglin.springboottest.mapper.DungeonRunMapper;
import com.fenglin.springboottest.mapper.ShopItemMapper;
import com.fenglin.springboottest.mapper.ShopRecordMapper;
import com.fenglin.springboottest.mapper.UserCultivationMapper;
import com.fenglin.springboottest.mapper.UserEmotionMapper;
import com.fenglin.springboottest.service.DungeonService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 副本对战实现（2026-12-11）。
 *
 * 数据约定：
 *  - star_dungeon      副本模板（首领属性 / 门槛 / 每日次数 / 通关奖励）
 *  - star_dungeon_run  对战记录，一场一行（1 战斗中 / 2 通关 / 3 阵亡 / 4 撤退）
 *
 * 战斗规则（全部服务端计算）：
 *  - 我方血量 = 140 + 修为/3（上限 +260），攻击 = 26 + 修为/25（上限 +45）→ 修为既是门槛也是战力；
 *  - 首领每回合狂怒 +8%（最高 2.5 倍），避免「无限御守」把首领磨死；
 *  - 攻击：1.0 倍伤害，12% 会心 1.5 倍；首领反击 1.0 倍；
 *  - 御守：回复 15% 上限血量，首领反击仅 0.45 倍；
 *  - 全力：1.8 倍伤害，但被反击 1.5 倍，且气血不足 30% 使不出；
 *  - 首领半血进入狂怒：攻击额外提高 20%；破势命中当回合首领无法反击。
 *  - 通关：情绪值 + 修为双奖励（钱包 emotion/total_gain 同步累加）；阵亡/撤退无奖励。
 *  - 同一玩家的战斗操作在事务内锁定玩家行，并以回合号条件更新，避免并发重复结算。
 */
@Service
public class DungeonServiceImpl implements DungeonService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** 我方战力换算 */
    private static final int BASE_HP = 140;
    private static final int HP_PER_CULT = 3;
    private static final int HP_BONUS_CAP = 260;
    private static final int BASE_ATK = 26;
    private static final int ATK_PER_CULT = 25;
    private static final int ATK_BONUS_CAP = 45;

    /** 首领狂怒 */
    private static final double RAGE_STEP = 0.08;
    private static final double RAGE_CAP = 2.5;

    /** 首领半血进入狂怒，攻击额外提高 20%；破势命中当回合不反击 */
    private static final double ENRAGE_HP_RATE = 0.50;
    private static final double ENRAGE_ATK_RATE = 1.20;

    /** 招式系数 */
    private static final double GUARD_HEAL_RATE = 0.15;
    private static final double GUARD_TAKEN_RATE = 0.45;
    private static final double POWER_RATE = 1.8;
    private static final double POWER_TAKEN_RATE = 1.5;
    private static final double POWER_HP_GATE = 0.30;
    private static final double CRIT_CHANCE = 0.12;
    private static final double CRIT_RATE = 1.5;

    /** 战绩展示条数 */
    private static final int RECORD_LIMIT = 8;

    public static final String ACT_ATTACK = "attack";
    public static final String ACT_GUARD = "guard";
    public static final String ACT_POWER = "power";

    @Autowired
    private DungeonMapper dungeonMapper;

    @Autowired
    private DungeonRunMapper runMapper;

    @Autowired
    private UserCultivationMapper cultivationMapper;

    @Autowired
    private UserEmotionMapper emotionMapper;

    @Autowired
    private ShopRecordMapper shopRecordMapper;

    @Autowired
    private ShopItemMapper shopItemMapper;

    /* ================= 面板 ================= */

    @Override
    public DungeonOverview overview(Long userId) {
        int cultivation = nvl(cultivationOf(userId).getTotalCultivation());
        UserEmotion wallet = walletOf(userId);
        int camp = wallet == null || wallet.getCamp() == null ? 1 : wallet.getCamp();
        LocalDateTime dayStart = LocalDate.now().atStartOfDay();

        DungeonOverview vo = new DungeonOverview();
        vo.setEmotion(wallet == null ? 0 : nvl(wallet.getEmotion()));
        vo.setCultivation(cultivation);
        vo.setRealmTitle(realmTitleOf(cultivation, camp));
        vo.setPlayerMaxHp(playerMaxHp(cultivation));
        vo.setPlayerAtk(playerAtk(cultivation));
        vo.setServerTime(LocalDateTime.now().format(TIME_FMT));

        List<Dungeon> dungeons = dungeonMapper.selectList(Wrappers.lambdaQuery(Dungeon.class)
                .eq(Dungeon::getStatus, 1)
                .orderByAsc(Dungeon::getSortNo)
                .orderByAsc(Dungeon::getId));

        // 今日每副本已挑战次数（含撤退 / 阵亡，开一场就计一次）
        Map<Long, Integer> usedToday = new HashMap<>();
        for (DungeonRun r : runMapper.selectList(Wrappers.lambdaQuery(DungeonRun.class)
                .eq(DungeonRun::getUserId, userId)
                .ge(DungeonRun::getCreatedAt, dayStart))) {
            usedToday.merge(r.getDungeonId(), 1, Integer::sum);
        }

        // 历史战绩（最近 200 条里统计，够用且不拖库）
        List<DungeonRun> finished = runMapper.selectList(Wrappers.lambdaQuery(DungeonRun.class)
                .eq(DungeonRun::getUserId, userId)
                .ne(DungeonRun::getStatus, DungeonRun.STATUS_FIGHTING)
                .orderByDesc(DungeonRun::getId)
                .last("LIMIT 200"));
        Map<Long, Integer> clearCount = new HashMap<>();
        int winCount = 0;
        for (DungeonRun r : finished) {
            if (nvl(r.getStatus()) == DungeonRun.STATUS_WIN) {
                clearCount.merge(r.getDungeonId(), 1, Integer::sum);
                winCount++;
            }
        }
        vo.setWinCount(winCount);
        vo.setRunCount(finished.size());

        int todayRemain = 0;
        List<DungeonOverview.DungeonCard> cards = new ArrayList<>(dungeons.size());
        for (Dungeon d : dungeons) {
            int limit = Math.max(0, nvl(d.getDailyLimit()));
            int remain = Math.max(0, limit - usedToday.getOrDefault(d.getId(), 0));
            todayRemain += remain;

            DungeonOverview.DungeonCard card = new DungeonOverview.DungeonCard();
            card.setId(d.getId());
            card.setCode(d.getCode());
            card.setName(d.getName());
            card.setSubtitle(d.getSubtitle());
            card.setDescription(d.getDescription());
            card.setBossName(d.getBossName());
            card.setBossGlyph(d.getBossGlyph());
            card.setBossIcon(d.getBossIcon());
            card.setBossColor(d.getBossColor());
            card.setBossHp(nvl(d.getBossHp()));
            card.setBossAtk(nvl(d.getBossAtk()));
            card.setMinCultivation(nvl(d.getMinCultivation()));
            card.setMinRealmTitle(realmTitleOf(nvl(d.getMinCultivation()), camp));
            card.setRewardEmotion(nvl(d.getRewardEmotion()));
            card.setRewardCultivation(nvl(d.getRewardCultivation()));
            card.setDailyLimit(limit);
            card.setRemainAttempts(remain);
            card.setUnlocked(cultivation >= nvl(d.getMinCultivation()));
            card.setLockHint(cultivation >= nvl(d.getMinCultivation()) ? null
                    : "需累计修为 " + nvl(d.getMinCultivation()) + "（" + card.getMinRealmTitle() + "）");
            card.setClearCount(clearCount.getOrDefault(d.getId(), 0));
            cards.add(card);
        }
        vo.setDungeons(cards);
        vo.setTodayRemain(todayRemain);
        vo.setRecords(buildRecords(finished));
        return vo;
    }

    /* ================= 动作 ================= */

    @Override
    @Transactional(rollbackFor = Exception.class)
    public synchronized DungeonBattle start(Long userId, Long dungeonId) {
        runMapper.lockPlayer(userId);
        Dungeon d = dungeonId == null ? null : dungeonMapper.selectById(dungeonId);
        if (d == null || nvl(d.getStatus()) != 1) {
            throw new IllegalStateException("这个秘境暂时关闭了");
        }

        int cultivation = nvl(cultivationOf(userId).getTotalCultivation());
        UserEmotion wallet = walletOf(userId);
        int camp = wallet == null || wallet.getCamp() == null ? 1 : wallet.getCamp();
        if (cultivation < nvl(d.getMinCultivation())) {
            throw new IllegalStateException("修为不足，需累计修为 " + nvl(d.getMinCultivation())
                    + "（" + realmTitleOf(nvl(d.getMinCultivation()), camp) + "）");
        }

        int limit = Math.max(0, nvl(d.getDailyLimit()));
        if (todayCount(userId, d.getId()) >= limit) {
            throw new IllegalStateException("今日「" + d.getName() + "」已挑战 " + limit + " 次，明天再来");
        }

        // 同一个人只保留一场进行中的对战：旧的未打完直接按撤退收掉
        abandonActiveRuns(userId);

        int maxHp = playerMaxHp(cultivation);
        DungeonRun run = new DungeonRun();
        run.setUserId(userId);
        run.setDungeonId(d.getId());
        run.setPlayerHp(maxHp);
        run.setPlayerMaxHp(maxHp);
        run.setBossHp(nvl(d.getBossHp()));
        run.setBossMaxHp(nvl(d.getBossHp()));
        run.setRoundNo(0);
        run.setAttackBonus(0);
        run.setStatus(DungeonRun.STATUS_FIGHTING);
        run.setDamageDealt(0);
        run.setDamageTaken(0);
        run.setCreatedAt(LocalDateTime.now());
        runMapper.insert(run);

        DungeonBattle battle = baseBattle(d, run, cultivation, wallet);
        battle.getLogs().add("你踏入「" + d.getName() + "」，" + d.getBossName() + " 缓缓现身。");
        battle.getLogs().add("当前气血 " + maxHp + "／攻击 " + playerAtk(cultivation) + "，出招吧。");
        battle.setMessage("秘境已开启");
        return battle;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public synchronized DungeonBattle act(Long userId, Long runId, String action) {
        runMapper.lockPlayer(userId);
        DungeonRun run = loadRun(userId, runId);
        if (nvl(run.getStatus()) != DungeonRun.STATUS_FIGHTING) {
            throw new IllegalStateException("这场对战已经结束了");
        }
        Dungeon d = dungeonMapper.selectById(run.getDungeonId());
        if (d == null) {
            throw new IllegalStateException("秘境已消失");
        }

        int cultivation = nvl(cultivationOf(userId).getTotalCultivation());
        int atk = playerAtk(cultivation) + nvl(run.getAttackBonus());
        int round = nvl(run.getRoundNo()) + 1;
        double rage = rageOf(round);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        String act = action == null || action.isEmpty() ? ACT_ATTACK : action;
        if (!ACT_ATTACK.equals(act) && !ACT_GUARD.equals(act) && !ACT_POWER.equals(act)) {
            throw new IllegalStateException("没有这个招式");
        }

        int previousRound = nvl(run.getRoundNo());
        List<String> logs = new ArrayList<>();
        int dealt = 0;
        int taken = 0;
        boolean crit = false;
        boolean enrageBroken = false;

        if (ACT_GUARD.equals(act)) {
            int before = nvl(run.getPlayerHp());
            int heal = (int) Math.round(nvl(run.getPlayerMaxHp()) * GUARD_HEAL_RATE);
            run.setPlayerHp(Math.min(nvl(run.getPlayerMaxHp()), before + heal));
            int healed = nvl(run.getPlayerHp()) - before;
            logs.add(healed > 0
                    ? "你凝神御守，气机回稳，气血 +" + healed
                    : "你凝神御守，气血虽已充盈，气机却更沉稳了");
            taken = bossHit(run, d, rage, GUARD_TAKEN_RATE, rnd);
        } else {
            boolean power = ACT_POWER.equals(act);
            if (power && nvl(run.getPlayerHp()) <= Math.round(nvl(run.getPlayerMaxHp()) * POWER_HP_GATE)) {
                throw new IllegalStateException("气血不足三成，使不出全力一击");
            }
            dealt = playerHit(atk, power ? POWER_RATE : 1.0, rnd);
            if (rnd.nextDouble() < CRIT_CHANCE) {
                crit = true;
                dealt = (int) Math.round(dealt * CRIT_RATE);
            }
            enrageBroken = damageBoss(run, d, dealt, logs);
            logs.add((power ? "你倾尽全力一击，" : "你出手攻击，") + "对「" + d.getBossName() + "」造成 "
                    + dealt + " 点伤害" + (crit ? "（会心一击！）" : ""));
            if (nvl(run.getBossHp()) > 0 && !enrageBroken) {
                taken = bossHit(run, d, rage, power ? POWER_TAKEN_RATE : 1.0, rnd);
            }
        }

        if (nvl(run.getBossHp()) > 0 && taken > 0) {
            run.setPlayerHp(Math.max(0, nvl(run.getPlayerHp()) - taken));
            logs.add(d.getBossName() + " 反手一击，你受到 " + taken + " 点伤害"
                    + (ACT_GUARD.equals(act) ? "（御守减伤）" : ""));
            if (rage >= 1.72) {
                logs.add("首领狂怒渐盛（×" + String.format("%.1f", rage) + "），出手愈发凶狠…");
            }
        }

        int status = DungeonRun.STATUS_FIGHTING;
        int rewardEmotion = 0;
        int rewardCultivation = 0;
        if (nvl(run.getBossHp()) <= 0) {
            status = DungeonRun.STATUS_WIN;
            rewardEmotion = nvl(d.getRewardEmotion());
            rewardCultivation = nvl(d.getRewardCultivation());
            logs.add("「" + d.getBossName() + "」散作一缕青烟，秘境通关！");
        } else if (nvl(run.getPlayerHp()) <= 0) {
            status = DungeonRun.STATUS_LOSE;
            logs.add("你力竭倒下，被「" + d.getBossName() + "」送出了秘境…");
        }

        run.setRoundNo(round);
        run.setDamageDealt(nvl(run.getDamageDealt()) + dealt);
        run.setDamageTaken(nvl(run.getDamageTaken()) + taken);
        run.setStatus(status);
        if (status != DungeonRun.STATUS_FIGHTING) {
            run.setFinishedAt(LocalDateTime.now());
        }
        saveFightingResult(run, previousRound);

        if (status == DungeonRun.STATUS_WIN) {
            grantRewards(userId, rewardEmotion, rewardCultivation);
        }

        int latestCultivation = nvl(cultivationOf(userId).getTotalCultivation());
        DungeonBattle battle = baseBattle(d, run, latestCultivation, walletOf(userId));
        battle.setLogs(logs);
        battle.setDealtDamage(dealt);
        battle.setTakenDamage(taken);
        battle.setCrit(crit);
        battle.setStatus(status);
        battle.setStatusText(statusText(status));
        battle.setRewardEmotion(rewardEmotion);
        battle.setRewardCultivation(rewardCultivation);
        if (status == DungeonRun.STATUS_WIN) {
            battle.setMessage("通关！情绪值 +" + rewardEmotion + "，修为 +" + rewardCultivation);
        } else if (status == DungeonRun.STATUS_LOSE) {
            battle.setMessage("你倒在了 " + d.getBossName() + " 面前，明日再来");
        } else {
            battle.setMessage("第 " + round + " 回合");
        }
        return battle;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public synchronized DungeonBattle useItem(Long userId, Long runId, Long recordId) {
        runMapper.lockPlayer(userId);
        DungeonRun run = loadRun(userId, runId);
        if (nvl(run.getStatus()) != DungeonRun.STATUS_FIGHTING) {
            throw new IllegalStateException("这场对战已经结束了");
        }
        Dungeon d = dungeonMapper.selectById(run.getDungeonId());
        if (d == null) {
            throw new IllegalStateException("秘境已消失");
        }

        ShopRecord record = recordId == null ? null : shopRecordMapper.selectById(recordId);
        if (record == null || userId == null || !userId.equals(record.getUserId())) {
            throw new IllegalStateException("没有这件宝贝的兑换记录");
        }
        if (ShopRecord.STATUS_USED == nvl(record.getUsed())) {
            throw new IllegalStateException("这件宝贝已经用掉了");
        }
        ShopItem item = shopItemMapper.selectById(record.getItemId());
        if (item == null) {
            throw new IllegalStateException("宝贝已下架，无法使用");
        }
        String category = item.getCategory();
        if (!ShopItem.CAT_FABAO.equals(category)
                && !ShopItem.CAT_DANYAO.equals(category)
                && !ShopItem.CAT_GONGFA.equals(category)) {
            throw new IllegalStateException("这件宝贝不能在副本中使用");
        }

        // 原子消耗，避免与主页服用、重复点击并发扣掉同一件物品
        if (shopRecordMapper.consumeOnce(userId, recordId) != 1) {
            throw new IllegalStateException("这件宝贝已经被用掉了");
        }

        int cultivation = nvl(cultivationOf(userId).getTotalCultivation());
        int round = nvl(run.getRoundNo()) + 1;
        double rage = rageOf(round);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int previousRound = nvl(run.getRoundNo());
        List<String> logs = new ArrayList<>();
        int dealt = 0;
        int taken = 0;
        boolean enrageBroken = false;

        if (ShopItem.CAT_DANYAO.equals(category)) {
            int before = nvl(run.getPlayerHp());
            int heal = itemHeal(item, nvl(run.getPlayerMaxHp()));
            run.setPlayerHp(Math.min(nvl(run.getPlayerMaxHp()), before + heal));
            int healed = nvl(run.getPlayerHp()) - before;
            logs.add("你服用「" + item.getName() + "」，气血 +" + healed + "。");
            taken = bossHit(run, d, rage, 1.0, rnd);
        } else if (ShopItem.CAT_GONGFA.equals(category)) {
            int bonus = itemAttackBonus(item);
            run.setAttackBonus(nvl(run.getAttackBonus()) + bonus);
            logs.add("你参悟「" + item.getName() + "」，本场攻击 +" + bonus + "。");
            dealt = playerHit(playerAtk(cultivation) + nvl(run.getAttackBonus()), 1.0, rnd);
            enrageBroken = damageBoss(run, d, dealt, logs);
            logs.add("功法流转，你对「" + d.getBossName() + "」造成 " + dealt + " 点伤害。");
            if (nvl(run.getBossHp()) > 0 && !enrageBroken) {
                taken = bossHit(run, d, rage, 1.0, rnd);
            }
        } else {
            dealt = itemDamage(item);
            enrageBroken = damageBoss(run, d, dealt, logs);
            logs.add("你祭出「" + item.getName() + "」，对「" + d.getBossName() + "」造成 "
                    + dealt + " 点伤害。");
            if (nvl(run.getBossHp()) > 0 && !enrageBroken) {
                taken = bossHit(run, d, rage, 1.0, rnd);
            }
        }

        if (nvl(run.getBossHp()) > 0 && taken > 0) {
            run.setPlayerHp(Math.max(0, nvl(run.getPlayerHp()) - taken));
            logs.add(d.getBossName() + " 反手一击，你受到 " + taken + " 点伤害。");
        }

        int status = DungeonRun.STATUS_FIGHTING;
        int rewardEmotion = 0;
        int rewardCultivation = 0;
        if (nvl(run.getBossHp()) <= 0) {
            status = DungeonRun.STATUS_WIN;
            rewardEmotion = nvl(d.getRewardEmotion());
            rewardCultivation = nvl(d.getRewardCultivation());
            logs.add("「" + d.getBossName() + "」散作一缕青烟，秘境通关！");
        } else if (nvl(run.getPlayerHp()) <= 0) {
            status = DungeonRun.STATUS_LOSE;
            logs.add("你力竭倒下，被「" + d.getBossName() + "」送出了秘境…");
        }

        run.setRoundNo(round);
        run.setDamageDealt(nvl(run.getDamageDealt()) + dealt);
        run.setDamageTaken(nvl(run.getDamageTaken()) + taken);
        run.setStatus(status);
        if (status != DungeonRun.STATUS_FIGHTING) {
            run.setFinishedAt(LocalDateTime.now());
        }
        saveFightingResult(run, previousRound);

        if (status == DungeonRun.STATUS_WIN) {
            grantRewards(userId, rewardEmotion, rewardCultivation);
        }

        int latestCultivation = nvl(cultivationOf(userId).getTotalCultivation());
        DungeonBattle battle = baseBattle(d, run, latestCultivation, walletOf(userId));
        battle.setLogs(logs);
        battle.setDealtDamage(dealt);
        battle.setTakenDamage(taken);
        battle.setCrit(false);
        battle.setStatus(status);
        battle.setStatusText(statusText(status));
        battle.setRewardEmotion(rewardEmotion);
        battle.setRewardCultivation(rewardCultivation);
        if (status == DungeonRun.STATUS_WIN) {
            battle.setMessage("通关！情绪值 +" + rewardEmotion + "，修为 +" + rewardCultivation);
        } else if (status == DungeonRun.STATUS_LOSE) {
            battle.setMessage("你倒在了 " + d.getBossName() + " 面前，明日再来");
        } else {
            battle.setMessage("第 " + round + " 回合");
        }
        return battle;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public synchronized DungeonBattle flee(Long userId, Long runId) {
        runMapper.lockPlayer(userId);
        DungeonRun run = loadRun(userId, runId);
        if (nvl(run.getStatus()) != DungeonRun.STATUS_FIGHTING) {
            throw new IllegalStateException("这场对战已经结束了");
        }
        Dungeon d = dungeonMapper.selectById(run.getDungeonId());
        if (d == null) {
            throw new IllegalStateException("秘境已消失");
        }

        run.setStatus(DungeonRun.STATUS_FLEE);
        run.setFinishedAt(LocalDateTime.now());
        saveFightingResult(run, nvl(run.getRoundNo()));

        int cultivation = nvl(cultivationOf(userId).getTotalCultivation());
        DungeonBattle battle = baseBattle(d, run, cultivation, walletOf(userId));
        battle.getLogs().add("你收势退出了「" + d.getName() + "」，这一场算作撤退。");
        battle.setMessage("已撤退，本次挑战次数不返还");
        return battle;
    }

    @Override
    public DungeonBattle activeBattle(Long userId) {
        List<DungeonRun> runs = runMapper.selectList(Wrappers.lambdaQuery(DungeonRun.class)
                .eq(DungeonRun::getUserId, userId)
                .eq(DungeonRun::getStatus, DungeonRun.STATUS_FIGHTING)
                .orderByDesc(DungeonRun::getId)
                .last("LIMIT 1"));
        if (runs.isEmpty()) {
            return null;
        }
        DungeonRun run = runs.get(0);
        Dungeon d = dungeonMapper.selectById(run.getDungeonId());
        if (d == null || nvl(d.getStatus()) != 1) {
            return null;
        }
        DungeonBattle battle = baseBattle(d, run,
                nvl(cultivationOf(userId).getTotalCultivation()), walletOf(userId));
        battle.getLogs().add("已恢复进行中的对战，当前第 " + Math.max(1, nvl(run.getRoundNo()) + 1) + " 回合。");
        return battle;
    }

    /* ================= 内部辅助 ================= */

    /** 条件更新作为最后防线；旧请求不能覆盖新回合或重复结算。 */
    private void saveFightingResult(DungeonRun run, int expectedRound) {
        int updated = runMapper.update(run, Wrappers.lambdaUpdate(DungeonRun.class)
                .eq(DungeonRun::getId, run.getId())
                .eq(DungeonRun::getStatus, DungeonRun.STATUS_FIGHTING)
                .eq(DungeonRun::getRoundNo, expectedRound));
        if (updated != 1) {
            throw new IllegalStateException("对战状态已变化，请刷新后重试");
        }
    }

    /** 扣减首领血量；返回是否刚触发半血破势硬直。 */
    private boolean damageBoss(DungeonRun run, Dungeon dungeon, int damage, List<String> logs) {
        int before = nvl(run.getBossHp());
        int threshold = (int) Math.ceil(nvl(run.getBossMaxHp()) * ENRAGE_HP_RATE);
        int after = Math.max(0, before - damage);
        run.setBossHp(after);
        boolean enrageBroken = before > threshold && after > 0 && after <= threshold;
        if (enrageBroken) {
            logs.add("你抓住破绽，打断首领蓄势！本轮首领无法反击。");
            logs.add(dungeon.getBossName() + " 进入半血狂怒，攻击提高 20%！");
        }
        return enrageBroken;
    }

    private DungeonRun loadRun(Long userId, Long runId) {
        DungeonRun run = runId == null ? null : runMapper.selectById(runId);
        if (run == null || userId == null || !userId.equals(run.getUserId())) {
            throw new IllegalStateException("这场对战不存在");
        }
        return run;
    }

    private int todayCount(Long userId, Long dungeonId) {
        return Math.toIntExact(runMapper.selectCount(Wrappers.lambdaQuery(DungeonRun.class)
                .eq(DungeonRun::getUserId, userId)
                .eq(DungeonRun::getDungeonId, dungeonId)
                .ge(DungeonRun::getCreatedAt, LocalDate.now().atStartOfDay())));
    }

    /** 把该用户所有「战斗中」的记录按撤退收掉 */
    private void abandonActiveRuns(Long userId) {
        List<DungeonRun> actives = runMapper.selectList(Wrappers.lambdaQuery(DungeonRun.class)
                .eq(DungeonRun::getUserId, userId)
                .eq(DungeonRun::getStatus, DungeonRun.STATUS_FIGHTING));
        for (DungeonRun r : actives) {
            r.setStatus(DungeonRun.STATUS_FLEE);
            r.setFinishedAt(LocalDateTime.now());
            runMapper.updateById(r);
        }
    }

    private DungeonBattle baseBattle(Dungeon d, DungeonRun run, int cultivation, UserEmotion wallet) {
        DungeonBattle b = new DungeonBattle();
        b.setRunId(run.getId());
        b.setDungeonId(d.getId());
        b.setName(d.getName());
        b.setSubtitle(d.getSubtitle());
        b.setBossName(d.getBossName());
        b.setBossGlyph(d.getBossGlyph());
        b.setBossIcon(d.getBossIcon());
        b.setBossColor(d.getBossColor());
        b.setPlayerHp(nvl(run.getPlayerHp()));
        b.setPlayerMaxHp(nvl(run.getPlayerMaxHp()));
        b.setPlayerAtk(playerAtk(cultivation) + nvl(run.getAttackBonus()));
        b.setBossHp(nvl(run.getBossHp()));
        b.setBossMaxHp(nvl(run.getBossMaxHp()));
        b.setBossAtk(nvl(d.getBossAtk()));
        b.setBossRage(rageOf(nvl(run.getRoundNo()) + 1));
        boolean enraged = isEnraged(run);
        b.setBossPhase(enraged ? 2 : 1);
        b.setBossPhaseText(enraged ? "半血狂怒" : "常势");
        b.setRoundNo(nvl(run.getRoundNo()));
        b.setStatus(nvl(run.getStatus()));
        b.setStatusText(statusText(nvl(run.getStatus())));
        b.setTotalEmotion(wallet == null ? 0 : nvl(wallet.getEmotion()));
        b.setTotalCultivation(cultivation);
        b.setUsableItems(usableItems(run.getUserId(), nvl(run.getPlayerMaxHp())));
        return b;
    }

    /** 副本背包：所有未使用的商店兑换记录，按最近兑入优先 */
    private List<DungeonBattle.UsableItem> usableItems(Long userId, int maxHp) {
        List<ShopRecord> records = shopRecordMapper.selectList(Wrappers.lambdaQuery(ShopRecord.class)
                .eq(ShopRecord::getUserId, userId)
                .eq(ShopRecord::getUsed, ShopRecord.STATUS_UNUSED)
                .orderByDesc(ShopRecord::getId));
        if (records.isEmpty()) {
            return new ArrayList<>();
        }

        Map<Long, ShopItem> items = new HashMap<>(records.size() * 2);
        for (ShopItem item : shopItemMapper.selectBatchIds(
                records.stream().map(ShopRecord::getItemId).distinct().toList())) {
            items.put(item.getId(), item);
        }

        List<DungeonBattle.UsableItem> list = new ArrayList<>(records.size());
        for (ShopRecord record : records) {
            ShopItem item = items.get(record.getItemId());
            if (item == null || (!ShopItem.CAT_FABAO.equals(item.getCategory())
                    && !ShopItem.CAT_DANYAO.equals(item.getCategory())
                    && !ShopItem.CAT_GONGFA.equals(item.getCategory()))) {
                continue;
            }
            DungeonBattle.UsableItem row = new DungeonBattle.UsableItem();
            row.setRecordId(record.getId());
            row.setItemId(item.getId());
            row.setName(item.getName());
            row.setGlyph(item.getGlyph() == null || item.getGlyph().isEmpty() ? "🎁" : item.getGlyph());
            row.setIcon(item.getIcon());
            row.setColor(item.getColor() == null || item.getColor().isEmpty() ? "#ff9eb5" : item.getColor());
            row.setCategory(item.getCategory());
            row.setCategoryText(Categories.textOf(item.getCategory()));
            row.setEffectText(itemEffectText(item, maxHp));
            list.add(row);
        }
        return list;
    }

    private String itemEffectText(ShopItem item, int maxHp) {
        if (ShopItem.CAT_DANYAO.equals(item.getCategory())) {
            return "回复 " + itemHeal(item, maxHp) + " 气血";
        }
        if (ShopItem.CAT_GONGFA.equals(item.getCategory())) {
            return "本场攻击 +" + itemAttackBonus(item);
        }
        return "造成 " + itemDamage(item) + " 伤害";
    }

    /** 丹药按修为收益换算，单次最多回复半血，避免稀有丹直接满血 */
    private int itemHeal(ShopItem item, int maxHp) {
        int heal = Math.max(20, nvl(item.getExpGain()) * 2);
        return Math.min(Math.max(0, maxHp / 2), heal);
    }

    /** 功法按修为收益换算本场攻击加成 */
    private int itemAttackBonus(ShopItem item) {
        return Math.max(2, (int) Math.ceil(nvl(item.getExpGain()) / 5.0));
    }

    /** 法宝没有修为收益，按兑换价格换算一次性伤害 */
    private int itemDamage(ShopItem item) {
        return Math.max(15, (int) Math.round(nvl(item.getPrice()) / 8.0));
    }

    private List<DungeonOverview.RecordRow> buildRecords(List<DungeonRun> runs) {
        if (runs.isEmpty()) {
            return new ArrayList<>();
        }
        List<DungeonRun> top = runs.size() > RECORD_LIMIT ? runs.subList(0, RECORD_LIMIT) : runs;
        Map<Long, Dungeon> dungeons = new HashMap<>();
        for (Dungeon d : dungeonMapper.selectBatchIds(
                top.stream().map(DungeonRun::getDungeonId).distinct().toList())) {
            dungeons.put(d.getId(), d);
        }
        List<DungeonOverview.RecordRow> rows = new ArrayList<>(top.size());
        for (DungeonRun r : top) {
            Dungeon d = dungeons.get(r.getDungeonId());
            DungeonOverview.RecordRow row = new DungeonOverview.RecordRow();
            row.setId(r.getId());
            row.setName(d == null ? "已撤下的秘境" : d.getName());
            row.setBossName(d == null ? "—" : d.getBossName());
            row.setBossGlyph(d == null ? "❔" : d.getBossGlyph());
            row.setBossIcon(d == null ? null : d.getBossIcon());
            row.setBossColor(d == null ? "#ff9eb5" : d.getBossColor());
            row.setResult(nvl(r.getStatus()));
            row.setResultText(statusText(nvl(r.getStatus())));
            row.setRoundNo(nvl(r.getRoundNo()));
            row.setDamageDealt(nvl(r.getDamageDealt()));
            row.setRewardEmotion(nvl(r.getStatus()) == DungeonRun.STATUS_WIN && d != null ? nvl(d.getRewardEmotion()) : 0);
            row.setRewardCultivation(nvl(r.getStatus()) == DungeonRun.STATUS_WIN && d != null ? nvl(d.getRewardCultivation()) : 0);
            row.setFinishedAt(r.getFinishedAt() == null ? null : r.getFinishedAt().format(TIME_FMT));
            rows.add(row);
        }
        return rows;
    }

    /** 通关奖励：情绪值进钱包（emotion + total_gain），修为进累计修为 */
    private void grantRewards(Long userId, int emotion, int cultivation) {
        LocalDateTime now = LocalDateTime.now();
        UserEmotion wallet = walletOf(userId);
        if (wallet == null) {
            wallet = new UserEmotion();
            wallet.setUserId(userId);
            wallet.setEmotion(emotion);
            wallet.setTotalGain(emotion);
            wallet.setCompletedCount(0);
            wallet.setUpdatedAt(now);
            emotionMapper.insert(wallet);
        } else {
            wallet.setEmotion(nvl(wallet.getEmotion()) + emotion);
            wallet.setTotalGain(nvl(wallet.getTotalGain()) + emotion);
            wallet.setUpdatedAt(now);
            emotionMapper.updateById(wallet);
        }

        UserCultivation cult = cultivationOf(userId);
        int total = nvl(cult.getTotalCultivation()) + cultivation;
        cult.setTotalCultivation(total);
        cult.setUpdatedAt(now);
        if (cult.getMeditateCount() == null) {
            cult.setMeditateCount(0);
        }
        if (cultMapperRowExists(userId)) {
            cultivationMapper.updateById(cult);
        } else {
            cult.setUserId(userId);
            cultivationMapper.insert(cult);
        }
    }

    /** 修为行是否存在（total_cultivation 可能是 0，不能靠它判断） */
    private boolean cultMapperRowExists(Long userId) {
        return userId != null && cultivationMapper.selectById(userId) != null;
    }

    private UserCultivation cultivationOf(Long userId) {
        UserCultivation cult = userId == null ? null : cultivationMapper.selectById(userId);
        if (cult == null) {
            cult = new UserCultivation();
            cult.setUserId(userId);
            cult.setTotalCultivation(0);
            cult.setMeditateCount(0);
        }
        return cult;
    }

    private UserEmotion walletOf(Long userId) {
        return userId == null ? null : emotionMapper.selectById(userId);
    }

    private int playerMaxHp(int cultivation) {
        return BASE_HP + Math.min(HP_BONUS_CAP, Math.max(0, cultivation) / HP_PER_CULT);
    }

    private int playerAtk(int cultivation) {
        return BASE_ATK + Math.min(ATK_BONUS_CAP, Math.max(0, cultivation) / ATK_PER_CULT);
    }

    /** 第 n 回合的首领攻击倍率 */
    private double rageOf(int round) {
        return Math.min(RAGE_CAP, 1 + RAGE_STEP * Math.max(0, round - 1));
    }

    private int playerHit(int atk, double rate, ThreadLocalRandom rnd) {
        double swing = 0.9 + rnd.nextDouble() * 0.2;
        return Math.max(1, (int) Math.round(atk * rate * swing));
    }

    private boolean isEnraged(DungeonRun run) {
        return nvl(run.getBossMaxHp()) > 0
                && nvl(run.getBossHp()) * 2 <= nvl(run.getBossMaxHp());
    }

    private int bossHit(DungeonRun run, Dungeon d, double rage, double takenRate, ThreadLocalRandom rnd) {
        double swing = 0.85 + rnd.nextDouble() * 0.3;
        double phaseRate = isEnraged(run) ? ENRAGE_ATK_RATE : 1.0;
        return Math.max(1, (int) Math.round(nvl(d.getBossAtk()) * rage * takenRate * phaseRate * swing));
    }

    private String statusText(int status) {
        switch (status) {
            case DungeonRun.STATUS_WIN:
                return "秘境通关";
            case DungeonRun.STATUS_LOSE:
                return "力竭阵亡";
            case DungeonRun.STATUS_FLEE:
                return "已撤退";
            default:
                return "战斗中";
        }
    }

    private String realmTitleOf(int cultivation, int camp) {
        String[] titles = camp == 2 ? RealmLadder.DEMON_TITLES : RealmLadder.CULTIVATOR_TITLES;
        int idx = RealmLadder.indexOf(cultivation);
        return titles[Math.min(idx, titles.length - 1)];
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }
}
