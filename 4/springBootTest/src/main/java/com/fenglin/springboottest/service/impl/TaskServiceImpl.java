package com.fenglin.springboottest.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fenglin.springboottest.controller.dto.TaskAction;
import com.fenglin.springboottest.controller.dto.TaskCard;
import com.fenglin.springboottest.controller.dto.TaskLeaderboard;
import com.fenglin.springboottest.controller.dto.TaskOverview;
import com.fenglin.springboottest.entity.RedLineTask;
import com.fenglin.springboottest.entity.TaskRecord;
import com.fenglin.springboottest.entity.User;
import com.fenglin.springboottest.entity.UserEmotion;
import com.fenglin.springboottest.mapper.RedLineTaskMapper;
import com.fenglin.springboottest.mapper.TaskRecordMapper;
import com.fenglin.springboottest.mapper.UserEmotionMapper;
import com.fenglin.springboottest.mapper.UserMapper;
import com.fenglin.springboottest.service.TaskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 红线仙任务实现。
 *
 * 数据约定：
 *  - star_redline_task   告示板任务（status=1 才展示）
 *  - star_task_record    接取记录，唯一键 (user_id, task_id)：1 进行中 / 2 已圆满
 *  - star_user_emotion   情绪值，只在「完成委托」时累加
 * 「取消接取」删除记录，因此同一委托可以反复接取 / 取消，直到完成为止。
 */
@Service
public class TaskServiceImpl extends ServiceImpl<RedLineTaskMapper, RedLineTask> implements TaskService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** 情绪值阶位阈值（升序），与前端展示保持一致 */
    private static final int[] LEVEL_FLOORS = {0, 60, 180, 360, 600};
    private static final String[] LEVEL_TITLES = {"初见红线", "心有灵犀", "红线牵引", "三世情缘", "苦情之证"};
    private static final String[] DIFFICULTY_TEXT = {"轻缘", "深缘", "宿缘"};

    /* ================= 随机文案池（接取 / 取消 / 圆满 / 点评 / 答谢） ================= */

    /** 接取台词：红线仙认下委托时的随机开场，%s 为任务标题 */
    private static final String[] ACCEPT_QUOTES = {
            "红线一出，谁与争锋——「%s」归你了，莫负这条线",
            "指尖红线轻轻一绕，「%s」已挂在你名下",
            "苦情树下又添一桩心事：「%s」，接好了",
            "此缘已入你袖中：「%s」，记得按时辰去办",
            "红线仙点头应允：「%s」，就等你去牵线了",
            "涂山规矩：接了缘就得圆。「%s」，去吧",
            "月老簿上落了一笔——「%s」，接取成功",
            "「%s」与你有缘，红线已系上你的手腕",
            "苦情树微微一亮：「%s」，这桩委托认下你了",
            "红线轻颤，缘起了——「%s」就交由你办"
    };

    /** 取消台词：%s 为任务标题 */
    private static final String[] CANCEL_QUOTES = {
            "红线松开，缘暂且作罢——「%s」已挂回苦情树",
            "罢了罢了，此缘未到时。「%s」重新挂出告示",
            "红线收回袖中，「%s」还在告示板上等人来牵",
            "苦情树轻轻叹了口气——「%s」已归还告示板",
            "缘起缘灭皆有定时，这次且放过「%s」这条线",
            "「%s」已摘下，待你思量好了再来挂走"
    };

    /** 圆满结案语：%s 为任务标题，%d 为情绪值 */
    private static final String[] COMPLETE_QUOTES = {
            "红线归位，「%s」圆满收线，情绪值 +%d",
            "苦情树为你们落了一阵花瓣——「%s」圆满，+%d",
            "月老簿朱笔一勾：「%s」，此缘已了，+%d",
            "这段缘分在你手里开出了花——「%s」圆满，+%d",
            "涂山上下都传开了：「%s」被你办得漂漂亮亮，+%d",
            "红线仙难得夸了句「不错」——「%s」圆满，+%d",
            "又一桩心事落定：「%s」，情绪值 +%d 入账",
            "缘满，线收。「%s」记入你的圆满簿，+%d"
    };

    /** 红线仙点评 · 轻缘（难度 1） */
    private static final String[] REMARKS_LIGHT = {
            "小事一桩，却也是缘分的开头。",
            "轻缘如羽，落在谁肩上，谁便多一分暖。",
            "这点小事办得妥帖，看来天生是牵线的料。",
            "初入门的缘分，重在心意——你已有了。",
            "小缘虽小，收线的手法却一点不糙。",
            "万事开头难，你这份开头开得漂亮。"
    };

    /** 红线仙点评 · 深缘（难度 2） */
    private static final String[] REMARKS_DEEP = {
            "深缘最难缠，你却理得丝丝顺滑。",
            "这条线在你手里，比在我手里还听话。",
            "人间情事千回百转，你竟三两下就理清了。",
            "深缘如结，你这解结的手法，颇有涂山老手的风范。",
            "此缘牵得稳、收得净，攒下的情绪值做不得假。",
            "红线在你指尖绕了三绕，绕出个圆满。"
    };

    /** 红线仙点评 · 宿缘（难度 3） */
    private static final String[] REMARKS_FATE = {
            "宿缘三生牵，你竟也敢接——还办成了。",
            "三生石上刻下的结，被你一双手解开了。",
            "此等宿缘，涂山千年也遇不上几桩，你圆满了它。",
            "宿缘最磨人，你的耐性倒是比红线还韧。",
            "连宿缘都能收线，来日必成牵线大家。",
            "苦情树记下了这一笔：宿缘，圆满。"
    };

    /** 委托方答谢语 */
    private static final String[] CLIENT_THANKS = {
            "委托方隔空行礼：「多谢红线仙成全！」",
            "委托方喜极而泣：「这条红线，值了！」",
            "委托方托苦情树捎来谢意：「愿君情绪值节节高。」",
            "委托方留下话来：「改日定当登门再谢。」",
            "委托方笑言：「下回有缘，还点你的名。」",
            "委托方奉上心意一缕，化作情绪值入了你的囊中。",
            "委托方拱手：「涂山红线仙，名不虚传。」",
            "委托方轻声道谢：「这一世，总算圆满了。」"
    };

    @Autowired
    private TaskRecordMapper recordMapper;

    @Autowired
    private UserEmotionMapper emotionMapper;

    @Autowired
    private UserMapper userMapper;

    @Override
    public TaskOverview overview(Long userId) {
        List<RedLineTask> tasks = lambdaQuery()
                .eq(RedLineTask::getStatus, 1)
                .orderByAsc(RedLineTask::getSortNo)
                .orderByAsc(RedLineTask::getId)
                .list();

        Map<Long, TaskRecord> records = recordsOf(userId);
        UserEmotion emotion = loadEmotion(userId);

        List<TaskCard> cards = new ArrayList<>(tasks.size());
        int available = 0;
        int accepted = 0;
        int totalReward = 0;
        for (RedLineTask task : tasks) {
            TaskRecord record = records.get(task.getId());
            TaskCard card = toCard(task, record);
            if ("available".equals(card.getState())) {
                available++;
            } else if ("accepted".equals(card.getState())) {
                accepted++;
            }
            totalReward += task.getReward() == null ? 0 : task.getReward();
            cards.add(card);
        }

        TaskOverview vo = new TaskOverview();
        vo.setEmotion(nvl(emotion.getEmotion()));
        vo.setTotalGain(nvl(emotion.getTotalGain()));
        vo.setCompletedCount(nvl(emotion.getCompletedCount()));
        vo.setAcceptedCount(accepted);
        vo.setAvailableCount(available);
        vo.setTotalTasks(cards.size());
        vo.setTotalReward(totalReward);
        vo.setTasks(cards);
        vo.setServerTime(LocalDateTime.now().format(TIME_FMT));
        applyLevel(vo, vo.getEmotion());
        return vo;
    }

    @Override
    public TaskLeaderboard leaderboard(Long userId) {
        // 按用户聚合「已圆满」记录数；取消接取记录已物理删除，不会被误统计。
        List<Map<String, Object>> agg = recordMapper.selectMaps(Wrappers.<TaskRecord>query()
                .select("user_id", "COUNT(*) AS cnt")
                .eq("status", TaskRecord.STATUS_COMPLETED)
                .groupBy("user_id"));

        Map<Long, Integer> counts = new HashMap<>();
        for (Map<String, Object> row : agg) {
            Object uid = row.get("user_id");
            Object cnt = row.get("cnt");
            if (uid == null || cnt == null) {
                continue;
            }
            counts.put(Long.valueOf(uid.toString()), Integer.valueOf(cnt.toString()));
        }

        // 正常用户（含停用过滤）+ 情绪值，拼出完整排行
        Map<Long, User> users = new HashMap<>();
        for (User user : userMapper.selectList(Wrappers.lambdaQuery(User.class)
                .eq(User::getStatus, 1))) {
            users.put(user.getId(), user);
        }
        Map<Long, UserEmotion> emotions = new HashMap<>();
        for (UserEmotion emo : emotionMapper.selectList(null)) {
            emotions.put(emo.getUserId(), emo);
        }

        List<TaskLeaderboard.RankRow> all = new ArrayList<>();
        for (Map.Entry<Long, Integer> e : counts.entrySet()) {
            User user = users.get(e.getKey());
            if (user == null || e.getValue() <= 0) {
                continue; // 已删除 / 停用用户不上榜
            }
            UserEmotion emo = emotions.get(e.getKey());
            TaskLeaderboard.RankRow row = new TaskLeaderboard.RankRow();
            row.setUserId(e.getKey());
            row.setNickname(user.getNickname() == null || user.getNickname().isEmpty()
                    ? user.getUsername() : user.getNickname());
            row.setAvatar(user.getAvatar());
            row.setCompletedCount(e.getValue());
            row.setEmotion(emo == null ? 0 : nvl(emo.getEmotion()));
            row.setLevelTitle(LEVEL_TITLES[levelIndexOf(row.getEmotion())]);
            all.add(row);
        }
        // 完成数多者优先；同数比累计情绪值；再比注册先后
        all.sort(Comparator
                .comparing((TaskLeaderboard.RankRow r) -> r.getCompletedCount()).reversed()
                .thenComparing(Comparator.comparing((TaskLeaderboard.RankRow r) -> r.getEmotion()).reversed())
                .thenComparing(r -> r.getUserId()));

        TaskLeaderboard vo = new TaskLeaderboard();
        int rank = 0;
        for (TaskLeaderboard.RankRow row : all) {
            row.setRank(++rank);
            row.setMe(userId != null && userId.equals(row.getUserId()));
        }
        int limit = Math.min(10, all.size());
        vo.setRows(new ArrayList<>(all.subList(0, limit)));
        vo.setPlayerCount(all.size());
        if (userId != null) {
            for (TaskLeaderboard.RankRow row : all) {
                if (userId.equals(row.getUserId())) {
                    vo.setMyRank(row.getRank());
                    break;
                }
            }
            vo.setMyCompletedCount(counts.getOrDefault(userId, 0));
        }
        vo.setServerTime(LocalDateTime.now().format(TIME_FMT));
        return vo;
    }

    @Override
    public synchronized TaskAction accept(Long userId, Long taskId) {
        RedLineTask task = requireTask(taskId);
        TaskRecord record = findRecord(userId, taskId);
        if (record != null) {
            if (TaskRecord.STATUS_COMPLETED == nvl(record.getStatus())) {
                throw new IllegalStateException("这份委托已圆满，不必再接");
            }
            throw new IllegalStateException("已接下这份委托，先去完成它吧");
        }

        TaskRecord created = new TaskRecord();
        created.setUserId(userId);
        created.setTaskId(task.getId());
        created.setStatus(TaskRecord.STATUS_ACCEPTED);
        created.setAcceptedAt(LocalDateTime.now());
        try {
            recordMapper.insert(created);
        } catch (DuplicateKeyException e) {
            // 并发下唯一键兜底：说明另一请求已经接下
            throw new IllegalStateException("已接下这份委托，先去完成它吧");
        }

        return buildAction(userId, task, 0,
                String.format(pick(ACCEPT_QUOTES), task.getTitle()));
    }

    @Override
    public synchronized TaskAction cancel(Long userId, Long taskId) {
        RedLineTask task = requireTask(taskId);
        TaskRecord record = findRecord(userId, taskId);
        if (record == null) {
            throw new IllegalStateException("尚未接取这份委托，无需取消");
        }
        if (TaskRecord.STATUS_COMPLETED == nvl(record.getStatus())) {
            throw new IllegalStateException("已圆满的委托不可取消");
        }
        recordMapper.deleteById(record.getId());
        return buildAction(userId, task, 0,
                String.format(pick(CANCEL_QUOTES), task.getTitle()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public synchronized TaskAction complete(Long userId, Long taskId) {
        RedLineTask task = requireTask(taskId);
        TaskRecord record = findRecord(userId, taskId);
        if (record == null) {
            throw new IllegalStateException("尚未接取这份委托，先接下再来完成");
        }
        if (TaskRecord.STATUS_COMPLETED == nvl(record.getStatus())) {
            throw new IllegalStateException("这份委托已经圆满了");
        }

        LocalDateTime now = LocalDateTime.now();
        record.setStatus(TaskRecord.STATUS_COMPLETED);
        record.setCompletedAt(now);
        recordMapper.updateById(record);

        int reward = task.getReward() == null ? 0 : task.getReward();
        UserEmotion emotion = emotionMapper.selectById(userId);
        int beforeLevel = levelIndexOf(emotion == null ? 0 : nvl(emotion.getEmotion()));
        if (emotion == null) {
            emotion = new UserEmotion();
            emotion.setUserId(userId);
            emotion.setEmotion(reward);
            emotion.setTotalGain(reward);
            emotion.setCompletedCount(1);
            emotion.setUpdatedAt(now);
            emotionMapper.insert(emotion);
        } else {
            emotion.setEmotion(nvl(emotion.getEmotion()) + reward);
            emotion.setTotalGain(nvl(emotion.getTotalGain()) + reward);
            emotion.setCompletedCount(nvl(emotion.getCompletedCount()) + 1);
            emotion.setUpdatedAt(now);
            emotionMapper.updateById(emotion);
        }

        TaskAction action = buildAction(userId, task, reward,
                String.format(pick(COMPLETE_QUOTES), task.getTitle(), reward));
        // 结算前后对比阶位，告诉前端是否需要播放「升阶」提示
        int afterLevel = levelIndexOf(nvl(action.getOverview().getEmotion()));
        action.setLevelUp(afterLevel > beforeLevel);
        action.setLevelTitle(action.getOverview().getLevelTitle());
        // 附上按难度分档的红线仙点评与委托方答谢，前端据此弹出「结缘文书」
        action.setRemark(pick(remarkPool(nvl(task.getDifficulty()))));
        action.setClientWord(pick(CLIENT_THANKS));
        return action;
    }

    /* ================= 内部辅助 ================= */

    private RedLineTask requireTask(Long taskId) {
        RedLineTask task = taskId == null ? null : getById(taskId);
        if (task == null || nvl(task.getStatus()) != 1) {
            throw new IllegalStateException("委托已下架或不存在");
        }
        return task;
    }

    private TaskRecord findRecord(Long userId, Long taskId) {
        return recordMapper.selectOne(Wrappers.lambdaQuery(TaskRecord.class)
                .eq(TaskRecord::getUserId, userId)
                .eq(TaskRecord::getTaskId, taskId)
                .last("LIMIT 1"));
    }

    private Map<Long, TaskRecord> recordsOf(Long userId) {
        if (userId == null) {
            return Collections.emptyMap();
        }
        List<TaskRecord> list = recordMapper.selectList(Wrappers.lambdaQuery(TaskRecord.class)
                .eq(TaskRecord::getUserId, userId));
        Map<Long, TaskRecord> map = new HashMap<>(list.size() * 2);
        for (TaskRecord record : list) {
            map.put(record.getTaskId(), record);
        }
        return map;
    }

    private UserEmotion loadEmotion(Long userId) {
        UserEmotion emotion = userId == null ? null : emotionMapper.selectById(userId);
        if (emotion == null) {
            emotion = new UserEmotion();
            emotion.setUserId(userId);
            emotion.setEmotion(0);
            emotion.setTotalGain(0);
            emotion.setCompletedCount(0);
        }
        return emotion;
    }

    private TaskAction buildAction(Long userId, RedLineTask task, int gained, String message) {
        TaskAction action = new TaskAction();
        action.setTask(toCard(task, findRecord(userId, task.getId())));
        action.setOverview(overview(userId));
        action.setGained(gained);
        action.setMessage(message);
        return action;
    }

    private TaskCard toCard(RedLineTask task, TaskRecord record) {
        TaskCard card = new TaskCard();
        card.setId(task.getId());
        card.setCode(task.getCode());
        card.setTitle(task.getTitle());
        card.setSubtitle(task.getSubtitle());
        card.setDescription(task.getDescription());
        card.setClient(task.getClient());
        card.setGlyph(task.getGlyph() == null || task.getGlyph().isEmpty() ? "🧵" : task.getGlyph());
        card.setIcon(task.getIcon());
        card.setColor(task.getColor() == null || task.getColor().isEmpty() ? "#ff9eb5" : task.getColor());
        card.setDifficulty(nvl(task.getDifficulty()));
        card.setDifficultyText(difficultyText(nvl(task.getDifficulty())));
        card.setReward(nvl(task.getReward()));
        card.setDuration(task.getDuration());
        card.setScene(task.getScene());
        card.setTags(splitTags(task.getTags()));

        if (record == null) {
            card.setState("available");
        } else if (TaskRecord.STATUS_COMPLETED == nvl(record.getStatus())) {
            card.setState("completed");
        } else {
            card.setState("accepted");
        }
        card.setAcceptedAt(format(record == null ? null : record.getAcceptedAt()));
        card.setCompletedAt(format(record == null ? null : record.getCompletedAt()));
        return card;
    }

    private void applyLevel(TaskOverview vo, int emotion) {
        int index = levelIndexOf(emotion);
        int floor = LEVEL_FLOORS[index];
        Integer next = index + 1 < LEVEL_FLOORS.length ? LEVEL_FLOORS[index + 1] : null;

        vo.setLevelIndex(index + 1);
        vo.setLevelTitle(LEVEL_TITLES[index]);
        vo.setLevelFloor(floor);
        if (next == null) {
            vo.setNextThreshold(null);
            vo.setNextLevelTitle(null);
            vo.setRemaining(0);
            vo.setProgress(100);
        } else {
            vo.setNextThreshold(next);
            vo.setNextLevelTitle(LEVEL_TITLES[index + 1]);
            vo.setRemaining(Math.max(0, next - emotion));
            int span = next - floor;
            int pct = span <= 0 ? 100 : (int) Math.round((emotion - floor) * 100.0 / span);
            vo.setProgress(Math.max(0, Math.min(100, pct)));
        }
    }

    /** 情绪值对应的阶位下标（0 起），阈值见 LEVEL_FLOORS */
    private static int levelIndexOf(int emotion) {
        int index = 0;
        for (int i = 0; i < LEVEL_FLOORS.length; i++) {
            if (emotion >= LEVEL_FLOORS[i]) {
                index = i;
            }
        }
        return index;
    }

    private static String difficultyText(int difficulty) {
        int idx = Math.max(1, Math.min(3, difficulty)) - 1;
        return DIFFICULTY_TEXT[idx];
    }

    /** 从文案池随机挑一条 */
    private static String pick(String[] pool) {
        return pool[java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.length)];
    }

    /** 按任务难度取对应档位的点评池：1 轻缘 / 2 深缘 / 3 宿缘 */
    private static String[] remarkPool(int difficulty) {
        switch (Math.max(1, Math.min(3, difficulty))) {
            case 3: return REMARKS_FATE;
            case 2: return REMARKS_DEEP;
            default: return REMARKS_LIGHT;
        }
    }

    private static List<String> splitTags(String tags) {
        if (tags == null || tags.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<String> list = new ArrayList<>();
        Arrays.stream(tags.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .forEach(list::add);
        return list;
    }

    private static String format(LocalDateTime time) {
        return time == null ? null : time.format(TIME_FMT);
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }
}
