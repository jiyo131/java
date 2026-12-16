<template>
  <!-- ===== 涂山秘境 · 副本对战：独立页面（导航入口在「拍卖行」之后） ===== -->
  <TopNav
    :navs="navs"
    active-key="dungeon"
    :nickname="nickname"
    :is-admin="isAdmin"
    @select="onNav"
    @home="goHome"
    @admin="goAdmin"
    @logout="goLogout"
  />

  <main class="home-shell tasks-shell">
    <div class="tasks-page">
      <nav class="tasks-crumb" aria-label="当前位置">
        <button class="crumb-link" @click="goHome">涂山人物志</button>
        <span class="crumb-sep" aria-hidden="true">›</span>
        <span class="crumb-now" aria-current="page">
          <svg class="crumb-thread" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M12 3l8 5-8 5-8-5 8-5z"/><path d="M4 13l8 5 8-5"/>
          </svg>
          副本秘境
        </span>
        <span class="crumber"></span>
        <button class="crumb-back" @click="goHome">
          <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M15 18l-6-6 6-6"/>
          </svg>
          返回档案库
        </button>
      </nav>

      <!-- ===== 秘境招牌：战力 + 情绪钱袋 ===== -->
      <section class="shop-head dg-head">
        <div class="shop-intro">
          <span class="shop-sigil" aria-hidden="true">⚔</span>
          <div class="shop-intro-text">
            <p class="shop-en">TUSHAN · SECRET REALM</p>
            <h3>涂山秘境</h3>
            <p class="shop-sub">
              修为定战力<span class="dot">·</span>一回合定生死<span class="dot">·</span>首领每回合狂怒
              <span class="dot">·</span>通关得情绪值与修为
            </p>
          </div>
        </div>

        <div class="dg-power">
          <div class="dg-power-row">
            <span class="dg-power-label">{{ board.realmTitle || '练气期' }}</span>
            <b class="dg-power-value">{{ board.cultivation ?? 0 }}</b>
            <span class="dg-power-unit">累计修为</span>
          </div>
          <p class="dg-power-meta">
            <span>气血 {{ board.playerMaxHp ?? 0 }}</span>
            <span>攻击 {{ board.playerAtk ?? 0 }}</span>
            <span>今日剩余 {{ board.todayRemain ?? 0 }} 次</span>
          </p>
        </div>

        <div class="shop-purse" :class="{ bump: purseBump }">
          <p class="shop-purse-label">情绪钱袋</p>
          <p class="shop-purse-value"><b>{{ board.emotion ?? 0 }}</b><span>情绪值</span></p>
          <p class="shop-purse-meta">
            <span class="shop-purse-level">通关 {{ board.winCount ?? 0 }} 场</span>
            <span>挑战 {{ board.runCount ?? 0 }} 场</span>
          </p>
        </div>
      </section>

      <div v-if="activeRun" class="dg-resume">
        <span>你有一场「{{ activeRun.name }}」尚未结束，第 {{ Math.max(1, activeRun.roundNo + 1) }} 回合。</span>
        <button class="dg-enter" @click="resumeBattle">继续对战</button>
      </div>

      <!-- ===== 副本列表 ===== -->
      <p v-if="loading" class="shop-state">秘境正在开启…</p>
      <p v-else-if="loadError" class="shop-state is-err">
        {{ loadError }}
        <button class="shop-retry" @click="loadBoard">重试</button>
      </p>
      <p v-else-if="!dungeons.length" class="shop-state">眼下没有开放的秘境，改日再来。</p>

      <section v-else class="dg-grid">
        <article
          v-for="d in dungeons"
          :key="d.id"
          class="dg-card"
          :class="{ 'is-locked': !d.unlocked, 'is-empty': d.unlocked && !d.remainAttempts }"
          :style="{ '--dg-color': d.bossColor }"
        >
          <div class="dg-card-top">
            <span class="dg-boss-avatar">
              <img v-if="d.bossIcon" :src="d.bossIcon" :alt="d.bossName" loading="lazy" @error="$event.target.style.display = 'none'" />
              <template v-else>{{ d.bossGlyph || '👹' }}</template>
            </span>
            <div class="dg-card-title">
              <h4>{{ d.name }}</h4>
              <p class="dg-card-sub">{{ d.subtitle }}</p>
            </div>
            <em class="dg-badge" :class="{ 'is-lock': !d.unlocked, 'is-done': d.unlocked && !d.remainAttempts }">
              {{ !d.unlocked ? '未解锁' : (!d.remainAttempts ? '今日已尽' : '可挑战') }}
            </em>
          </div>

          <p class="dg-card-desc">{{ d.description }}</p>

          <div class="dg-card-boss">
            <span>首领 <b>{{ d.bossName }}</b></span>
            <span>气血 {{ d.bossHp }} · 攻击 {{ d.bossAtk }}</span>
          </div>

          <div class="dg-card-reward">
            <span class="dg-reward">情绪值 +{{ d.rewardEmotion }}</span>
            <span class="dg-reward is-cult">修为 +{{ d.rewardCultivation }}</span>
            <span v-if="d.clearCount" class="dg-clear">已通关 {{ d.clearCount }} 次</span>
          </div>

          <div class="dg-card-foot">
            <span class="dg-gate">
              {{ d.unlocked ? (d.remainAttempts + ' / ' + d.dailyLimit + ' 次可用') : d.lockHint }}
            </span>
            <button
              class="dg-enter"
              :disabled="!d.unlocked || !d.remainAttempts || startingId !== null"
              @click="onEnter(d)"
            >
              {{ startingId === d.id ? '踏入中…' : (!d.unlocked ? '修为不足' : (!d.remainAttempts ? '明日再来' : '踏入秘境')) }}
            </button>
          </div>
        </article>
      </section>

      <!-- ===== 战绩 ===== -->
      <section class="shop-card my-card-shop">
        <div class="my-camp-head">
          <h4 class="my-title">秘境战绩</h4>
          <span class="au-deal-hint">每场由服务端结算，撤退与阵亡不返还次数</span>
        </div>
        <p v-if="!(board.records || []).length" class="my-empty">还没有闯过秘境——挑一个先练练手</p>
        <div v-else class="dg-records">
          <div v-for="r in board.records" :key="r.id" class="dg-record" :class="'is-r' + r.result" :style="{ '--dg-color': r.bossColor }">
            <span class="dg-record-glyph">
              <img v-if="r.bossIcon" :src="r.bossIcon" alt="" loading="lazy" @error="$event.target.style.display = 'none'" />
              <template v-else>{{ r.bossGlyph || '👹' }}</template>
            </span>
            <div class="dg-record-text">
              <b>{{ r.name }} <em class="dg-record-result">{{ r.resultText }}</em></b>
              <span>{{ r.bossName }} · {{ r.roundNo }} 回合 · 造成 {{ r.damageDealt }} 伤害 · {{ r.finishedAt }}</span>
            </div>
            <span class="dg-record-reward">
              {{ r.result === 2 ? '+' + r.rewardEmotion + ' 情绪 / +' + r.rewardCultivation + ' 修为' : '无奖励' }}
            </span>
          </div>
        </div>
      </section>
    </div>
  </main>

  <!-- ===== 对战浮层 ===== -->
  <div v-if="battle" class="dg-battle-mask">
    <div class="dg-battle" :style="{ '--dg-color': battle.bossColor }">
      <header class="dg-battle-head">
        <div class="dg-battle-title">
          <span class="dg-battle-name">{{ battle.name }}</span>
          <span class="dg-battle-round">
            第 {{ Math.max(battle.roundNo, 1) }} 回合 · 首领狂怒 ×{{ (battle.bossRage || 1).toFixed(1) }}
            <em class="dg-phase" :class="{ 'is-enrage': battle.bossPhase === 2 }">{{ battle.bossPhaseText || '常势' }}</em>
          </span>
        </div>
        <button class="dg-battle-close" :disabled="busy" @click="onFlee">撤离</button>
      </header>

      <!-- 首领 -->
      <div class="dg-fighter is-boss">
        <span class="dg-fighter-avatar">
          <img v-if="battle.bossIcon" :src="battle.bossIcon" :alt="battle.bossName" @error="$event.target.style.display = 'none'" />
          <template v-else>{{ battle.bossGlyph || '👹' }}</template>
        </span>
        <div class="dg-fighter-body">
          <p class="dg-fighter-name">{{ battle.bossName }}<span class="dg-fighter-atk">攻击 ≈ {{ bossAtkNow }}</span></p>
          <div class="dg-hpbar is-boss">
            <i :style="{ width: hpPct(battle.bossHp, battle.bossMaxHp) + '%' }"></i>
            <b>{{ battle.bossHp }} / {{ battle.bossMaxHp }}</b>
          </div>
        </div>
        <span v-if="floatBoss" :key="'b' + floatRound" class="dg-float is-dealt">-{{ floatBoss }}</span>
      </div>

      <!-- 战斗日志 -->
      <div ref="logBox" class="dg-logs">
        <p v-for="(line, i) in shownLogs" :key="i">{{ line }}</p>
      </div>

      <!-- 我方 -->
      <div class="dg-fighter is-me">
        <span class="dg-fighter-avatar is-me">
          <img v-if="myAvatar" :src="myAvatar" alt="我" @error="$event.target.style.display = 'none'" />
          <template v-else>{{ (nickname || '我')[0] }}</template>
        </span>
        <div class="dg-fighter-body">
          <p class="dg-fighter-name">{{ nickname }}<span class="dg-fighter-atk">攻击 {{ battle.playerAtk }}</span></p>
          <div class="dg-hpbar is-me">
            <i :style="{ width: hpPct(battle.playerHp, battle.playerMaxHp) + '%' }"></i>
            <b>{{ battle.playerHp }} / {{ battle.playerMaxHp }}</b>
          </div>
        </div>
        <span v-if="floatMe" :key="'m' + floatRound" class="dg-float is-taken">-{{ floatMe }}</span>
      </div>

      <!-- 副本背包：兑换商店物品 -->
      <div v-if="battle.status === 1" class="dg-items">
        <div class="dg-items-head">
          <b>副本背包</b>
          <span>使用物品消耗一个回合，首领仍会反击</span>
        </div>
        <div v-if="(battle.usableItems || []).length" class="dg-item-list">
          <button
            v-for="item in battle.usableItems"
            :key="item.recordId"
            class="dg-item"
            :style="{ '--item-color': item.color }"
            :disabled="busy"
            :title="item.effectText"
            @click="onUseItem(item)"
          >
            <img v-if="item.icon" :src="item.icon" :alt="item.name" loading="lazy" @error="$event.target.style.display = 'none'" />
            <template v-else>{{ item.glyph || '🎁' }}</template>
            <span><b>{{ item.name }}</b><em>{{ item.effectText }}</em></span>
          </button>
        </div>
        <p v-else class="dg-items-empty">背包里还没有可用物品，去兑换商店兑一件吧。</p>
      </div>

      <!-- 出招 -->
      <div v-if="battle.status === 1" class="dg-actions">
        <button class="dg-act is-attack" :disabled="busy" @click="onAct('attack')">
          <b>攻击</b><span>稳定出手 · 12% 会心</span>
        </button>
        <button class="dg-act is-guard" :disabled="busy" @click="onAct('guard')">
          <b>御守</b><span>回复气血 · 减伤过半</span>
        </button>
        <button class="dg-act is-power" :disabled="busy || battle.playerHp <= battle.playerMaxHp * 0.3" @click="onAct('power')">
          <b>全力一击</b><span>1.8 倍伤害 · 反噬加重</span>
        </button>
      </div>

      <!-- 结算 -->
      <div v-else class="dg-settle" :class="'is-r' + battle.status">
        <p class="dg-settle-title">
          {{ battle.status === 2 ? '秘境通关' : (battle.status === 3 ? '力竭阵亡' : '已撤离秘境') }}
        </p>
        <p class="dg-settle-sub">{{ battle.message }}</p>
        <div v-if="battle.status === 2" class="dg-settle-reward">
          <span>情绪值 +{{ battle.rewardEmotion }}</span>
          <span>修为 +{{ battle.rewardCultivation }}</span>
          <span>总回合 {{ battle.roundNo }}</span>
        </div>
        <div class="dg-settle-actions">
          <button class="dg-again" :disabled="startingId !== null" @click="onAgain">再战一场</button>
          <button class="dg-back" @click="closeBattle">返回秘境</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import TopNav from '../components/TopNav.vue'
import { getSession, fetchMe, logout } from '../composables/useAuth.js'
import { useToast } from '../composables/useToast.js'
import { fetchOverview } from '../api/home.js'
import { fetchDungeon, fetchActiveDungeon, startDungeon, actDungeon, useDungeonItem, fleeDungeon } from '../api/dungeon.js'

const router = useRouter()
const { show } = useToast()

const session = getSession()
const nickname = ref((session && (session.nickname || session.username)) || '红线仙缘')
const myAvatar = computed(() => (session && session.avatar) || '')
const isAdmin = ref(false)

const board = ref({})
const loading = ref(true)
const loadError = ref('')
const startingId = ref(null)
const busy = ref(false)
const purseBump = ref(false)

const battle = ref(null)
const activeRun = ref(null)
const logs = ref([])
const floatBoss = ref(0)
const floatMe = ref(0)
const floatRound = ref(0)
const logBox = ref(null)

const categories = ref([])
const stats = ref({ entryCount: 0, categoryCount: 0, viewCount: 0 })

const dungeons = computed(() => board.value.dungeons || [])
const shownLogs = computed(() => logs.value.slice(-9))
const bossAtkNow = computed(() => {
  if (!battle.value) return 0
  const phaseRate = battle.value.bossPhase === 2 ? 1.2 : 1
  return Math.round((battle.value.bossAtk || 0) * (battle.value.bossRage || 1) * phaseRate)
})

// 导航与其它一级页面保持一致，副本排在「拍卖行」之后
const navs = computed(() => {
  const list = [{ key: 'all', label: '全体档案', count: stats.value.entryCount }]
  const taskNav = { key: 'tasks', label: '红线仙任务' }
  const meNav = { key: 'me', label: '我的主页' }
  const shopNav = { key: 'shop', label: '兑换商店' }
  const gameNav = { key: 'game', label: '打地鼠' }
  const auctionNav = { key: 'auction', label: '拍卖行' }
  const dungeonNav = { key: 'dungeon', label: '副本秘境' }
  categories.value.forEach((c, i) => {
    list.push({ key: String(c.id), label: c.name, count: c.count })
    if (i === 0) {
      list.push(taskNav)
      list.push(meNav)
    }
  })
  if (!categories.value.length) {
    list.push(taskNav)
    list.push(meNav)
  }
  list.push(shopNav)
  list.push(gameNav)
  list.push(auctionNav)
  list.push(dungeonNav)
  return list
})

function hpPct(hp, max) {
  const m = max || 0
  if (m <= 0) return 0
  return Math.max(0, Math.min(100, Math.round(((hp || 0) / m) * 100)))
}

/* ================= 加载 ================= */

async function loadBoard(silent = false) {
  if (!silent) {
    loading.value = true
    loadError.value = ''
  }
  try {
    const data = await fetchDungeon()
    if (data) board.value = data
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    if (!silent) loadError.value = '秘境暂时进不去：' + (e.message || '请确认后端已启动')
  } finally {
    if (!silent) loading.value = false
  }
}

async function loadOverview() {
  try {
    const data = await fetchOverview()
    if (!data) return
    categories.value = data.categories || []
    stats.value = {
      entryCount: data.entryCount || 0,
      categoryCount: data.categoryCount || 0,
      viewCount: data.viewCount || 0
    }
  } catch {
    // 导航分类失败不阻塞副本主体
  }
}

/* ================= 对战 ================= */

async function pushLogs(lines) {
  logs.value = logs.value.concat(lines || []).slice(-40)
  await nextTick()
  if (logBox.value) logBox.value.scrollTop = logBox.value.scrollHeight
}

function applyBattle(data) {
  if (!data) return
  battle.value = data
  floatRound.value = data.roundNo || 0
  floatBoss.value = data.dealtDamage || 0
  floatMe.value = data.takenDamage || 0
  pushLogs(data.logs)
  // 飘字 1.2s 后收起
  setTimeout(() => {
    floatBoss.value = 0
    floatMe.value = 0
  }, 1200)
}

function resumeBattle() {
  if (!activeRun.value) return
  logs.value = []
  applyBattle(activeRun.value)
  activeRun.value = null
}

async function onEnter(d) {
  if (startingId.value !== null) return
  startingId.value = d.id
  logs.value = []
  try {
    const data = await startDungeon(d.id)
    activeRun.value = null
    applyBattle(data)
    show('秘境已开启，出招吧', 'ok')
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show(e.message || '进不去这个秘境', 'err')
    loadBoard(true)
  } finally {
    startingId.value = null
  }
}

async function onAct(action) {
  if (busy.value || !battle.value || battle.value.status !== 1) return
  busy.value = true
  try {
    const data = await actDungeon(battle.value.runId, action)
    applyBattle(data)
    if (data.status === 2) {
      purseBump.value = true
      setTimeout(() => {
        purseBump.value = false
      }, 900)
      loadBoard(true)
    } else if (data.status === 3) {
      loadBoard(true)
    }
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show(e.message || '这一招没能使出来', 'err')
  } finally {
    busy.value = false
  }
}

async function onUseItem(item) {
  if (busy.value || !battle.value || battle.value.status !== 1 || !item) return
  busy.value = true
  try {
    const data = await useDungeonItem(battle.value.runId, item.recordId)
    applyBattle(data)
    if (data.status === 2) {
      purseBump.value = true
      setTimeout(() => {
        purseBump.value = false
      }, 900)
      loadBoard(true)
    } else if (data.status === 3) {
      loadBoard(true)
    }
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show(e.message || '这件宝贝没能用出去', 'err')
  } finally {
    busy.value = false
  }
}

async function onFlee() {
  if (!battle.value) return
  if (battle.value.status !== 1) {
    closeBattle()
    return
  }
  if (busy.value) return
  busy.value = true
  try {
    const data = await fleeDungeon(battle.value.runId)
    applyBattle(data)
    loadBoard(true)
    show('已退出秘境', 'ok')
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show(e.message || '撤退失败', 'err')
  } finally {
    busy.value = false
  }
}

function onAgain() {
  const id = battle.value && battle.value.dungeonId
  closeBattle()
  if (id) onEnter({ id })
}

function closeBattle() {
  battle.value = null
  activeRun.value = null
  logs.value = []
  floatBoss.value = 0
  floatMe.value = 0
}

/* ================= 导航 ================= */

function onNav(n) {
  if (!n || n.key === 'dungeon') return
  if (n.key === 'me') return router.push('/me')
  if (n.key === 'tasks') return router.push('/tasks')
  if (n.key === 'shop') return router.push('/shop')
  if (n.key === 'game') return router.push('/game')
  if (n.key === 'auction') return router.push('/auction')
  router.push({ path: '/home', query: { cat: n.key } })
}

const goHome = () => router.push('/home')
const goAdmin = () => router.push('/admin/login')

function goLogout() {
  logout()
  router.push('/login')
}

onMounted(async () => {
  const me = await fetchMe()
  if (!me) {
    logout()
    router.push('/login')
    return
  }
  nickname.value = me.nickname || me.username || nickname.value
  isAdmin.value = me.permission === 0
  await Promise.all([loadBoard(), loadOverview()])
  try {
    activeRun.value = await fetchActiveDungeon()
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
    }
  }
})
</script>
