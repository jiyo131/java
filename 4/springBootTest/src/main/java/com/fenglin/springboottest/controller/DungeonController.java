package com.fenglin.springboottest.controller;

import com.fenglin.springboottest.common.Result;
import com.fenglin.springboottest.controller.dto.DungeonBattle;
import com.fenglin.springboottest.controller.dto.DungeonOverview;
import com.fenglin.springboottest.service.DungeonService;
import com.fenglin.springboottest.service.TokenStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 「涂山秘境 · 副本对战」接口：面板 / 开战 / 出招 / 撤退，全部需要登录态。
 * 战斗结算在服务端完成，前端只传招式名（401 约定与 TaskController / AuctionController 一致）。
 */
@RestController
@RequestMapping("/api/dungeon")
public class DungeonController {

    @Autowired
    private DungeonService dungeonService;

    @Autowired
    private TokenStore tokenStore;

    /** 秘境面板：战力 + 副本列表 + 最近战绩 */
    @GetMapping
    public Result<DungeonOverview> overview(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = tokenStore.resolveUserId(authorization);
        if (userId == null) {
            return Result.fail(401, "登录已失效，请重新登录");
        }
        return Result.ok(dungeonService.overview(userId));
    }

    /** 恢复最近一场进行中的对战；没有则 data 为 null */
    @GetMapping("/run/active")
    public Result<DungeonBattle> activeBattle(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = tokenStore.resolveUserId(authorization);
        if (userId == null) {
            return Result.fail(401, "登录已失效，请重新登录");
        }
        return Result.ok(dungeonService.activeBattle(userId));
    }

    /** 踏入秘境：创建一场对战 */
    @PostMapping("/{dungeonId}/start")
    public Result<DungeonBattle> start(
            @PathVariable Long dungeonId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = tokenStore.resolveUserId(authorization);
        if (userId == null) {
            return Result.fail(401, "登录已失效，请重新登录");
        }
        try {
            return Result.ok(dungeonService.start(userId, dungeonId));
        } catch (IllegalStateException e) {
            return Result.fail(400, e.getMessage());
        }
    }

    /** 出一招：body { action: attack | guard | power } */
    @PostMapping("/run/{runId}/act")
    public Result<DungeonBattle> act(
            @PathVariable Long runId,
            @RequestBody(required = false) Map<String, String> body,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = tokenStore.resolveUserId(authorization);
        if (userId == null) {
            return Result.fail(401, "登录已失效，请重新登录");
        }
        try {
            String action = body == null ? null : body.get("action");
            return Result.ok(dungeonService.act(userId, runId, action));
        } catch (IllegalStateException e) {
            return Result.fail(400, e.getMessage());
        }
    }

    /** 使用商店物品：消耗一条兑换记录，并占用一个战斗回合 */
    @PostMapping("/run/{runId}/use/{recordId}")
    public Result<DungeonBattle> useItem(
            @PathVariable Long runId,
            @PathVariable Long recordId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = tokenStore.resolveUserId(authorization);
        if (userId == null) {
            return Result.fail(401, "登录已失效，请重新登录");
        }
        try {
            return Result.ok(dungeonService.useItem(userId, runId, recordId));
        } catch (IllegalStateException e) {
            return Result.fail(400, e.getMessage());
        }
    }

    /** 撤退：本场记为撤退，次数不返还 */
    @PostMapping("/run/{runId}/flee")
    public Result<DungeonBattle> flee(
            @PathVariable Long runId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = tokenStore.resolveUserId(authorization);
        if (userId == null) {
            return Result.fail(401, "登录已失效，请重新登录");
        }
        try {
            return Result.ok(dungeonService.flee(userId, runId));
        } catch (IllegalStateException e) {
            return Result.fail(400, e.getMessage());
        }
    }
}
