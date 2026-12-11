<template>
  <!-- ===== 我的主页：修士/妖族境界 + 委托接取情况（导航入口在「红线仙任务」之后） ===== -->
  <TopNav
    :navs="navs"
    active-key="me"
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
          <svg class="crumb-thread" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" aria-hidden="true">
            <path d="M3 11l9-8 9 8"/><path d="M5 10v10h5v-6h4v6h5V10"/>
          </svg>
          我的主页
        </span>
        <span class="crumber"></span>
        <button class="crumb-back" @click="goHome">
          <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M15 18l-6-6 6-6"/>
          </svg>
          返回档案库
        </button>
      </nav>

      <!-- ===== 名帖卡：用户信息 + 情绪值统计 ===== -->
      <section class="my-card my-idcard">
        <div class="my-id-left">
          <button type="button" class="my-avatar" title="点击更换头像" @click="openAvatarPanel">
            <img v-if="currentAvatar && !avatarImgFailed" class="avatar-img" :src="currentAvatar" alt="" @error="avatarImgFailed = true" />
            <template v-else>{{ avatarChar }}</template>
            <span class="my-avatar-edit" aria-hidden="true">✎</span>
          </button>
          <div class="my-id-text">
            <h3 class="my-name">
              {{ profile.nickname }}
              <em class="my-camp-badge" :class="campClass">{{ campText }} · 主修</em>
            </h3>
            <p class="my-account">@{{ profile.username }} · 涂山红线仙</p>
          </div>
        </div>
        <div class="my-id-stats">
          <div class="my-stat">
            <b>{{ profile.emotion ?? 0 }}</b>
            <span>当前情绪值</span>
          </div>
          <div class="my-stat">
            <b>{{ profile.totalGain ?? 0 }}</b>
            <span>累计获得</span>
          </div>
          <div class="my-stat">
            <b>{{ profile.completedCount ?? 0 }}</b>
            <span>已圆满</span>
          </div>
          <div class="my-stat">
            <b>{{ profile.acceptedCount ?? 0 }}</b>
            <span>进行中</span>
          </div>
        </div>
      </section>

      <!-- ===== 修炼：每日打坐 + 服用丹药/参悟功法（修为管境界，情绪值管钱包） ===== -->
      <section class="my-card">
        <div class="my-camp-head">
          <h4 class="my-title">修炼</h4>
          <p class="my-sub">修为推动境界精进、只增不减；情绪值是商店的钱，花掉不掉境界</p>
        </div>
        <div class="cult-meditate">
          <div class="cult-meditate-info">
            <b class="cult-total">{{ profile.cultivation ?? 0 }}</b>
            <div class="cult-total-meta">
              <span class="cult-total-label">累计修为</span>
              <span class="cult-total-sub">已打坐 {{ cult.meditateCount ?? 0 }} 次 · 下一境 {{ nextRealmHint }}</span>
            </div>
          </div>
          <button
            class="cult-btn"
            :class="{ done: cult.meditatedToday, flash: cultFlash }"
            :disabled="meditating"
            @click="onMeditate"
          >
            {{ cult.meditatedToday ? '今日已打坐 · 明日再来' : (meditating ? '吐纳中…' : '打坐修炼') }}
          </button>
        </div>
        <p class="cult-reward-hint">每日一次 · 打坐可得 修为 +40~80、情绪值 +60~100</p>
        <div class="cult-usable">
          <h5 class="cult-col-title">可服用（丹药 / 功法）</h5>
          <p v-if="!(cult.usableItems || []).length" class="my-empty">
            背包里没有可服用的宝贝——去兑换商店兑一炉丹、请一卷功法回来吧
          </p>
          <div
            v-for="u in cult.usableItems || []"
            :key="u.recordId"
            class="cult-item"
            :style="{ '--task-color': u.color }"
          >
            <span class="my-task-glyph">
              <img v-if="u.icon" :src="u.icon" alt="" loading="lazy" @error="$event.target.style.display = 'none'" />
              <template v-else>{{ u.glyph }}</template>
            </span>
            <div class="my-task-text">
              <b>{{ u.name }}</b>
              <span>{{ u.categoryText }} · 兑于 {{ u.obtainedAt || '—' }} · 服用可得 +{{ u.expGain }} 修为</span>
            </div>
            <button class="my-task-btn" :disabled="usingId !== null" @click="onUse(u)">
              {{ usingId === u.recordId ? '服用中…' : '服用' }}
            </button>
          </div>
        </div>
      </section>

      <!-- ===== 阵营抉择 ===== -->
      <section class="my-card my-camp">
        <div class="my-camp-head">
          <h4 class="my-title">主修阵营</h4>
          <p class="my-sub">选定一脉双修亦可同观两条境界线，主修一脉将获得首页专属称呼</p>
        </div>
        <div class="my-camp-opts">
          <button
            class="my-camp-opt is-cultivator"
            :class="{ on: profile.camp === 1 }"
            :disabled="campSaving"
            @click="pickCamp(1)"
          >
            <span class="my-camp-glyph">⚔️</span>
            <b>修士一脉</b>
            <span class="my-camp-desc">御剑红尘，以心动证道</span>
          </button>
          <button
            class="my-camp-opt is-demon"
            :class="{ on: profile.camp === 2 }"
            :disabled="campSaving"
            @click="pickCamp(2)"
          >
            <span class="my-camp-glyph">🦊</span>
            <b>妖族一脉</b>
            <span class="my-camp-desc">月下吐纳，以执念化形</span>
          </button>
        </div>
      </section>

      <!-- ===== 两条境界线 ===== -->
      <section class="my-card">
        <div class="my-camp-head">
          <h4 class="my-title">修士境界</h4>
          <p class="my-sub">修为推动道行精进：{{ realmSummary(profile.cultivatorRealms) }}</p>
        </div>
        <ol class="my-ladder">
          <li
            v-for="(r, i) in profile.cultivatorRealms || []"
            :key="'c' + i"
            class="my-step"
            :class="{ reached: r.reached, now: r.current }"
          >
            <span class="my-step-dot" aria-hidden="true"></span>
            <b class="my-step-name">{{ r.title }}</b>
            <span class="my-step-floor">{{ r.floor }} 修为</span>
            <span v-if="r.current && r.nextThreshold" class="my-step-progress">
              <i :style="{ width: r.progress + '%' }"></i>
            </span>
            <span v-else-if="r.current" class="my-step-max">已至大道之巅</span>
            <span v-else-if="r.reached" class="my-step-done">已踏过</span>
          </li>
        </ol>
      </section>

      <section class="my-card">
        <div class="my-camp-head">
          <h4 class="my-title">妖族境界</h4>
          <p class="my-sub">执念化形，妖途同样以修为计：{{ realmSummary(profile.demonRealms) }}</p>
        </div>
        <ol class="my-ladder">
          <li
            v-for="(r, i) in profile.demonRealms || []"
            :key="'d' + i"
            class="my-step"
            :class="{ reached: r.reached, now: r.current }"
          >
            <span class="my-step-dot" aria-hidden="true"></span>
            <b class="my-step-name">{{ r.title }}</b>
            <span class="my-step-floor">{{ r.floor }} 修为</span>
            <span v-if="r.current && r.nextThreshold" class="my-step-progress">
              <i :style="{ width: r.progress + '%' }"></i>
            </span>
            <span v-else-if="r.current" class="my-step-max">已至妖道尽头</span>
            <span v-else-if="r.reached" class="my-step-done">已踏过</span>
          </li>
        </ol>
      </section>

      <!-- ===== 接取情况 ===== -->
      <section class="my-card">
        <div class="my-camp-head">
          <h4 class="my-title">委托接取情况</h4>
          <button class="my-link" @click="goTasks">去接委托 ›</button>
        </div>

        <div class="my-tasks">
          <div class="my-task-col">
            <h5 class="my-col-title is-doing">🧵 进行中（{{ (profile.acceptedTasks || []).length }}）</h5>
            <p v-if="!(profile.acceptedTasks || []).length" class="my-empty">暂时没有接下的委托，去告示板看看吧</p>
            <div
              v-for="t in profile.acceptedTasks || []"
              :key="t.id"
              class="my-task is-doing"
              :style="{ '--task-color': t.color }"
            >
              <span class="my-task-glyph">
                <img v-if="t.icon" :src="t.icon" alt="" loading="lazy" @error="$event.target.style.display = 'none'" />
                <template v-else>{{ t.glyph }}</template>
              </span>
              <div class="my-task-text">
                <b>{{ t.title }}</b>
                <span>接取于 {{ t.acceptedAt || '—' }} · {{ t.difficultyText }} · 完成可得 +{{ t.reward }}</span>
              </div>
              <button class="my-task-btn" @click="goTasks">去完成</button>
            </div>
          </div>

          <div class="my-task-col">
            <h5 class="my-col-title is-done">✨ 已圆满（{{ (profile.completedTasks || []).length }}）</h5>
            <p v-if="!(profile.completedTasks || []).length" class="my-empty">还没有圆满的委托，牵成第一桩姻缘吧</p>
            <div
              v-for="t in profile.completedTasks || []"
              :key="t.id"
              class="my-task is-done"
              :style="{ '--task-color': t.color }"
            >
              <span class="my-task-glyph">
                <img v-if="t.icon" :src="t.icon" alt="" loading="lazy" @error="$event.target.style.display = 'none'" />
                <template v-else>{{ t.glyph }}</template>
              </span>
              <div class="my-task-text">
                <b>{{ t.title }}</b>
                <span>圆满于 {{ t.completedAt || '—' }} · 收获情绪值 +{{ t.reward }}</span>
              </div>
              <span class="my-task-seal">已圆满</span>
            </div>
          </div>
        </div>
      </section>

      <!-- ===== 红线挚友：搜索结缘 / 申请往来 / 好友列表 ===== -->
      <section id="friend-card" class="my-card">
        <div class="my-camp-head">
          <h4 class="my-title">红线挚友</h4>
          <p class="my-sub">以红线相连的同道，看看谁的道行更深、攒的情更多</p>
        </div>

        <!-- 搜索同道 -->
        <div class="fr-search">
          <input
            v-model="frKeyword"
            class="fr-input"
            type="text"
            maxlength="32"
            placeholder="搜账号或昵称，牵一条红线"
            @keyup.enter="onSearch"
          />
          <button class="fr-btn" :disabled="frSearching || !frKeyword.trim()" @click="onSearch">
            {{ frSearching ? '寻人中…' : '寻 人' }}
          </button>
          <button v-if="frKeyword || frResults.length" class="fr-btn is-ghost" @click="clearSearch">✕</button>
        </div>
        <p v-if="frTip" class="fr-tip">{{ frTip }}</p>
        <div v-if="frResults.length" class="fr-results">
          <div v-for="u in frResults" :key="u.userId" class="my-task fr-row" :style="{ '--task-color': '#ff9eb5' }">
            <span class="my-task-glyph fr-avatar">
              {{ (u.nickname || u.username || '缘')[0] }}
              <img v-if="u.avatar" class="avatar-img" :src="u.avatar" alt="" @error="$event.target.style.display = 'none'" />
            </span>
            <div class="my-task-text">
              <b>{{ u.nickname }}</b>
              <span>@{{ u.username }} · {{ u.campText }} · {{ u.realmTitle }} · 修为 {{ u.cultivation }}</span>
            </div>
            <button v-if="u.relation === 'none'" class="my-task-btn" :disabled="frBusyId !== null" @click="onAdd(u)">
              {{ frBusyId === u.userId ? '递红线中…' : '+ 结缘' }}
            </button>
            <span v-else-if="u.relation === 'friend'" class="my-task-seal">已是挚友</span>
            <span v-else-if="u.relation === 'outgoing'" class="fr-state">待对方回应</span>
            <button v-else-if="u.relation === 'incoming'" class="my-task-btn" @click="focusIncoming">
              去同意 ›
            </button>
          </div>
        </div>

        <!-- 收到的申请 -->
        <div class="fr-col">
          <h5 class="my-col-title is-doing">📨 收到的申请（{{ (friends.incoming || []).length }}）</h5>
          <p v-if="!(friends.incoming || []).length" class="my-empty">暂无递来的红线，先去搜一搜同道中人吧</p>
          <div v-for="r in friends.incoming || []" :key="'in' + r.id" class="my-task is-doing fr-row">
            <span class="my-task-glyph fr-avatar">
              {{ (r.nickname || r.username || '缘')[0] }}
              <img v-if="r.avatar" class="avatar-img" :src="r.avatar" alt="" @error="$event.target.style.display = 'none'" />
            </span>
            <div class="my-task-text">
              <b>{{ r.nickname }}</b>
              <span>
                @{{ r.username }} · {{ r.campText }} · {{ r.realmTitle }} · 申请于 {{ r.createdAt || '—' }}
                <template v-if="r.message"> · 留言「{{ r.message }}」</template>
              </span>
            </div>
            <div class="fr-actions">
              <button class="my-task-btn" :disabled="frBusyId !== null" @click="onAccept(r)">同意</button>
              <button class="my-task-btn is-ghost" :disabled="frBusyId !== null" @click="onReject(r)">婉拒</button>
            </div>
          </div>
        </div>

        <!-- 发出的申请 -->
        <div v-if="(friends.outgoing || []).length" class="fr-col">
          <h5 class="my-col-title">🧶 发出的申请（{{ (friends.outgoing || []).length }}）</h5>
          <div v-for="r in friends.outgoing || []" :key="'out' + r.id" class="my-task fr-row">
            <span class="my-task-glyph fr-avatar">
              {{ (r.nickname || r.username || '缘')[0] }}
              <img v-if="r.avatar" class="avatar-img" :src="r.avatar" alt="" @error="$event.target.style.display = 'none'" />
            </span>
            <div class="my-task-text">
              <b>{{ r.nickname }}</b>
              <span>@{{ r.username }} · {{ r.campText }} · 申请于 {{ r.createdAt || '—' }} · 等待回应</span>
            </div>
            <button class="my-task-btn is-ghost" :disabled="frBusyId !== null" @click="onCancel(r)">撤回</button>
          </div>
        </div>

        <!-- 好友列表 -->
        <div class="fr-col">
          <h5 class="my-col-title is-done">💞 我的挚友（{{ friends.friendCount ?? 0 }}）</h5>
          <p v-if="!(friends.friends || []).length" class="my-empty">还没有结缘的挚友——去牵第一条红线吧</p>
          <div
            v-for="f in friends.friends || []"
            :key="'fr' + f.userId"
            class="my-task is-done fr-row"
            :style="{ '--task-color': f.camp === 2 ? '#a78bfa' : '#ff9eb5' }"
          >
            <span class="my-task-glyph fr-avatar">
              {{ (f.nickname || f.username || '缘')[0] }}
              <img v-if="f.avatar" class="avatar-img" :src="f.avatar" alt="" @error="$event.target.style.display = 'none'" />
            </span>
            <div class="my-task-text">
              <b>{{ f.nickname }}</b>
              <span>
                @{{ f.username }} · {{ f.realmTitle }} · 修为 {{ f.cultivation }} · 情绪值 {{ f.emotion }}
                · 结缘于 {{ f.since || '—' }}
              </span>
            </div>
            <button
              class="my-task-btn is-danger"
              :class="{ arm: frRemoveArm === f.userId }"
              :disabled="frBusyId !== null"
              @click="onRemove(f)"
            >
              {{ frRemoveArm === f.userId ? '再点确认绝交' : '绝交' }}
            </button>
          </div>
        </div>
      </section>
    </div>
  </main>

  <!-- ===== 更换头像浮层：预设图库 + 本地上传 ===== -->
  <div v-if="avatarPanel" class="avatar-mask" @click.self="avatarPanel = false">
    <div class="avatar-panel" role="dialog" aria-label="更换头像">
      <header class="avatar-head">
        <h4>更换头像</h4>
        <button class="avatar-close" type="button" aria-label="关闭" @click="avatarPanel = false">✕</button>
      </header>
      <p class="avatar-hint">从涂山图鉴里挑一张，或上传你自己的图片（自动裁成方形）</p>

      <div class="avatar-grid">
        <button
          v-for="a in AVATAR_PRESETS"
          :key="a.path"
          type="button"
          class="avatar-cell"
          :class="{ active: currentAvatar === a.path }"
          :title="a.name"
          @click="chooseAvatar(a.path)"
        >
          <img :src="a.path" :alt="a.name" loading="lazy" />
          <span class="avatar-cell-name">{{ a.name }}</span>
        </button>
      </div>

      <div class="avatar-actions">
        <label class="avatar-upload">
          <input type="file" accept="image/*" :disabled="avatarSaving" @change="onPickFile" />
          ⬆ 上传本地图片
        </label>
        <button class="avatar-reset" type="button" :disabled="avatarSaving" @click="chooseAvatar('')">
          恢复默认
        </button>
      </div>
      <p v-if="avatarSaving" class="avatar-saving">头像保存中…</p>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import TopNav from '../components/TopNav.vue'
import { getSession, fetchMe, logout, currentAvatar, saveSessionAvatar } from '../composables/useAuth.js'
import { useToast } from '../composables/useToast.js'
import { fetchOverview } from '../api/home.js'
import { fetchProfile, updateCamp, updateAvatar } from '../api/profile.js'
import { fetchCultivation, meditate, useItem } from '../api/cultivation.js'
import {
  fetchFriends,
  searchUsers,
  sendFriendRequest,
  acceptFriendRequest,
  rejectFriendRequest,
  cancelFriendRequest,
  removeFriend
} from '../api/friends.js'

const router = useRouter()
const { show } = useToast()

const session = getSession()
const nickname = ref((session && (session.nickname || session.username)) || '红线仙缘')
// 管理员权限（permission=0）才显示「后台管理」按钮
const isAdmin = ref(false)

const profile = ref({})
const campSaving = ref(false)

const cult = ref({})
const meditating = ref(false)
const cultFlash = ref(false)
const usingId = ref(null)

// 红线挚友
const friends = ref({})
const frKeyword = ref('')
const frResults = ref([])
const frTip = ref('')
const frSearching = ref(false)
const frBusyId = ref(null)
const frRemoveArm = ref(null)
let frRemoveTimer = null

const categories = ref([])
const stats = ref({ entryCount: 0, categoryCount: 0, viewCount: 0 })

// 导航与首页/任务页一致：全体档案 → 分类（首个分类后插红线仙任务）→ 我的主页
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
  // 分类尚未返回时也保留任务 / 主页 / 商店入口，避免导航闪烁丢项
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

const avatarChar = computed(() => (profile.value.nickname || nickname.value || '狐')[0])
const campText = computed(() => (profile.value.camp === 2 ? '妖族' : '修士'))
const campClass = computed(() => (profile.value.camp === 2 ? 'is-demon' : 'is-cultivator'))

/* ===== 头像更换 ===== */
const avatarPanel = ref(false)
const avatarSaving = ref(false)
const avatarImgFailed = ref(false)

// 预设图库：项目 public/avatars/ 下的涂山人物图
const AVATAR_PRESETS = [
  { path: '/avatars/tushan-honghong.jpg', name: '涂山红红' },
  { path: '/avatars/tushan-susu.jpg', name: '涂山苏苏' },
  { path: '/avatars/tushan-rongrong.jpg', name: '涂山蓉蓉' },
  { path: '/avatars/tushan-yaya.jpg', name: '涂山雅雅' },
  { path: '/avatars/tushan-cheng.jpg', name: '涂山澄' },
  { path: '/avatars/baiyuechu.jpg', name: '白月初' },
  { path: '/avatars/dongfang-yuechu.jpg', name: '东方月初' },
  { path: '/avatars/dongfang-huaizhu.jpg', name: '东方淮竹' },
  { path: '/avatars/dongfang-qinlan.jpg', name: '东方秦兰' },
  { path: '/avatars/wangquan-fugui.jpg', name: '王权富贵' },
  { path: '/avatars/wangquan-baye.jpg', name: '王权霸业' },
  { path: '/avatars/wangquan-zui.jpg', name: '王权醉' },
  { path: '/avatars/wangquan-jian.jpg', name: '王权剑' },
  { path: '/avatars/huandu-luolan.jpg', name: '欢都落兰' },
  { path: '/avatars/huandu-qingtian.jpg', name: '欢都擎天' },
  { path: '/avatars/yan-ruyu.jpg', name: '颜如玉' },
  { path: '/avatars/shikuan.jpg', name: '石宽' },
  { path: '/avatars/hongxian.jpg', name: '红仙' },
  { path: '/avatars/hongxianling.jpg', name: '红仙令' },
  { path: '/avatars/kuqing-shu.jpg', name: '苦情树' },
  { path: '/avatars/aolai-guo.jpg', name: '傲来国' },
  { path: '/avatars/baiqien.jpg', name: '白乾' },
  { path: '/avatars/lvjianwen.jpg', name: '吕建文' },
  { path: '/avatars/qianliyan.jpg', name: '千里眼' },
  { path: '/avatars/qingtong.jpg', name: '青铜' },
  { path: '/avatars/yaomeng.jpg', name: '妖盟' },
  { path: '/avatars/yaoxinzhai.jpg', name: '妖仙斋' },
  { path: '/avatars/yimenghui.jpg', name: '一盟会' },
  { path: '/avatars/yinyuanbu.jpg', name: '姻缘簿' },
  { path: '/avatars/yiqidaomeng.jpg', name: '一道盟' }
]

function openAvatarPanel() {
  avatarImgFailed.value = false
  avatarPanel.value = true
}

async function chooseAvatar(path) {
  if (avatarSaving.value) return
  avatarSaving.value = true
  try {
    const data = await updateAvatar(path || null)
    if (data) profile.value = data
    // 同步全局登录头像（顶栏「后台管理」前头像、以及各页 TopNav 即时刷新）
    saveSessionAvatar(path || '')
    avatarImgFailed.value = false
    show(path ? '头像已更换' : '已恢复默认头像', 'ok')
    avatarPanel.value = false
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show('头像更新失败：' + (e.message || '请稍后再试'), 'err')
  } finally {
    avatarSaving.value = false
  }
}

/** 本地图片：居中裁成方形并压缩为 256x256 JPEG，转 data URL 交给后端保存 */
function onPickFile(ev) {
  const input = ev.target
  const file = input.files && input.files[0]
  input.value = '' // 允许重复选择同一文件
  if (!file) return
  if (!/^image\//.test(file.type)) {
    show('请选择图片文件', 'err')
    return
  }
  compressToDataUrl(file, 256)
    .then((dataUrl) => chooseAvatar(dataUrl))
    .catch(() => show('图片读取失败，换一张试试', 'err'))
}

function compressToDataUrl(file, size) {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file)
    const img = new Image()
    img.onload = () => {
      try {
        const s = Math.min(img.naturalWidth, img.naturalHeight)
        const canvas = document.createElement('canvas')
        canvas.width = size
        canvas.height = size
        const ctx = canvas.getContext('2d')
        ctx.drawImage(img, (img.naturalWidth - s) / 2, (img.naturalHeight - s) / 2, s, s, 0, 0, size, size)
        const dataUrl = canvas.toDataURL('image/jpeg', 0.82)
        URL.revokeObjectURL(url)
        resolve(dataUrl)
      } catch (err) {
        URL.revokeObjectURL(url)
        reject(err)
      }
    }
    img.onerror = () => {
      URL.revokeObjectURL(url)
      reject(new Error('image load failed'))
    }
    img.src = url
  })
}

function realmSummary(realms) {
  const list = realms || []
  const now = list.find((r) => r.current)
  if (!now) return '暂无境界'
  return now.nextThreshold
    ? `当前 ${now.title}，距下一境还需 ${now.nextThreshold - (profile.value.cultivation || 0)} 修为`
    : `当前 ${now.title}，已至最高境`
}

const nextRealmHint = computed(() => {
  const realms = profile.value.cultivatorRealms || []
  const now = realms.find((r) => r.current)
  if (!now) return '—'
  return now.nextThreshold
    ? `还差 ${Math.max(0, now.nextThreshold - (profile.value.cultivation || 0))} 修为`
    : '已至大道之巅'
})

async function loadCultivation() {
  try {
    const data = await fetchCultivation()
    if (data) cult.value = data
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
    }
    // 修炼数据加载失败不阻塞主页主体
  }
}

async function onMeditate() {
  if (meditating.value || cult.value.meditatedToday) return
  meditating.value = true
  try {
    const data = await meditate()
    if (data) {
      show(data.message || '修为 +' + data.gained, 'ok')
      if (data.levelUp) {
        show(`道行精进，晋升「${data.realmTitle}」！`, 'ok')
        cultFlash.value = true
        setTimeout(() => {
          cultFlash.value = false
        }, 1200)
      }
      cult.value.meditatedToday = true
      cult.value.meditateCount = (cult.value.meditateCount || 0) + 1
    }
    await loadProfile()
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show('打坐失败：' + (e.message || '请稍后再试'), 'err')
    await loadCultivation() // 以服务端状态为准（如判定今日已打过坐则收起按钮）
  } finally {
    meditating.value = false
  }
}

async function onUse(u) {
  if (usingId.value !== null) return
  usingId.value = u.recordId
  try {
    const data = await useItem(u.recordId)
    if (data) {
      show(data.message || `修为 +${data.gained}`, 'ok')
      if (data.levelUp) show(`道行精进，晋升「${data.realmTitle}」！`, 'ok')
      cult.value.usableItems = (cult.value.usableItems || []).filter(
        (it) => it.recordId !== u.recordId
      )
    }
    await loadProfile()
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show('服用失败：' + (e.message || '请稍后再试'), 'err')
  } finally {
    usingId.value = null
  }
}

async function loadProfile() {
  try {
    const data = await fetchProfile()
    if (data) {
      profile.value = data
      // 以服务端头像为准，同步到全局登录态（顶栏等多处即时刷新）
      if (data.avatar !== undefined) saveSessionAvatar(data.avatar)
    }
  } catch (e) {
    show('主页数据加载失败：' + (e.message || '请确认后端已启动'), 'err')
  }
}

async function pickCamp(camp) {
  if (profile.value.camp === camp || campSaving.value) return
  campSaving.value = true
  try {
    const data = await updateCamp(camp)
    if (data) profile.value = data
    show(camp === 2 ? '已拜入妖族一脉，妖途启程' : '已拜入修士一脉，道途启程', 'ok')
  } catch (e) {
    show('阵营切换失败：' + (e.message || '请稍后再试'), 'err')
  } finally {
    campSaving.value = false
  }
}

function onNav(n) {
  if (!n || n.key === 'me') return
  if (n.key === 'tasks') {
    router.push('/tasks')
    return
  }
  if (n.key === 'shop') {
    router.push('/shop')
    return
  }
  if (n.key === 'dungeon') {
    router.push('/dungeon')
    return
  }
  if (n.key === 'auction') {
    router.push('/auction')
    return
  }
  if (n.key === 'game') {
    router.push('/game')
    return
  }
  router.push({ path: '/home', query: { cat: n.key } })
}

/* ================= 红线挚友 ================= */

async function loadFriends() {
  try {
    const data = await fetchFriends()
    if (data) friends.value = data
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    // 好友数据加载失败不阻塞主页主体
  }
}

async function onSearch() {
  const kw = frKeyword.value.trim()
  if (!kw || frSearching.value) return
  frSearching.value = true
  frTip.value = ''
  try {
    const list = (await searchUsers(kw)) || []
    frResults.value = list
    frTip.value = list.length ? '' : '没有找到这位红线仙——换个名字试试'
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    frResults.value = []
    frTip.value = e.message || '搜索失败，请稍后再试'
  } finally {
    frSearching.value = false
  }
}

function clearSearch() {
  frKeyword.value = ''
  frResults.value = []
  frTip.value = ''
}

async function onAdd(u) {
  if (frBusyId.value !== null) return
  frBusyId.value = u.userId
  try {
    const data = await sendFriendRequest(u.userId)
    if (data) friends.value = data
    frTip.value = ''
    show(`红线已递给「${u.nickname}」，等 TA 回应吧`, 'ok')
    frResults.value = frResults.value.map((it) =>
      it.userId === u.userId ? { ...it, relation: 'outgoing' } : it
    )
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show('递红线失败：' + (e.message || '请稍后再试'), 'err')
    // 以服务端状态为准（可能已是好友 / 已有申请）
    onSearch()
  } finally {
    frBusyId.value = null
  }
}

async function onAccept(r) {
  if (frBusyId.value !== null) return
  frBusyId.value = r.id
  try {
    const data = await acceptFriendRequest(r.id)
    if (data) friends.value = data
    show(`已与「${r.nickname}」结为挚友`, 'ok')
    await loadProfile()
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show('同意失败：' + (e.message || '请稍后再试'), 'err')
    await loadFriends()
  } finally {
    frBusyId.value = null
  }
}

async function onReject(r) {
  if (frBusyId.value !== null) return
  frBusyId.value = r.id
  try {
    const data = await rejectFriendRequest(r.id)
    if (data) friends.value = data
    show(`已婉拒「${r.nickname}」的红线`, 'ok')
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show('婉拒失败：' + (e.message || '请稍后再试'), 'err')
    await loadFriends()
  } finally {
    frBusyId.value = null
  }
}

async function onCancel(r) {
  if (frBusyId.value !== null) return
  frBusyId.value = r.id
  try {
    const data = await cancelFriendRequest(r.id)
    if (data) friends.value = data
    show(`已收回递给「${r.nickname}」的红线`, 'ok')
    frResults.value = frResults.value.map((it) =>
      it.userId === r.userId ? { ...it, relation: 'none' } : it
    )
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show('撤回失败：' + (e.message || '请稍后再试'), 'err')
    await loadFriends()
  } finally {
    frBusyId.value = null
  }
}

async function onRemove(f) {
  if (frBusyId.value !== null) return
  // 两段确认：4 秒内再点一次才真的绝交（仿任务页取消确认）
  if (frRemoveArm.value !== f.userId) {
    frRemoveArm.value = f.userId
    clearTimeout(frRemoveTimer)
    frRemoveTimer = setTimeout(() => {
      frRemoveArm.value = null
    }, 4000)
    return
  }
  clearTimeout(frRemoveTimer)
  frRemoveArm.value = null
  frBusyId.value = f.userId
  try {
    const data = await removeFriend(f.userId)
    if (data) friends.value = data
    show(`已与「${f.nickname}」斩断红线`, 'ok')
  } catch (e) {
    if (e.code === 401) {
      logout()
      router.push('/login')
      return
    }
    show('绝交失败：' + (e.message || '请稍后再试'), 'err')
    await loadFriends()
  } finally {
    frBusyId.value = null
  }
}

function focusIncoming() {
  frResults.value = []
  frKeyword.value = ''
  frTip.value = ''
  const card = document.getElementById('friend-card')
  if (card) card.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

const goHome = () => router.push('/home')
const goTasks = () => router.push('/tasks')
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
  await Promise.all([loadProfile(), loadOverview(), loadCultivation(), loadFriends()])
})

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
    // 导航分类失败不阻塞主页主体
  }
}
</script>
