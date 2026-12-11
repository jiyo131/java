package com.fenglin.springboottest.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fenglin.springboottest.common.RealmLadder;
import com.fenglin.springboottest.common.Result;
import com.fenglin.springboottest.controller.dto.PageResult;
import com.fenglin.springboottest.entity.Dungeon;
import com.fenglin.springboottest.entity.DungeonRun;
import com.fenglin.springboottest.entity.User;
import com.fenglin.springboottest.mapper.DungeonMapper;
import com.fenglin.springboottest.mapper.DungeonRunMapper;
import com.fenglin.springboottest.mapper.UserMapper;
import com.fenglin.springboottest.service.AdminGuard;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台 · 副本管理（「涂山秘境」副本模板的增删改查 + 对战记录）。
 *
 * <p>状态：1 开放（玩家可挑战）/ 0 关闭（从秘境列表撤下，已开战的对局仍可继续）。</p>
 * <p>已有对战记录的副本不可删除（避免 star_dungeon_run 悬空），可改为「关闭」。</p>
 */
@RestController
@RequestMapping("/api/admin/dungeon")
public class AdminDungeonController {

    private static final int MAX_SIZE = 50;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Autowired
    private AdminGuard adminGuard;

    @Autowired
    private DungeonMapper dungeonMapper;

    @Autowired
    private DungeonRunMapper runMapper;

    @Autowired
    private UserMapper userMapper;

    /** 副本列表：关键词 / 状态筛选 + 分页，行带通关总数与今日挑战次数 */
    @GetMapping("/list")
    public Result<PageResult<Map<String, Object>>> list(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, defaultValue = "-1") int status,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "10") int size) {
        if (adminGuard.adminOf(auth) == null) {
            return Result.fail(401, "未登录或登录已失效");
        }

        int p = Math.max(1, page);
        int s = size <= 0 ? 10 : Math.min(size, MAX_SIZE);

        LambdaQueryWrapper<Dungeon> qw = Wrappers.lambdaQuery(Dungeon.class);
        if (status == 0 || status == 1) {
            qw.eq(Dungeon::getStatus, status);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim().replaceAll("[%_\\\\]", "");
            qw.and(w -> w.like(Dungeon::getName, kw)
                    .or().like(Dungeon::getCode, kw)
                    .or().like(Dungeon::getBossName, kw)
                    .or().like(Dungeon::getSubtitle, kw));
        }

        long total = dungeonMapper.selectCount(qw);
        qw.orderByAsc(Dungeon::getSortNo).orderByAsc(Dungeon::getId)
                .last("LIMIT " + s + " OFFSET " + (long) (p - 1) * s);
        List<Dungeon> rows = dungeonMapper.selectList(qw);

        LocalDateTime dayStart = LocalDateTime.now().toLocalDate().atStartOfDay();
        List<Map<String, Object>> list = rows.stream().map(d -> {
            long runs = runMapper.selectCount(Wrappers.lambdaQuery(DungeonRun.class)
                    .eq(DungeonRun::getDungeonId, d.getId()));
            long wins = runMapper.selectCount(Wrappers.lambdaQuery(DungeonRun.class)
                    .eq(DungeonRun::getDungeonId, d.getId())
                    .eq(DungeonRun::getStatus, DungeonRun.STATUS_WIN));
            long today = runMapper.selectCount(Wrappers.lambdaQuery(DungeonRun.class)
                    .eq(DungeonRun::getDungeonId, d.getId())
                    .ge(DungeonRun::getCreatedAt, dayStart));

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("code", d.getCode());
            m.put("name", d.getName());
            m.put("subtitle", d.getSubtitle());
            m.put("description", d.getDescription());
            m.put("bossName", d.getBossName());
            m.put("bossGlyph", d.getBossGlyph());
            m.put("bossIcon", d.getBossIcon());
            m.put("bossColor", d.getBossColor());
            m.put("bossHp", d.getBossHp());
            m.put("bossAtk", d.getBossAtk());
            m.put("minCultivation", d.getMinCultivation());
            m.put("minRealmTitle", realmTitleOf(d.getMinCultivation() == null ? 0 : d.getMinCultivation()));
            m.put("rewardEmotion", d.getRewardEmotion());
            m.put("rewardCultivation", d.getRewardCultivation());
            m.put("dailyLimit", d.getDailyLimit());
            m.put("sortNo", d.getSortNo());
            m.put("status", d.getStatus());
            m.put("runCount", runs);
            m.put("winCount", wins);
            m.put("todayRuns", today);
            m.put("createdAt", d.getCreatedAt());
            return m;
        }).toList();
        return Result.ok(PageResult.of(list, total, p, s));
    }

    /** 新增副本 */
    @PostMapping
    public Result<Void> create(@RequestHeader(value = "Authorization", required = false) String auth,
                               @RequestBody Dungeon dungeon) {
        if (adminGuard.adminOf(auth) == null) {
            return Result.fail(401, "未登录或登录已失效");
        }
        String err = validate(dungeon, null);
        if (err != null) {
            return Result.fail(err);
        }
        normalize(dungeon);
        dungeon.setCreatedAt(LocalDateTime.now());
        dungeonMapper.insert(dungeon);
        return Result.ok();
    }

    /** 修改副本（编码不可改；已开战的对局按开战时快照继续） */
    @PutMapping("/{id}")
    public Result<Void> update(@RequestHeader(value = "Authorization", required = false) String auth,
                               @PathVariable("id") Long id, @RequestBody Dungeon dungeon) {
        if (adminGuard.adminOf(auth) == null) {
            return Result.fail(401, "未登录或登录已失效");
        }
        Dungeon old = id == null ? null : dungeonMapper.selectById(id);
        if (old == null) {
            return Result.fail(404, "副本不存在，可能已被删除");
        }
        String err = validate(dungeon, id);
        if (err != null) {
            return Result.fail(err);
        }
        normalize(dungeon);
        dungeon.setId(old.getId());
        dungeon.setCreatedAt(null);
        dungeonMapper.updateById(dungeon);
        return Result.ok();
    }

    /** 开放 / 关闭 */
    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@RequestHeader(value = "Authorization", required = false) String auth,
                                     @PathVariable("id") Long id,
                                     @RequestBody Map<String, Object> body) {
        if (adminGuard.adminOf(auth) == null) {
            return Result.fail(401, "未登录或登录已失效");
        }
        Dungeon old = id == null ? null : dungeonMapper.selectById(id);
        if (old == null) {
            return Result.fail(404, "副本不存在，可能已被删除");
        }
        int status;
        try {
            status = Integer.parseInt(String.valueOf(body.get("status")));
        } catch (Exception ex) {
            return Result.fail("状态参数不正确");
        }
        if (status != 0 && status != 1) {
            return Result.fail("状态参数不正确");
        }
        Dungeon patch = new Dungeon();
        patch.setId(old.getId());
        patch.setStatus(status);
        dungeonMapper.updateById(patch);
        return Result.ok();
    }

    /** 删除副本（已有对战记录时拒绝，可用「关闭」替代） */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@RequestHeader(value = "Authorization", required = false) String auth,
                               @PathVariable("id") Long id) {
        if (adminGuard.adminOf(auth) == null) {
            return Result.fail(401, "未登录或登录已失效");
        }
        Dungeon old = id == null ? null : dungeonMapper.selectById(id);
        if (old == null) {
            return Result.fail(404, "副本不存在，可能已被删除");
        }
        long runs = runMapper.selectCount(Wrappers.lambdaQuery(DungeonRun.class)
                .eq(DungeonRun::getDungeonId, id));
        if (runs > 0) {
            return Result.fail("该副本已有 " + runs + " 条对战记录，不能删除；可改为「关闭」隐藏");
        }
        dungeonMapper.deleteById(id);
        return Result.ok();
    }

    /** 对战记录：结果 / 副本筛选 + 分页（新纪录在前） */
    @GetMapping("/records")
    public Result<PageResult<Map<String, Object>>> records(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @RequestParam(required = false, defaultValue = "-1") int status,
            @RequestParam(required = false, defaultValue = "0") long dungeonId,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "10") int size) {
        if (adminGuard.adminOf(auth) == null) {
            return Result.fail(401, "未登录或登录已失效");
        }

        int p = Math.max(1, page);
        int s = size <= 0 ? 10 : Math.min(size, MAX_SIZE);

        LambdaQueryWrapper<DungeonRun> qw = Wrappers.lambdaQuery(DungeonRun.class);
        if (status == 2 || status == 3 || status == 4) {
            qw.eq(DungeonRun::getStatus, status);
        }
        if (dungeonId > 0) {
            qw.eq(DungeonRun::getDungeonId, dungeonId);
        }
        long total = runMapper.selectCount(qw);
        qw.orderByDesc(DungeonRun::getId)
                .last("LIMIT " + s + " OFFSET " + (long) (p - 1) * s);
        List<DungeonRun> rows = runMapper.selectList(qw);

        Map<Long, Dungeon> dungeons = new HashMap<>();
        List<Long> dungeonIds = rows.stream().map(DungeonRun::getDungeonId).distinct().toList();
        if (!dungeonIds.isEmpty()) {
            for (Dungeon d : dungeonMapper.selectBatchIds(dungeonIds)) {
                dungeons.put(d.getId(), d);
            }
        }
        Map<Long, String> userNames = new HashMap<>();
        for (DungeonRun r : rows) {
            Long uid = r.getUserId();
            if (uid != null && !userNames.containsKey(uid)) {
                User u = userMapper.selectById(uid);
                userNames.put(uid, u == null ? "已注销用户"
                        : (u.getNickname() == null || u.getNickname().isEmpty() ? u.getUsername() : u.getNickname()));
            }
        }

        List<Map<String, Object>> list = rows.stream().map(r -> {
            Dungeon d = dungeons.get(r.getDungeonId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("dungeonId", r.getDungeonId());
            m.put("name", d == null ? "已撤下的秘境" : d.getName());
            m.put("bossName", d == null ? "—" : d.getBossName());
            m.put("bossGlyph", d == null ? "❔" : d.getBossGlyph());
            m.put("bossIcon", d == null ? null : d.getBossIcon());
            m.put("bossColor", d == null ? null : d.getBossColor());
            m.put("userName", r.getUserId() == null ? "—" : userNames.get(r.getUserId()));
            m.put("status", r.getStatus());
            m.put("resultText", resultText(r.getStatus()));
            m.put("roundNo", r.getRoundNo());
            m.put("damageDealt", r.getDamageDealt());
            m.put("damageTaken", r.getDamageTaken());
            m.put("rewardEmotion", r.getStatus() != null && r.getStatus() == DungeonRun.STATUS_WIN && d != null
                    ? (d.getRewardEmotion() == null ? 0 : d.getRewardEmotion()) : 0);
            m.put("rewardCultivation", r.getStatus() != null && r.getStatus() == DungeonRun.STATUS_WIN && d != null
                    ? (d.getRewardCultivation() == null ? 0 : d.getRewardCultivation()) : 0);
            m.put("createdAt", r.getCreatedAt());
            m.put("finishedAt", r.getFinishedAt() == null ? null : r.getFinishedAt().format(TIME_FMT));
            return m;
        }).toList();
        return Result.ok(PageResult.of(list, total, p, s));
    }

    // ------------------------------------------------------------------

    private String validate(Dungeon d, Long duplicateId) {
        if (d == null) {
            return "请求体不能为空";
        }
        String code = d.getCode() == null ? "" : d.getCode().trim();
        if (code.isEmpty() || code.length() > 48) {
            return "副本编码必填，且不超过 48 字";
        }
        if (!code.matches("[A-Za-z0-9_-]+")) {
            return "副本编码只能包含字母、数字、下划线或中划线";
        }
        Dungeon same = dungeonMapper.selectOne(Wrappers.lambdaQuery(Dungeon.class).eq(Dungeon::getCode, code));
        if (same != null && !same.getId().equals(duplicateId)) {
            return "副本编码已存在：" + code;
        }
        String name = d.getName() == null ? "" : d.getName().trim();
        if (name.isEmpty() || name.length() > 64) {
            return "副本名称必填，且不超过 64 字";
        }
        String bossName = d.getBossName() == null ? "" : d.getBossName().trim();
        if (bossName.isEmpty() || bossName.length() > 64) {
            return "首领名称必填，且不超过 64 字";
        }
        if (d.getBossHp() == null || d.getBossHp() < 1 || d.getBossHp() > 999999) {
            return "首领血量需在 1 - 999999 之间";
        }
        if (d.getBossAtk() == null || d.getBossAtk() < 1 || d.getBossAtk() > 9999) {
            return "首领攻击需在 1 - 9999 之间";
        }
        if (d.getMinCultivation() == null) {
            d.setMinCultivation(0);
        }
        if (d.getMinCultivation() < 0 || d.getMinCultivation() > 99999) {
            return "修为门槛需在 0 - 99999 之间";
        }
        if (d.getRewardEmotion() == null) {
            d.setRewardEmotion(0);
        }
        if (d.getRewardEmotion() < 0 || d.getRewardEmotion() > 99999) {
            return "情绪值奖励需在 0 - 99999 之间";
        }
        if (d.getRewardCultivation() == null) {
            d.setRewardCultivation(0);
        }
        if (d.getRewardCultivation() < 0 || d.getRewardCultivation() > 99999) {
            return "修为奖励需在 0 - 99999 之间";
        }
        if (d.getDailyLimit() == null) {
            d.setDailyLimit(3);
        }
        if (d.getDailyLimit() < 1 || d.getDailyLimit() > 20) {
            return "每日次数需在 1 - 20 之间";
        }
        if (d.getSubtitle() != null && d.getSubtitle().length() > 128) {
            return "副标题不超过 128 字";
        }
        if (d.getDescription() != null && d.getDescription().length() > 500) {
            return "副本详情不超过 500 字";
        }
        if (d.getBossGlyph() != null && d.getBossGlyph().length() > 16) {
            return "首领图标不超过 16 字";
        }
        if (d.getBossIcon() != null && d.getBossIcon().length() > 255) {
            return "首领立绘路径不超过 255 字";
        }
        if (d.getBossColor() != null && d.getBossColor().length() > 16) {
            return "副本主色不超过 16 字";
        }
        if (d.getSortNo() != null && d.getSortNo() < 0) {
            return "排序值不能为负数";
        }
        if (d.getStatus() != null && d.getStatus() != 0 && d.getStatus() != 1) {
            return "状态只能是开放或关闭";
        }
        return null;
    }

    private void normalize(Dungeon d) {
        d.setCode(d.getCode().trim());
        d.setName(d.getName().trim());
        d.setBossName(d.getBossName().trim());
        if (d.getStatus() == null) {
            d.setStatus(1);
        }
        if (d.getSortNo() == null) {
            d.setSortNo(0);
        }
    }

    private String resultText(Integer status) {
        if (status == null) {
            return "—";
        }
        switch (status) {
            case DungeonRun.STATUS_WIN:
                return "通关";
            case DungeonRun.STATUS_LOSE:
                return "阵亡";
            case DungeonRun.STATUS_FLEE:
                return "撤退";
            default:
                return "战斗中";
        }
    }

    private String realmTitleOf(int cultivation) {
        return RealmLadder.CULTIVATOR_TITLES[Math.min(RealmLadder.indexOf(cultivation),
                RealmLadder.CULTIVATOR_TITLES.length - 1)];
    }
}
