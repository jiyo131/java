<template>
  <div class="shp-panel">
    <!-- ===== 页内页签：副本管理 / 对战记录 ===== -->
    <div class="shp-seg">
      <button class="seg" :class="{ active: view === 'list' }" @click="switchView('list')">
        副本管理 <em>{{ total }}</em>
      </button>
      <button class="seg" :class="{ active: view === 'records' }" @click="switchView('records')">
        对战记录 <em>{{ recTotal }}</em>
      </button>
      <span class="shp-flex"></span>
      <button v-if="view === 'list'" class="shp-btn gold" @click="openCreate">＋ 新增副本</button>
    </div>

    <!-- ==================== 副本管理 ==================== -->
    <template v-if="view === 'list'">
      <div class="shp-toolbar">
        <input
          v-model.trim="keyword"
          class="shp-input"
          type="text"
          placeholder="搜索 副本名称 / 编码 / 首领"
          maxlength="30"
          @keyup.enter="search"
        >
        <select v-model.number="filterStatus" class="shp-select">
          <option :value="-1">全部状态</option>
          <option :value="1">开放中</option>
          <option :value="0">已关闭</option>
        </select>
        <button class="shp-btn primary" @click="search">查询</button>
        <button class="shp-btn" @click="resetFilter">重置</button>
      </div>

      <div class="shp-table-wrap">
        <table class="shp-table">
          <thead>
            <tr>
              <th>副本</th>
              <th>首领 / 属性</th>
              <th>修为门槛</th>
              <th>通关奖励</th>
              <th>每日次数</th>
              <th>战绩（通关/挑战 · 今日）</th>
              <th>状态</th>
              <th class="th-ops">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="loading">
              <td colspan="8" class="shp-empty">加载中 …</td>
            </tr>
            <tr v-else-if="loadError">
              <td colspan="8" class="shp-empty err">{{ loadError }}</td>
            </tr>
            <tr v-else-if="!rows.length">
              <td colspan="8" class="shp-empty">暂无副本，点击右上角「新增副本」创建</td>
            </tr>
            <tr v-for="r in rows" v-else :key="r.id">
              <td>
                <div class="shp-name">
                  <span class="shp-glyph" :style="{ background: tint(r.bossColor) }">
                    <img v-if="r.bossIcon" :src="r.bossIcon" alt="" @error="$event.target.style.display = 'none'" />
                    <template v-else>{{ r.bossGlyph || '👹' }}</template>
                  </span>
                  <div>
                    <b>{{ r.name }}</b>
                    <i>{{ r.subtitle || r.code }}</i>
                  </div>
                </div>
              </td>
              <td class="num">
                {{ r.bossName }}
                <i class="sub">血 {{ r.bossHp }} · 攻 {{ r.bossAtk }}</i>
              </td>
              <td class="num">
                {{ r.minCultivation }}
                <i class="sub">{{ r.minRealmTitle }}</i>
              </td>
              <td class="num">
                情绪 +{{ r.rewardEmotion }}
                <i class="sub">修为 +{{ r.rewardCultivation }}</i>
              </td>
              <td class="num">{{ r.dailyLimit }} 次 / 日</td>
              <td class="num">
                {{ r.winCount }} / {{ r.runCount }}
                <i class="sub">今日 {{ r.todayRuns }} 场</i>
              </td>
              <td>
                <span class="shp-status" :class="r.status === 1 ? 'on' : 'off'">
                  {{ r.status === 1 ? '开放中' : '已关闭' }}
                </span>
              </td>
              <td class="ops">
                <button class="op" @click="openEdit(r)">编辑</button>
                <button class="op" @click="toggleStatus(r)">
                  {{ r.status === 1 ? '关闭' : '开放' }}
                </button>
                <button class="op danger" @click="removeRow(r)">删除</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="shp-pager">
        <span>共 {{ total }} 条 · 第 {{ page }}/{{ pages }} 页</span>
        <button class="shp-btn" :disabled="page <= 1 || loading" @click="goPage(page - 1)">上一页</button>
        <button class="shp-btn" :disabled="page >= pages || loading" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>

    <!-- ==================== 对战记录 ==================== -->
    <template v-else>
      <div class="shp-toolbar">
        <select v-model.number="filterResult" class="shp-select">
          <option :value="-1">全部结果</option>
          <option :value="2">通关</option>
          <option :value="3">阵亡</option>
          <option :value="4">撤退</option>
        </select>
        <select v-model.number="filterDungeonId" class="shp-select">
          <option :value="0">全部副本</option>
          <option v-for="it in allDungeons" :key="it.id" :value="it.id">{{ it.name }}</option>
        </select>
        <button class="shp-btn primary" @click="loadRecords">查询</button>
      </div>

      <div class="shp-table-wrap">
        <table class="shp-table">
          <thead>
            <tr>
              <th>副本</th>
              <th>玩家</th>
              <th>结果</th>
              <th>回合</th>
              <th>造成 / 受到伤害</th>
              <th>奖励</th>
              <th>结束时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="recLoading">
              <td colspan="7" class="shp-empty">加载中 …</td>
            </tr>
            <tr v-else-if="recError">
              <td colspan="7" class="shp-empty err">{{ recError }}</td>
            </tr>
            <tr v-else-if="!records.length">
              <td colspan="7" class="shp-empty">暂无对战记录</td>
            </tr>
            <tr v-for="r in records" v-else :key="r.id">
              <td>
                <div class="shp-name slim">
                  <span class="shp-glyph sm" :style="{ background: tint(r.bossColor) }">
                    <img v-if="r.bossIcon" :src="r.bossIcon" alt="" @error="$event.target.style.display = 'none'" />
                    <template v-else>{{ r.bossGlyph || '👹' }}</template>
                  </span>
                  <b>{{ r.name }}</b>
                </div>
              </td>
              <td class="who">{{ r.userName }}</td>
              <td>
                <span class="shp-status" :class="resultClass(r.status)">{{ r.resultText }}</span>
              </td>
              <td class="num">{{ r.roundNo }}</td>
              <td class="num">{{ r.damageDealt }} / {{ r.damageTaken }}</td>
              <td class="num">
                <template v-if="r.status === 2">+{{ r.rewardEmotion }} 情绪 / +{{ r.rewardCultivation }} 修为</template>
                <template v-else>—</template>
              </td>
              <td class="time">{{ r.finishedAt || fmtTime(r.createdAt) }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="shp-pager">
        <span>共 {{ recTotal }} 条 · 第 {{ recPage }}/{{ recPages }} 页</span>
        <button class="shp-btn" :disabled="recPage <= 1 || recLoading" @click="goRecPage(recPage - 1)">上一页</button>
        <button class="shp-btn" :disabled="recPage >= recPages || recLoading" @click="goRecPage(recPage + 1)">下一页</button>
      </div>
    </template>

    <!-- ===== 新增 / 编辑 弹窗 ===== -->
    <Transition name="fade">
      <div v-if="modal" class="shp-modal-mask" @click.self="closeModal">
        <div class="shp-modal">
          <header>
            <h3>{{ modal === 'create' ? '新增副本' : '编辑副本' }}</h3>
            <button class="shp-close" @click="closeModal">✕</button>
          </header>

          <div class="shp-form">
            <div class="row2">
              <label>
                <span>副本编码 *（唯一，字母 / 数字 / _ / -）</span>
                <input v-model.trim="form.code" type="text" maxlength="48" :disabled="modal === 'edit'" placeholder="如：DG-06">
              </label>
              <label>
                <span>排序（小值优先）</span>
                <input v-model.number="form.sortNo" type="number" min="0" placeholder="0">
              </label>
            </div>
            <div class="row2">
              <label>
                <span>副本名称 *（不超过 64 字）</span>
                <input v-model.trim="form.name" type="text" maxlength="64" placeholder="如：苦情树下">
              </label>
              <label>
                <span>首领名称 *（不超过 64 字）</span>
                <input v-model.trim="form.bossName" type="text" maxlength="64" placeholder="如：心魔·红红">
              </label>
            </div>
            <label>
              <span>副标题 / 一句话说明（不超过 128 字）</span>
              <input v-model.trim="form.subtitle" type="text" maxlength="128" placeholder="副本卡上的副标题">
            </label>
            <label>
              <span>副本详情（不超过 500 字）</span>
              <textarea v-model.trim="form.description" rows="3" maxlength="500" placeholder="秘境背景与首领来由"></textarea>
            </label>
            <div class="row3">
              <label>
                <span>首领血量 *</span>
                <input v-model.number="form.bossHp" type="number" min="1" placeholder="180">
              </label>
              <label>
                <span>首领攻击 *</span>
                <input v-model.number="form.bossAtk" type="number" min="1" placeholder="10">
              </label>
              <label>
                <span>每日次数 *（1 - 20）</span>
                <input v-model.number="form.dailyLimit" type="number" min="1" max="20" placeholder="3">
              </label>
            </div>
            <div class="row3">
              <label>
                <span>修为门槛</span>
                <input v-model.number="form.minCultivation" type="number" min="0" placeholder="0">
              </label>
              <label>
                <span>奖励情绪值</span>
                <input v-model.number="form.rewardEmotion" type="number" min="0" placeholder="60">
              </label>
              <label>
                <span>奖励修为</span>
                <input v-model.number="form.rewardCultivation" type="number" min="0" placeholder="20">
              </label>
            </div>
            <div class="row3">
              <label>
                <span>首领图标（emoji）</span>
                <input v-model.trim="form.bossGlyph" type="text" maxlength="8" placeholder="如：🧵">
              </label>
              <label>
                <span>副本主色（#RRGGBB）</span>
                <input v-model.trim="form.bossColor" type="text" maxlength="16" placeholder="如 #ff5c7a">
              </label>
              <label>
                <span>状态</span>
                <select v-model.number="form.status" class="shp-select wide">
                  <option :value="1">开放</option>
                  <option :value="0">关闭</option>
                </select>
              </label>
            </div>
            <label>
              <span>首领立绘路径（填了优先于 emoji）</span>
              <input v-model.trim="form.bossIcon" type="text" maxlength="255" placeholder="/avatars/tushan-honghong.jpg">
            </label>
            <p class="au-edit-hint">
              战力求参考：玩家气血 = 140 + 修为/3（上限 400）、攻击 = 26 + 修为/25（上限 71）；
              首领每回合狂怒 +8%（上限 2.5 倍），血量与攻击设得越高越难。
            </p>
          </div>

          <p v-if="formError" class="shp-form-error">{{ formError }}</p>

          <footer>
            <button class="shp-btn" @click="closeModal">取消</button>
            <button class="shp-btn primary" :disabled="saving" @click="save">
              {{ saving ? '保存中 …' : '保存' }}
            </button>
          </footer>
        </div>
      </div>
    </Transition>
  </div>
</template>

<script setup>
import { inject, onMounted, reactive, ref } from 'vue'
import {
  adminDungeons, adminCreateDungeon, adminUpdateDungeon,
  adminDungeonStatus, adminDeleteDungeon, adminDungeonRecords
} from '../../api/admin.js'

const adminReload = inject('adminReload', () => {})

const view = ref('list')
const allDungeons = ref([])

function switchView(v) {
  view.value = v
  if (v === 'list') {
    loadList()
  } else {
    loadRecords()
    loadAllDungeons()
  }
}

/* ==================== 副本管理 ==================== */
const keyword = ref('')
const submittedKeyword = ref('')
const filterStatus = ref(-1)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const pages = ref(1)
const loading = ref(false)
const loadError = ref('')

async function loadList() {
  loading.value = true
  loadError.value = ''
  try {
    const data = await adminDungeons({
      keyword: submittedKeyword.value,
      status: filterStatus.value,
      page: page.value,
      size: 10
    })
    rows.value = data.list || []
    total.value = data.total || 0
    pages.value = data.pages || 1
  } catch (e) {
    loadError.value = (e && e.message) || '加载失败'
    rows.value = []
  } finally {
    loading.value = false
  }
}

function search() {
  submittedKeyword.value = keyword.value
  page.value = 1
  loadList()
}
function resetFilter() {
  keyword.value = ''
  submittedKeyword.value = ''
  filterStatus.value = -1
  page.value = 1
  loadList()
}
function goPage(p) {
  page.value = p
  loadList()
}

async function toggleStatus(r) {
  const next = r.status === 1 ? 0 : 1
  try {
    await adminDungeonStatus(r.id, next)
    adminReload()
    loadList()
  } catch (e) {
    alert((e && e.message) || '操作失败')
  }
}

async function removeRow(r) {
  if (!window.confirm(`确定删除副本「${r.name}」吗？已有对战记录时会被拒绝。`)) {
    return
  }
  try {
    await adminDeleteDungeon(r.id)
    adminReload()
    loadList()
  } catch (e) {
    alert((e && e.message) || '删除失败')
  }
}

/* ===== 弹窗（新增 / 编辑） ===== */
const modal = ref('')
const saving = ref(false)
const formError = ref('')
const targetId = ref(null)
const emptyForm = () => ({
  code: '', name: '', subtitle: '', description: '',
  bossName: '', bossGlyph: '👹', bossIcon: '', bossColor: '#ff5c7a',
  bossHp: 180, bossAtk: 10, minCultivation: 0,
  rewardEmotion: 60, rewardCultivation: 20, dailyLimit: 3,
  sortNo: 0, status: 1
})
const form = reactive(emptyForm())

function openCreate() {
  Object.assign(form, emptyForm())
  targetId.value = null
  formError.value = ''
  modal.value = 'create'
}

function openEdit(r) {
  Object.assign(form, {
    code: r.code || '',
    name: r.name || '',
    subtitle: r.subtitle || '',
    description: r.description || '',
    bossName: r.bossName || '',
    bossGlyph: r.bossGlyph || '',
    bossIcon: r.bossIcon || '',
    bossColor: r.bossColor || '',
    bossHp: r.bossHp ?? 180,
    bossAtk: r.bossAtk ?? 10,
    minCultivation: r.minCultivation ?? 0,
    rewardEmotion: r.rewardEmotion ?? 60,
    rewardCultivation: r.rewardCultivation ?? 20,
    dailyLimit: r.dailyLimit ?? 3,
    sortNo: r.sortNo ?? 0,
    status: r.status ?? 1
  })
  targetId.value = r.id
  formError.value = ''
  modal.value = 'edit'
}

function closeModal() {
  modal.value = ''
}

async function save() {
  formError.value = ''
  if (!form.code || !form.name || !form.bossName) {
    formError.value = '请填写副本编码、副本名称和首领名称'
    return
  }
  saving.value = true
  try {
    const payload = { ...form }
    if (modal.value === 'create') {
      await adminCreateDungeon(payload)
    } else {
      await adminUpdateDungeon(targetId.value, payload)
    }
    modal.value = ''
    adminReload()
    loadList()
  } catch (e) {
    formError.value = (e && e.message) || '保存失败'
  } finally {
    saving.value = false
  }
}

/* ==================== 对战记录 ==================== */
const filterResult = ref(-1)
const filterDungeonId = ref(0)
const records = ref([])
const recTotal = ref(0)
const recPage = ref(1)
const recPages = ref(1)
const recLoading = ref(false)
const recError = ref('')

async function loadRecords() {
  recLoading.value = true
  recError.value = ''
  try {
    const data = await adminDungeonRecords({
      status: filterResult.value,
      dungeonId: filterDungeonId.value || undefined,
      page: recPage.value,
      size: 10
    })
    records.value = data.list || []
    recTotal.value = data.total || 0
    recPages.value = data.pages || 1
  } catch (e) {
    recError.value = (e && e.message) || '加载失败'
    records.value = []
  } finally {
    recLoading.value = false
  }
}

async function loadAllDungeons() {
  try {
    const data = await adminDungeons({ page: 1, size: 50 })
    allDungeons.value = data.list || []
  } catch {
    allDungeons.value = []
  }
}

function goRecPage(p) {
  recPage.value = p
  loadRecords()
}

/* ===== 展示辅助 ===== */
function resultClass(s) {
  return s === 2 ? 'on' : s === 3 ? 'off' : 'used'
}
function tint(color) {
  return color ? `radial-gradient(circle at 50% 35%, ${color}55, rgba(42,17,32,.9) 75%)` : 'rgba(42,17,32,.9)'
}
function fmtTime(t) {
  if (!t) return '—'
  return String(t).replace('T', ' ').slice(0, 16)
}

onMounted(loadList)
</script>

<style scoped>
/* 复用 AdminShop.vue 的 .shp-* 通用样式（scoped 需要在此重复声明） */
.shp-panel{
  background:var(--panel);border:1px solid var(--panel-line);
  border-radius:var(--radius);padding:18px;
}
.shp-seg{display:flex;gap:8px;align-items:center}
.shp-flex{flex:1}
.seg{
  height:32px;padding:0 16px;border-radius:999px;cursor:pointer;
  background:transparent;border:1px solid var(--panel-line);
  color:var(--muted);font-size:13px;letter-spacing:1px;transition:.2s;
}
.seg em{
  font-style:normal;font-size:11px;margin-left:6px;color:var(--gold);
  font-variant-numeric:tabular-nums;
}
.seg:hover{border-color:var(--pink);color:var(--pink)}
.seg.active{color:var(--pink);border-color:transparent;background:rgba(255,158,181,.16)}
.shp-toolbar{display:flex;gap:10px;align-items:center;flex-wrap:wrap;margin-top:14px}
.shp-input,.shp-select{
  height:36px;padding:0 12px;border-radius:10px;
  background:rgba(28,13,22,.55);border:1px solid var(--panel-line);
  color:var(--text);font-size:13px;outline:none;transition:.2s;
  font-family:inherit;
}
.shp-input{width:230px}
.shp-select{min-width:110px}
.shp-select.wide{min-width:0;width:100%}
.shp-input:focus,.shp-select:focus{border-color:var(--pink)}
.shp-btn{
  height:36px;padding:0 16px;border-radius:10px;cursor:pointer;
  background:transparent;border:1px solid var(--panel-line);
  color:var(--muted);font-size:13px;letter-spacing:1px;transition:.2s;
}
.shp-btn:hover:not(:disabled){border-color:var(--pink);color:var(--pink)}
.shp-btn:disabled{opacity:.45;cursor:not-allowed}
.shp-btn.primary{border-color:transparent;background:rgba(255,158,181,.16);color:var(--pink)}
.shp-btn.gold{border-color:transparent;background:linear-gradient(135deg,var(--gold-2),var(--gold));color:#451020;font-weight:700}
.shp-table-wrap{margin-top:14px;overflow-x:auto}
.shp-table{width:100%;border-collapse:collapse;font-size:13px;min-width:880px}
.shp-table th{
  text-align:left;padding:10px 10px;color:var(--muted);font-weight:600;
  letter-spacing:1px;border-bottom:1px solid var(--panel-line);white-space:nowrap;
}
.shp-table td{padding:11px 10px;border-bottom:1px solid rgba(255,178,199,.1);vertical-align:middle}
.shp-table tbody tr:hover{background:rgba(255,240,244,.04)}
.th-ops{text-align:right}
.shp-name{display:flex;align-items:center;gap:10px}
.shp-name.slim{gap:8px}
.shp-name b{display:block;color:var(--text)}
.shp-name i{
  font-style:normal;font-size:11px;color:var(--muted);
  display:block;max-width:260px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;
}
.shp-glyph{
  width:34px;height:34px;flex:none;border-radius:50%;display:grid;place-items:center;font-size:15px;
  border:1px solid rgba(255,217,160,.4);
  overflow:hidden;
}
.shp-glyph img{width:100%;height:100%;object-fit:cover;display:block}
.shp-glyph.sm{width:28px;height:28px;font-size:13px}
.num{font-variant-numeric:tabular-nums;color:var(--text);white-space:nowrap}
.num .sub{display:block;font-style:normal;font-size:10.5px;color:var(--muted);margin-top:2px}
.who{color:var(--text)}
.time{color:var(--muted);font-size:12px;white-space:nowrap}
.shp-status{font-size:11.5px;padding:3px 10px;border-radius:999px;white-space:nowrap}
.shp-status.on{color:var(--ok);background:rgba(95,224,168,.12);border:1px solid rgba(95,224,168,.35)}
.shp-status.off{color:var(--danger);background:rgba(255,77,109,.1);border:1px solid rgba(255,77,109,.35)}
.shp-status.used{color:var(--gold);background:rgba(255,217,160,.12);border:1px solid rgba(255,217,160,.35)}
.ops{text-align:right;white-space:nowrap}
.op{
  background:transparent;border:1px solid var(--panel-line);border-radius:8px;
  height:26px;padding:0 10px;margin-left:6px;cursor:pointer;
  color:var(--muted);font-size:12px;transition:.2s;
}
.op:hover:not(:disabled){border-color:var(--pink);color:var(--pink)}
.op.danger:hover:not(:disabled){border-color:var(--danger);color:var(--danger)}
.shp-empty{text-align:center;color:var(--muted);padding:36px 0 !important}
.shp-empty.err{color:var(--danger)}
.shp-pager{
  display:flex;align-items:center;justify-content:flex-end;gap:10px;
  margin-top:14px;color:var(--muted);font-size:12.5px;
}
.shp-modal-mask{
  position:fixed;inset:0;z-index:30;
  background:rgba(12,4,9,.66);backdrop-filter:blur(4px);
  display:flex;align-items:center;justify-content:center;padding:20px;
}
.shp-modal{
  width:min(680px, 100%);max-height:88vh;overflow:auto;
  background:var(--bg-2);border:1px solid var(--panel-line);
  border-radius:var(--radius);box-shadow:var(--shadow);padding:20px 22px;
}
.shp-modal header{display:flex;align-items:center;justify-content:space-between}
.shp-modal h3{font-size:16px;letter-spacing:2px;color:var(--text)}
.shp-close{
  background:transparent;border:0;color:var(--muted);cursor:pointer;font-size:15px;
}
.shp-close:hover{color:var(--danger)}
.shp-form{margin-top:16px;display:flex;flex-direction:column;gap:13px}
.shp-form label{display:flex;flex-direction:column;gap:6px;flex:1}
.shp-form label > span{font-size:12px;color:var(--muted);letter-spacing:1px}
.shp-form input,.shp-form textarea{
  padding:9px 12px;border-radius:10px;
  background:rgba(28,13,22,.55);border:1px solid var(--panel-line);
  color:var(--text);font-size:13px;outline:none;transition:.2s;
  font-family:inherit;resize:vertical;
}
.shp-form input:focus,.shp-form textarea:focus{border-color:var(--pink)}
.shp-form input:disabled{opacity:.55;cursor:not-allowed}
.row2{display:flex;gap:12px}
.row3{display:flex;gap:12px}
.au-edit-hint{
  font-size:11.5px;color:var(--gold);
  background:rgba(255,217,160,.08);border:1px dashed rgba(255,217,160,.4);
  border-radius:10px;padding:8px 12px;
}
.shp-form-error{
  margin-top:12px;font-size:12.5px;color:var(--danger);
  background:rgba(255,77,109,.1);border:1px solid rgba(255,77,109,.35);
  border-radius:10px;padding:8px 12px;
}
.shp-modal footer{
  margin-top:18px;display:flex;justify-content:flex-end;gap:10px;
}
.fade-enter-active,.fade-leave-active{transition:opacity .2s}
.fade-enter-from,.fade-leave-to{opacity:0}
@media (max-width:720px){
  .row2,.row3{flex-direction:column}
}
</style>
