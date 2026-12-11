// 后台管理接口层：独立登录态（ss_admin_token），与前台用户登录互不影响
// 请求层逻辑与 http.js 一致，仅 token / session 存储键不同
import { ref } from 'vue'

const BASE = '/api'
const TOKEN_KEY = 'ss_admin_token'
const SESSION_KEY = 'ss_admin_session'

function readAvatar() {
  try {
    const s = JSON.parse(localStorage.getItem(SESSION_KEY))
    return (s && s.avatar) || ''
  } catch { return '' }
}

/** 当前管理员头像（模块级共享响应式）：后台顶栏即时刷新 */
export const adminAvatar = ref(readAvatar())

export function adminGetToken() {
  return localStorage.getItem(TOKEN_KEY)
}

export function adminGetSession() {
  try { return JSON.parse(localStorage.getItem(SESSION_KEY)) } catch { return null }
}

export function adminSetSession(token, username, nickname, avatar) {
  const av = avatar || ''
  localStorage.setItem(TOKEN_KEY, token)
  localStorage.setItem(SESSION_KEY, JSON.stringify({ username, nickname: nickname || username, avatar: av }))
  adminAvatar.value = av
}

/** 仅同步头像到已有管理员会话（登录态校验后拉取最新头像时用） */
export function adminSaveAvatar(avatar) {
  const av = avatar || ''
  try {
    const s = JSON.parse(localStorage.getItem(SESSION_KEY))
    if (s) {
      s.avatar = av
      localStorage.setItem(SESSION_KEY, JSON.stringify(s))
    }
  } catch { /* 忽略 */ }
  adminAvatar.value = av
}

export function adminClearSession() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(SESSION_KEY)
  adminAvatar.value = ''
}

function buildQuery(params) {
  if (!params) return ''
  const qs = new URLSearchParams()
  Object.entries(params).forEach(([k, v]) => {
    if (v === undefined || v === null || v === '') return
    qs.append(k, v)
  })
  const s = qs.toString()
  return s ? '?' + s : ''
}

async function request(method, path, { body, params } = {}) {
  const token = adminGetToken()
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = 'Bearer ' + token

  const res = await fetch(BASE + path + buildQuery(params), {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined
  })

  let data = {}
  try {
    data = await res.json()
  } catch {
    /* 忽略空响应 / 非 JSON 响应 */
  }

  if (!res.ok || (data && data.code !== undefined && data.code !== 0)) {
    const err = new Error((data && data.message) || '请求失败，请确认后端服务已启动')
    err.code = (data && data.code) || res.status
    throw err
  }
  return data
}

/* ===== 管理员登录态 ===== */

/** 管理员登录（仅登录，无注册） */
export async function adminLogin(username, password) {
  const res = await request('POST', '/admin/auth/login', { body: { username, password } })
  const { token, username: un, nickname, avatar } = res.data
  adminSetSession(token, un, nickname, avatar)
  return res.data
}

/** 校验管理员登录态，失败返回 null */
export async function adminMe() {
  try {
    const res = await request('GET', '/admin/auth/me')
    if (res && res.data) adminSaveAvatar(res.data.avatar)
    return res.data
  } catch {
    return null
  }
}

/** 退出后台 */
export function adminLogout() {
  try { request('POST', '/admin/auth/logout') } catch { /* 忽略网络错误 */ }
  adminClearSession()
}

/* ===== 数据概览 ===== */

/** 档案 / 分类 / 浏览量 / 检索统计 */
export async function adminOverview() {
  const res = await request('GET', '/admin/overview')
  return res.data
}

/* ===== 档案管理（首页「涂山人物志」数据） ===== */

/**
 * 档案列表（含下架数据）
 * @param {object} p { keyword, categoryId, status(-1 全部/1 上架/0 下架), page, size }
 */
export async function adminEntries(p = {}) {
  const res = await request('GET', '/admin/entries', { params: p })
  return res.data
}

/** 新增档案 */
export async function adminCreateEntry(entry) {
  const res = await request('POST', '/admin/entries', { body: entry })
  return res.data
}

/** 修改档案 */
export async function adminUpdateEntry(id, entry) {
  const res = await request('PUT', `/admin/entries/${id}`, { body: entry })
  return res.data
}

/** 上架 / 下架 */
export async function adminEntryStatus(id, status) {
  const res = await request('PUT', `/admin/entries/${id}/status`, { body: { status } })
  return res.data
}

/** 删除档案 */
export async function adminDeleteEntry(id) {
  const res = await request('DELETE', `/admin/entries/${id}`)
  return res.data
}

/* ===== 分类管理（首页导航栏分类筛选数据源） ===== */

/** 分类树（含各分类档案数） */
export async function adminCategoryTree() {
  const res = await request('GET', '/admin/categories/tree')
  return res.data || []
}

/** 新增分类 */
export async function adminCreateCategory(category) {
  const res = await request('POST', '/admin/categories', { body: category })
  return res.data
}

/** 修改分类 */
export async function adminUpdateCategory(id, category) {
  const res = await request('PUT', `/admin/categories/${id}`, { body: category })
  return res.data
}

/** 删除分类（后端有子分类 / 有档案时拒绝） */
export async function adminDeleteCategory(id) {
  const res = await request('DELETE', `/admin/categories/${id}`)
  return res.data
}

/* ===== 账号管理（star_user 增删改查） ===== */

/**
 * 账号列表（不含密码）
 * @param {object} p { keyword, status(-1 全部/1 正常/0 停用), page, size }
 */
export async function adminUsers(p = {}) {
  const res = await request('GET', '/admin/users', { params: p })
  return res.data
}

/** 新增账号（密码明文入库，权限为默认权限 permission=1） */
export async function adminCreateUser(user) {
  const res = await request('POST', '/admin/users', { body: user })
  return res.data
}

/** 修改昵称（账号名不可改） */
export async function adminUpdateUser(id, user) {
  const res = await request('PUT', `/admin/users/${id}`, { body: user })
  return res.data
}

/** 停用 / 启用（管理员权限账号不允许停用） */
export async function adminUserStatus(id, status) {
  const res = await request('PUT', `/admin/users/${id}/status`, { body: { status } })
  return res.data
}

/** 重置密码 */
export async function adminUserPassword(id, password) {
  const res = await request('PUT', `/admin/users/${id}/password`, { body: { password } })
  return res.data
}

/** 删除账号（管理员权限账号不允许删除；后端同时清理任务记录与情绪值） */
export async function adminDeleteUser(id) {
  const res = await request('DELETE', `/admin/users/${id}`)
  return res.data
}

/* ===== 任务管理（首页「红线仙任务」告示板数据） ===== */
/**
 * 任务列表（含下架数据）
 * @param {object} p { keyword, difficulty(-1 全部/1 轻缘/2 深缘/3 宿缘), status(-1 全部/1 可接取/0 下架), page, size }
 */
export async function adminTasks(p = {}) {
  const res = await request('GET', '/admin/tasks', { params: p })
  return res.data
}

/** 新增任务 */
export async function adminCreateTask(task) {
  const res = await request('POST', '/admin/tasks', { body: task })
  return res.data
}

/** 修改任务 */
export async function adminUpdateTask(id, task) {
  const res = await request('PUT', `/admin/tasks/${id}`, { body: task })
  return res.data
}

/** 上架（可接取）/ 下架 */
export async function adminTaskStatus(id, status) {
  const res = await request('PUT', `/admin/tasks/${id}/status`, { body: { status } })
  return res.data
}

/** 删除任务（已有接取记录时后端拒绝） */
export async function adminDeleteTask(id) {
  const res = await request('DELETE', `/admin/tasks/${id}`)
  return res.data
}

/* ===== 商店管理（首页「兑换商店」数据） ===== */

/**
 * 商品列表（含下架数据）
 * @param {object} p { keyword, category(''/fabao/danyao/gongfa), status(-1 全部/1 上架/0 下架), page, size }
 */
export async function adminShopItems(p = {}) {
  const res = await request('GET', '/admin/shop/items', { params: p })
  return res.data
}

/** 新增商品 */
export async function adminCreateShopItem(item) {
  const res = await request('POST', '/admin/shop/items', { body: item })
  return res.data
}

/** 修改商品 */
export async function adminUpdateShopItem(id, item) {
  const res = await request('PUT', `/admin/shop/items/${id}`, { body: item })
  return res.data
}

/** 上架 / 下架 */
export async function adminShopItemStatus(id, status) {
  const res = await request('PUT', `/admin/shop/items/${id}/status`, { body: { status } })
  return res.data
}

/** 删除商品（已有兑换记录时后端拒绝） */
export async function adminDeleteShopItem(id) {
  const res = await request('DELETE', `/admin/shop/items/${id}`)
  return res.data
}

/**
 * 兑换记录列表（新纪录在前）
 * @param {object} p { used(-1 全部/1 未使用/2 已服用), itemId, page, size }
 */
export async function adminShopRecords(p = {}) {
  const res = await request('GET', '/admin/shop/records', { params: p })
  return res.data
}

/* ===== 拍卖管理（「涂山拍卖行」拍品数据） ===== */

/**
 * 拍品列表（含下架数据）
 * @param {object} p { keyword, status(-1 全部/1 上架/0 下架), page, size }
 */
export async function adminAuctionLots(p = {}) {
  const res = await request('GET', '/admin/auction/lots', { params: p })
  return res.data
}

/** 新增拍品（创建后立即按场次时长开拍） */
export async function adminCreateAuctionLot(lot) {
  const res = await request('POST', '/admin/auction/lots', { body: lot })
  return res.data
}

/** 修改拍品（当前场次不受影响，下一场起生效） */
export async function adminUpdateAuctionLot(id, lot) {
  const res = await request('PUT', `/admin/auction/lots/${id}`, { body: lot })
  return res.data
}

/** 上架 / 下架（重新上架时场次已过期会自动重开一场） */
export async function adminAuctionLotStatus(id, status) {
  const res = await request('PUT', `/admin/auction/lots/${id}/status`, { body: { status } })
  return res.data
}

/** 删除拍品（已有出价/成交留档时后端拒绝） */
export async function adminDeleteAuctionLot(id) {
  const res = await request('DELETE', `/admin/auction/lots/${id}`)
  return res.data
}

/**
 * 成交 / 流拍纪录列表（新纪录在前）
 * @param {object} p { dealType(-1 全部/1 竞价成交/2 一口价/3 流拍), lotId, page, size }
 */
export async function adminAuctionRecords(p = {}) {
  const res = await request('GET', '/admin/auction/records', { params: p })
  return res.data
}

/* ===== 副本管理（「涂山秘境」副本数据） ===== */

/**
 * 副本列表（含关闭的副本）
 * @param {object} p { keyword, status(-1 全部/1 开放/0 关闭), page, size }
 */
export async function adminDungeons(p = {}) {
  const res = await request('GET', '/admin/dungeon/list', { params: p })
  return res.data
}

/** 新增副本 */
export async function adminCreateDungeon(d) {
  const res = await request('POST', '/admin/dungeon', { body: d })
  return res.data
}

/** 修改副本（编码不可改） */
export async function adminUpdateDungeon(id, d) {
  const res = await request('PUT', `/admin/dungeon/${id}`, { body: d })
  return res.data
}

/** 开放 / 关闭副本 */
export async function adminDungeonStatus(id, status) {
  const res = await request('PUT', `/admin/dungeon/${id}/status`, { body: { status } })
  return res.data
}

/** 删除副本（已有对战记录时后端拒绝） */
export async function adminDeleteDungeon(id) {
  const res = await request('DELETE', `/admin/dungeon/${id}`)
  return res.data
}

/**
 * 对战记录列表（新纪录在前）
 * @param {object} p { status(-1 全部/2 通关/3 阵亡/4 撤退), dungeonId, page, size }
 */
export async function adminDungeonRecords(p = {}) {
  const res = await request('GET', '/admin/dungeon/records', { params: p })
  return res.data
}
