package com.fenglin.springboottest.service.impl;

import com.fenglin.springboottest.controller.dto.DungeonBattle;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DungeonServiceImplTest {

    @Mock
    private DungeonMapper dungeonMapper;
    @Mock
    private DungeonRunMapper runMapper;
    @Mock
    private UserCultivationMapper cultivationMapper;
    @Mock
    private UserEmotionMapper emotionMapper;
    @Mock
    private ShopRecordMapper shopRecordMapper;
    @Mock
    private ShopItemMapper shopItemMapper;

    @InjectMocks
    private DungeonServiceImpl service;

    @BeforeEach
    void stubConditionalUpdate() {
        org.mockito.Mockito.lenient().when(runMapper.update(any(), any())).thenReturn(1);
    }

    @Test
    void useFabaoDealsDamageAndConsumesRecord() {
        DungeonRun run = activeRun();
        Dungeon dungeon = dungeon(500, 20);
        ShopRecord record = record(31L, 9L, 7L, ShopRecord.STATUS_UNUSED);
        ShopItem item = item(7L, ShopItem.CAT_FABAO, 320, 0);
        item.setName("灭妖神火符");
        when(runMapper.selectById(11L)).thenReturn(run);
        when(dungeonMapper.selectById(2L)).thenReturn(dungeon);
        when(shopRecordMapper.selectById(31L)).thenReturn(record);
        when(shopRecordMapper.consumeOnce(9L, 31L)).thenReturn(1);
        when(shopItemMapper.selectById(7L)).thenReturn(item);
        when(shopRecordMapper.selectList(any())).thenReturn(List.of());
        when(cultivationMapper.selectById(9L)).thenReturn(cultivation(100));
        when(emotionMapper.selectById(9L)).thenReturn(wallet());

        DungeonBattle battle = service.useItem(9L, 11L, 31L);

        assertEquals(460, battle.getBossHp());
        assertEquals(1, battle.getRoundNo());
        assertTrue(battle.getLogs().stream().anyMatch(line -> line.contains("灭妖神火符")));
        verify(shopRecordMapper).consumeOnce(9L, 31L);
        verify(runMapper).update(any(), any());
        verify(runMapper).lockPlayer(9L);
    }

    @Test
    void useDanyaoHealsAndStillAllowsBossCounterAttack() {
        DungeonRun run = activeRun();
        run.setPlayerHp(40);
        Dungeon dungeon = dungeon(500, 20);
        ShopRecord record = record(32L, 9L, 8L, ShopRecord.STATUS_UNUSED);
        ShopItem item = item(8L, ShopItem.CAT_DANYAO, 400, 80);
        when(runMapper.selectById(11L)).thenReturn(run);
        when(dungeonMapper.selectById(2L)).thenReturn(dungeon);
        when(shopRecordMapper.selectById(32L)).thenReturn(record);
        when(shopRecordMapper.consumeOnce(9L, 32L)).thenReturn(1);
        when(shopItemMapper.selectById(8L)).thenReturn(item);
        when(shopRecordMapper.selectList(any())).thenReturn(List.of());
        when(cultivationMapper.selectById(9L)).thenReturn(cultivation(100));
        when(emotionMapper.selectById(9L)).thenReturn(wallet());

        DungeonBattle battle = service.useItem(9L, 11L, 32L);

        assertTrue(battle.getPlayerHp() > 40);
        assertTrue(battle.getPlayerHp() < 110);
        assertTrue(battle.getTakenDamage() > 0);
        verify(shopRecordMapper).consumeOnce(9L, 32L);
    }

    @Test
    void useGongfaAddsAttackBonusForCurrentRun() {
        DungeonRun run = activeRun();
        Dungeon dungeon = dungeon(500, 20);
        ShopRecord record = record(33L, 9L, 12L, ShopRecord.STATUS_UNUSED);
        ShopItem item = item(12L, ShopItem.CAT_GONGFA, 480, 80);
        when(runMapper.selectById(11L)).thenReturn(run);
        when(dungeonMapper.selectById(2L)).thenReturn(dungeon);
        when(shopRecordMapper.selectById(33L)).thenReturn(record);
        when(shopRecordMapper.consumeOnce(9L, 33L)).thenReturn(1);
        when(shopItemMapper.selectById(12L)).thenReturn(item);
        when(shopRecordMapper.selectList(any())).thenReturn(List.of());
        when(cultivationMapper.selectById(9L)).thenReturn(cultivation(100));
        when(emotionMapper.selectById(9L)).thenReturn(wallet());

        DungeonBattle battle = service.useItem(9L, 11L, 33L);

        assertEquals(16, run.getAttackBonus());
        assertEquals(46, battle.getPlayerAtk());
        verify(shopRecordMapper).consumeOnce(9L, 33L);
    }

    @Test
    void cannotUseAlreadyConsumedItem() {
        ShopRecord record = record(31L, 9L, 7L, ShopRecord.STATUS_USED);
        when(runMapper.selectById(11L)).thenReturn(activeRun());
        when(dungeonMapper.selectById(2L)).thenReturn(dungeon(500, 20));
        when(shopRecordMapper.selectById(31L)).thenReturn(record);

        assertThrows(IllegalStateException.class, () -> service.useItem(9L, 11L, 31L));

        verify(shopRecordMapper, never()).consumeOnce(any(), any());
    }

    @Test
    void cannotUseRecordOwnedByAnotherUser() {
        ShopRecord record = record(31L, 8L, 7L, ShopRecord.STATUS_UNUSED);
        when(runMapper.selectById(11L)).thenReturn(activeRun());
        when(dungeonMapper.selectById(2L)).thenReturn(dungeon(500, 20));
        when(shopRecordMapper.selectById(31L)).thenReturn(record);

        assertThrows(IllegalStateException.class, () -> service.useItem(9L, 11L, 31L));

        verify(shopRecordMapper, never()).consumeOnce(any(), any());
    }

    @Test
    void crossingHalfHpTriggersEnrageAndSkipsCounterAttack() {
        DungeonRun run = activeRun();
        run.setBossHp(370);
        Dungeon dungeon = dungeon(500, 20);
        ShopRecord record = record(34L, 9L, 12L, ShopRecord.STATUS_UNUSED);
        ShopItem item = item(12L, ShopItem.CAT_GONGFA, 480, 750);
        when(runMapper.selectById(11L)).thenReturn(run);
        when(dungeonMapper.selectById(2L)).thenReturn(dungeon);
        when(shopRecordMapper.selectById(34L)).thenReturn(record);
        when(shopRecordMapper.consumeOnce(9L, 34L)).thenReturn(1);
        when(shopItemMapper.selectById(12L)).thenReturn(item);
        when(shopRecordMapper.selectList(any())).thenReturn(List.of());
        when(cultivationMapper.selectById(9L)).thenReturn(cultivation(100));
        when(emotionMapper.selectById(9L)).thenReturn(wallet());

        DungeonBattle battle = service.useItem(9L, 11L, 34L);

        assertEquals(2, battle.getBossPhase());
        assertEquals("半血狂怒", battle.getBossPhaseText());
        assertEquals(0, battle.getTakenDamage());
        assertTrue(battle.getBossHp() > 0 && battle.getBossHp() <= 250);
        assertTrue(battle.getLogs().stream().anyMatch(line -> line.contains("本轮首领无法反击")));
    }

    @Test
    void staleRoundUpdateIsRejectedWithoutGrantingRewards() {
        DungeonRun run = activeRun();
        run.setBossHp(1);
        Dungeon dungeon = dungeon(500, 20);
        when(runMapper.selectById(11L)).thenReturn(run);
        when(dungeonMapper.selectById(2L)).thenReturn(dungeon);
        when(cultivationMapper.selectById(9L)).thenReturn(cultivation(100));
        when(runMapper.update(any(), any())).thenReturn(0);

        assertThrows(IllegalStateException.class, () -> service.act(9L, 11L, "attack"));

        verify(emotionMapper, never()).updateById(any(UserEmotion.class));
        verify(cultivationMapper, never()).updateById(any(UserCultivation.class));
    }

    @Test
    void activeBattleRestoresLatestFight() {
        DungeonRun run = activeRun();
        run.setBossHp(200);
        when(runMapper.selectList(any())).thenReturn(List.of(run));
        Dungeon dungeon = dungeon(500, 20);
        dungeon.setStatus(1);
        when(dungeonMapper.selectById(2L)).thenReturn(dungeon);
        when(cultivationMapper.selectById(9L)).thenReturn(cultivation(100));
        when(emotionMapper.selectById(9L)).thenReturn(wallet());

        DungeonBattle battle = service.activeBattle(9L);

        assertEquals(11L, battle.getRunId());
        assertEquals(2, battle.getBossPhase());
        assertTrue(battle.getLogs().stream().anyMatch(line -> line.contains("已恢复")));
    }

    private static DungeonRun activeRun() {
        DungeonRun run = new DungeonRun();
        run.setId(11L);
        run.setUserId(9L);
        run.setDungeonId(2L);
        run.setPlayerHp(110);
        run.setPlayerMaxHp(110);
        run.setBossHp(500);
        run.setBossMaxHp(500);
        run.setRoundNo(0);
        run.setAttackBonus(0);
        run.setStatus(DungeonRun.STATUS_FIGHTING);
        run.setDamageDealt(0);
        run.setDamageTaken(0);
        run.setCreatedAt(LocalDateTime.now());
        return run;
    }

    private static Dungeon dungeon(int hp, int atk) {
        Dungeon dungeon = new Dungeon();
        dungeon.setId(2L);
        dungeon.setName("测试秘境");
        dungeon.setBossName("测试首领");
        dungeon.setBossHp(hp);
        dungeon.setBossAtk(atk);
        dungeon.setRewardEmotion(10);
        dungeon.setRewardCultivation(5);
        return dungeon;
    }

    private static ShopRecord record(Long id, Long userId, Long itemId, int used) {
        ShopRecord record = new ShopRecord();
        record.setId(id);
        record.setUserId(userId);
        record.setItemId(itemId);
        record.setUsed(used);
        record.setCreatedAt(LocalDateTime.now());
        return record;
    }

    private static ShopItem item(Long id, String category, int price, int expGain) {
        ShopItem item = new ShopItem();
        item.setId(id);
        item.setCategory(category);
        item.setName("测试物品");
        item.setPrice(price);
        item.setExpGain(expGain);
        return item;
    }

    private static UserCultivation cultivation(int total) {
        UserCultivation cultivation = new UserCultivation();
        cultivation.setUserId(9L);
        cultivation.setTotalCultivation(total);
        cultivation.setMeditateCount(0);
        return cultivation;
    }

    private static UserEmotion wallet() {
        UserEmotion wallet = new UserEmotion();
        wallet.setUserId(9L);
        wallet.setEmotion(100);
        wallet.setTotalGain(100);
        wallet.setCompletedCount(0);
        return wallet;
    }
}
