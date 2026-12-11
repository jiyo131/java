package com.fenglin.springboottest.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fenglin.springboottest.common.RealmLadder;
import com.fenglin.springboottest.controller.dto.ProfileVo;
import com.fenglin.springboottest.controller.dto.TaskCard;
import com.fenglin.springboottest.controller.dto.TaskOverview;
import com.fenglin.springboottest.entity.User;
import com.fenglin.springboottest.entity.UserCultivation;
import com.fenglin.springboottest.entity.UserEmotion;
import com.fenglin.springboottest.mapper.UserCultivationMapper;
import com.fenglin.springboottest.mapper.UserEmotionMapper;
import com.fenglin.springboottest.mapper.UserMapper;
import com.fenglin.springboottest.service.ProfileService;
import com.fenglin.springboottest.service.TaskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 「我的主页」实现。
 *
 * 境界体系（2026-11-16 起）：两条境界线改由「累计修为」驱动（star_user_cultivation.total_cultivation，
 * 只增不减，见 RealmLadder），与情绪值（商店货币）彻底分离，兑换消费不再掉境界：
 *  - 修为来源：每日打坐 + 服用丹药/参悟功法（CultivationService）
 *  - 修士境界：练气期 → 筑基期 → 金丹期 → 元婴期 → 化神期
 *  - 妖族境界：幼妖期 → 妖卒期 → 妖将期 → 妖王期 → 妖皇期
 * 用户可择一为主修阵营（star_user_emotion.camp），主页默认高亮该境界线。
 *
 * 接取情况：复用 TaskService.overview 的任务卡状态（accepted / completed）。
 */
@Service
public class ProfileServiceImpl implements ProfileService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static final int CAMP_CULTIVATOR = 1;
    public static final int CAMP_DEMON = 2;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private UserEmotionMapper emotionMapper;

    @Autowired
    private UserCultivationMapper cultivationMapper;

    @Autowired
    private TaskService taskService;

    @Override
    public ProfileVo profile(Long userId) {
        User user = userId == null ? null : userMapper.selectById(userId);
        if (user == null) {
            throw new IllegalStateException("账号不存在或已失效");
        }

        TaskOverview ov = taskService.overview(userId);
        UserEmotion emotion = emotionMapper.selectOne(Wrappers.lambdaQuery(UserEmotion.class)
                .eq(UserEmotion::getUserId, userId)
                .last("LIMIT 1"));
        UserCultivation cult = cultivationMapper.selectById(userId);
        int cultivation = cult == null ? 0 : nvl(cult.getTotalCultivation());
        int camp = emotion == null || emotion.getCamp() == null ? CAMP_CULTIVATOR
                : (emotion.getCamp() == CAMP_DEMON ? CAMP_DEMON : CAMP_CULTIVATOR);

        ProfileVo vo = new ProfileVo();
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname() == null || user.getNickname().isEmpty()
                ? user.getUsername() : user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setCamp(camp);
        vo.setCampText(camp == CAMP_DEMON ? "妖族" : "修士");
        vo.setEmotion(ov.getEmotion());
        vo.setCultivation(cultivation);
        vo.setTotalGain(ov.getTotalGain());
        vo.setCompletedCount(ov.getCompletedCount());

        vo.setCultivatorRealms(RealmLadder.build(RealmLadder.CULTIVATOR_TITLES, cultivation));
        vo.setDemonRealms(RealmLadder.build(RealmLadder.DEMON_TITLES, cultivation));

        List<TaskCard> accepted = new ArrayList<>();
        List<TaskCard> completed = new ArrayList<>();
        if (ov.getTasks() != null) {
            for (TaskCard card : ov.getTasks()) {
                if ("accepted".equals(card.getState())) {
                    accepted.add(card);
                } else if ("completed".equals(card.getState())) {
                    completed.add(card);
                }
            }
        }
        vo.setAcceptedTasks(accepted);
        vo.setCompletedTasks(completed);
        vo.setAcceptedCount(accepted.size());
        vo.setServerTime(LocalDateTime.now().format(TIME_FMT));
        return vo;
    }

    @Override
    public ProfileVo setCamp(Long userId, Integer camp) {
        if (camp == null || (camp != CAMP_CULTIVATOR && camp != CAMP_DEMON)) {
            throw new IllegalStateException("阵营只能是 修士 或 妖族");
        }
        UserEmotion emotion = emotionMapper.selectById(userId);
        if (emotion == null) {
            emotion = new UserEmotion();
            emotion.setUserId(userId);
            emotion.setEmotion(0);
            emotion.setTotalGain(0);
            emotion.setCompletedCount(0);
            emotion.setCamp(camp);
            emotion.setUpdatedAt(LocalDateTime.now());
            emotionMapper.insert(emotion);
        } else {
            emotion.setCamp(camp);
            emotion.setUpdatedAt(LocalDateTime.now());
            emotionMapper.updateById(emotion);
        }
        return profile(userId);
    }

    @Override
    public ProfileVo setAvatar(Long userId, String avatar) {
        User user = userId == null ? null : userMapper.selectById(userId);
        if (user == null) {
            throw new IllegalStateException("账号不存在或已失效");
        }
        // 头像允许：null（清空回退文字）/ 预设路径 /avatars/xxx.jpg / 本地上传 data:image/...;base64
        String normalized = normalizeAvatar(avatar);
        // 注意：MyBatis-Plus updateById 默认跳过 null 字段，清空头像时用 UpdateWrapper 显式 set null
        userMapper.update(null, Wrappers.<User>lambdaUpdate()
                .eq(User::getId, userId)
                .set(User::getAvatar, normalized));
        return profile(userId);
    }

    /**
     * 头像值校验与规整：
     * - null / 空串 / "null" → 返回 null（清空，前端回退昵称首字）
     * - 预设图：仅允许 /avatars/ 开头且不含路径穿越，形如 /avatars/tushan-honghong.jpg
     * - 上传图：仅允许 data:image/png|jpeg|jpg|gif|webp;base64, 开头且长度受限
     * - 其余拒绝
     */
    private static String normalizeAvatar(String avatar) {
        if (avatar == null) return null;
        String v = avatar.trim();
        if (v.isEmpty() || "null".equalsIgnoreCase(v)) return null;
        if (v.startsWith("/avatars/") && !v.contains("..") && !v.contains("\\")
                && v.length() <= 255 && v.matches("/avatars/[A-Za-z0-9_\\-.]+\\.(jpg|jpeg|png|gif|webp)")) {
            return v;
        }
        if (v.startsWith("data:image/") && v.contains(";base64,")
                && v.matches("data:image/(png|jpeg|jpg|gif|webp);base64,[A-Za-z0-9+/=]+")
                && v.length() <= MAX_AVATAR_DATA_LEN) {
            return v;
        }
        throw new IllegalStateException("头像格式不正确，请选择预设头像或上传图片");
    }

    /** base64 头像最大长度（约 120KB 二进制），防止超大 payload 撑爆数据库 */
    private static final int MAX_AVATAR_DATA_LEN = 160_000;

    /* ================= 内部辅助 ================= */

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }
}
