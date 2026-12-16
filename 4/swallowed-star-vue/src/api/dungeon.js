// 副本对战接口（对应后端 DungeonController）：战斗结算在服务端，前端只发招式名
import { request } from './http.js'

/** 秘境面板：战力 + 副本列表（剩余次数 / 解锁状态）+ 最近战绩 */
export async function fetchDungeon() {
  const res = await request('GET', '/dungeon')
  return res.data
}

/** 查询最近一场进行中的对战，用于刷新后恢复 */
export async function fetchActiveDungeon() {
  const res = await request('GET', '/dungeon/run/active')
  return res.data
}

/** 踏入秘境，创建一场对战 */
export async function startDungeon(dungeonId) {
  const res = await request('POST', `/dungeon/${dungeonId}/start`)
  return res.data
}

/** 出一招：attack 攻击 / guard 御守 / power 全力一击 */
export async function actDungeon(runId, action) {
  const res = await request('POST', `/dungeon/run/${runId}/act`, { body: { action } })
  return res.data
}

/** 使用商店物品（消耗一条兑换记录，并占用一个回合） */
export async function useDungeonItem(runId, recordId) {
  const res = await request('POST', `/dungeon/run/${runId}/use/${recordId}`)
  return res.data
}

/** 撤退（本场记为撤退，次数不返还） */
export async function fleeDungeon(runId) {
  const res = await request('POST', `/dungeon/run/${runId}/flee`)
  return res.data
}
