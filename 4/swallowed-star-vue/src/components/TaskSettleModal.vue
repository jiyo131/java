<template>
  <!-- ===== 结缘文书：完成委托时的结算仪式弹窗 ===== -->
  <!-- teleport 到 body：避免被 .rl-zone 的 rise 动画等 transform 祖先影响 fixed 定位 -->
  <teleport to="body">
  <transition name="stl-fade">
    <div
      v-if="data"
      class="stl-mask"
      @click.self="close"
      @keydown.esc.prevent="close"
    >
      <div class="stl-paper" :class="{ 'is-levelup': data.levelUp }" role="dialog" aria-modal="true" aria-label="结缘文书">
        <!-- 迸溅花瓣 -->
        <span
          v-for="p in petals"
          :key="p.id"
          class="stl-petal"
          :style="p.style"
          aria-hidden="true"
        ></span>

        <!-- 红线收线纹样 -->
        <svg class="stl-thread" viewBox="0 0 260 92" fill="none" aria-hidden="true">
          <defs>
            <linearGradient id="stlThreadG" x1="0" y1="0" x2="260" y2="0" gradientUnits="userSpaceOnUse">
              <stop stop-color="#ff5c7a" />
              <stop offset=".55" stop-color="#ff9eb5" />
              <stop offset="1" stop-color="#f7b26b" />
            </linearGradient>
          </defs>
          <path
            class="stl-thread-path"
            d="M8 72 C 52 8, 96 100, 140 46 S 216 4, 252 58"
            stroke="url(#stlThreadG)"
            stroke-width="2.6"
            stroke-linecap="round"
          />
        </svg>

        <!-- 圆满印 -->
        <span class="stl-seal" aria-hidden="true">缘</span>

        <p class="stl-en">TUSHAN <i>·</i> SETTLEMENT SCROLL</p>
        <h3 class="stl-title">结 缘 文 书</h3>

        <!-- 升阶贺词 -->
        <transition name="stl-pop">
          <p v-if="data.levelUp" class="stl-levelup">
            ✦ 阶位提升 ·「{{ data.levelTitle }}」✦
          </p>
        </transition>

        <div class="stl-task">
          <span class="stl-task-glyph" :style="{ '--c': data.task && data.task.color }" aria-hidden="true">
            <img v-if="data.task && data.task.icon" :src="data.task.icon" alt="" @error="$event.target.style.display = 'none'" />
            <template v-else>{{ (data.task && data.task.glyph) || '🧵' }}</template>
          </span>
          <div class="stl-task-text">
            <h4>{{ data.task && data.task.title }}</h4>
            <p>{{ data.task && data.task.client }} 的委托 · {{ data.task && data.task.difficultyText }}</p>
          </div>
        </div>

        <div class="stl-gain">
          <em>情绪值入账</em>
          <b>+{{ shown }}</b>
        </div>

        <div class="stl-remark" v-if="data.remark">
          <span class="stl-block-label">红线仙点评</span>
          <p>{{ data.remark }}</p>
        </div>

        <div class="stl-thanks" v-if="data.clientWord">
          <span class="stl-block-label gold">委托方答谢</span>
          <p>{{ data.clientWord }}</p>
        </div>

        <div class="stl-progress">
          <div class="stl-progress-top">
            <span>情绪值 {{ data.emotion }}</span>
            <span v-if="data.nextThreshold">距「{{ data.nextLevelTitle }}」还差 {{ data.remaining }}</span>
            <span v-else>已至苦情之证</span>
          </div>
          <div class="stl-progress-bar">
            <i :style="{ width: (data.progress || 0) + '%' }"></i>
          </div>
        </div>

        <button class="stl-close" @click="close">收下这份缘</button>
      </div>
    </div>
  </transition>
  </teleport>
</template>

<script setup>
import { onBeforeUnmount, ref, watch } from 'vue'

const props = defineProps({
  /** 结算数据：task / gained / levelUp / levelTitle / remark / clientWord / 情绪值进度 */
  data: { type: Object, default: null }
})
const emit = defineEmits(['close'])

const shown = ref(0)
const petals = ref([])
let rafId = 0
let petalSeed = 0

// 数字从 0 滚动到入账值，强化「结算」的仪式感
watch(
  () => props.data,
  (d) => {
    cancelAnimationFrame(rafId)
    if (!d) return
    const target = d.gained || 0
    const start = performance.now()
    const dur = 820
    const tick = (t) => {
      const p = Math.min(1, (t - start) / dur)
      const eased = 1 - Math.pow(1 - p, 3)
      shown.value = Math.round(target * eased)
      if (p < 1) rafId = requestAnimationFrame(tick)
    }
    shown.value = 0
    rafId = requestAnimationFrame(tick)
    makePetals(d)
  }
)

// 每次开卷随机迸溅 12~16 片花瓣，方向角度全部随机，保证不重样
function makePetals() {
  const count = 12 + Math.floor(Math.random() * 5)
  const list = []
  for (let i = 0; i < count; i++) {
    const deg = (360 / count) * i + Math.random() * 40 - 20
    const dist = 120 + Math.random() * 160
    const size = 10 + Math.random() * 12
    const delay = Math.random() * 0.25
    const hue = ['#ff9eb5', '#ff5c7a', '#ffd9a0', '#ffeef2'][Math.floor(Math.random() * 4)]
    list.push({
      id: ++petalSeed,
      style: {
        '--dx': Math.cos((deg * Math.PI) / 180) * dist + 'px',
        '--dy': Math.sin((deg * Math.PI) / 180) * dist + 'px',
        '--rot': Math.round(Math.random() * 540 - 270) + 'deg',
        width: size + 'px',
        height: size * 1.4 + 'px',
        background: hue,
        animationDelay: delay + 's'
      }
    })
  }
  petals.value = list
}

function close() {
  cancelAnimationFrame(rafId)
  petals.value = []
  emit('close')
}

function onKey(e) {
  if (e.key === 'Escape' && props.data) close()
}
window.addEventListener('keydown', onKey)
onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKey)
  cancelAnimationFrame(rafId)
})
</script>
