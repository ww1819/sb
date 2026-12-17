<template>
  <div class="ft" v-loading="loading">
    <el-empty v-if="!loading && !layout.points.length" :description="emptyText" :image-size="64" />
    <template v-else>
      <div class="ft-legend">
        <span><i class="dot ok"></i>通过/完成</span>
        <span><i class="dot fail"></i>失败/中断</span>
        <span><i class="hollow suspend"></i>挂起</span>
        <span><i class="hollow resume"></i>恢复</span>
        <span><i class="hollow rollback"></i>回跳/重做</span>
        <span><i class="dot run"></i>进行中</span>
        <span><i class="ln solid"></i>正常接续</span>
        <span><i class="ln dash"></i>失败/挂起/回跳</span>
        <span class="hint">悬停看摘要 · 点击下钻 · 图表底拖滑块 / 空白处拖拽平移</span>
      </div>

      <!-- 四象限冻结；自绘横条挂图表视口底（非页面底）；空白处可拖拽 -->
      <div class="ft-viewport">
        <div class="ft-main">
          <div class="ft-freeze-corner">
            <div class="ft-corner-major">大阶段</div>
            <div class="ft-corner-sub">细分域</div>
            <small>图表底横拖 · 已冻结</small>
          </div>

          <div class="ft-freeze-top" @wheel="onTopWheel">
            <div class="ft-freeze-top-inner" :style="topInnerStyle">
              <span
                v-for="t in layout.ticks"
                :key="t.key"
                class="ft-tick"
                :class="{ 'is-dt': t.showTime }"
                :style="{ left: t.xLeft + 'px', width: layout.colW + 'px' }"
              >
                <template v-if="t.showTime">
                  <span class="ft-tick-d">{{ t.day }}</span>
                  <span class="ft-tick-t">{{ t.time }}</span>
                </template>
                <template v-else>{{ t.label }}</template>
              </span>
            </div>
          </div>

          <div class="ft-freeze-left" @wheel="onLeftWheel">
            <div class="ft-freeze-left-inner" :style="leftInnerStyle">
              <div
                v-for="m in layout.majors"
                :key="'mj-' + m.key"
                class="ft-major-band"
                :style="{
                  top: m.y + 'px',
                  height: m.h + 'px',
                  background: m.bg,
                  borderColor: m.border,
                  color: m.border
                }"
              >
                <span class="ft-major-text">{{ m.label }}</span>
              </div>
              <div v-for="row in layout.rows" :key="row.key" class="ft-row" :style="{ height: rowH + 'px' }">
                <div class="ft-major-slot"></div>
                <div class="ft-sub" :style="{ background: row.bg, color: row.fg }">{{ row.subLabel }}</div>
              </div>
            </div>
          </div>

          <div
            class="ft-scroll-viewport"
            :class="{ dragging: panning }"
            ref="viewportRef"
            @scroll="onScroll"
            @wheel="onContentWheel"
            @pointerdown="onPanStart"
          >
            <div class="ft-scroll" :style="scrollStyle" @mouseleave="hideTip">
              <svg
                class="ft-svg"
                :width="layout.canvasW"
                :height="layout.canvasH"
                :viewBox="'0 0 ' + layout.canvasW + ' ' + layout.canvasH"
              >
                <defs>
                  <marker
                    v-for="c in markerColors"
                    :key="'arr-' + c.id"
                    :id="'ft-arr-' + c.id"
                    viewBox="0 0 10 10"
                    refX="8"
                    refY="5"
                    markerWidth="5"
                    markerHeight="5"
                    orient="auto"
                  >
                    <path d="M0,1 L8,5 L0,9 Z" :fill="c.color" />
                  </marker>
                </defs>
                <rect
                  v-for="(row, i) in layout.rows"
                  :key="'bg-' + row.key"
                  :x="0"
                  :y="row.y"
                  :width="layout.canvasW"
                  :height="rowH"
                  :fill="i % 2 === 0 ? '#fff' : '#f8fafc'"
                />
                <line
                  v-for="(row, i) in layout.rows"
                  :key="'hl-' + i"
                  :x1="0"
                  :y1="row.y + rowH"
                  :x2="layout.canvasW"
                  :y2="row.y + rowH"
                  stroke="#e2e8f0"
                  stroke-width="1"
                />
                <!-- 列分隔线画在日期两侧（列边），不穿过日期中心 -->
                <line
                  v-for="(x, i) in layout.colEdges"
                  :key="'vg-' + i"
                  :x1="x"
                  :y1="0"
                  :x2="x"
                  :y2="layout.canvasH"
                  stroke="#e2e8f0"
                  stroke-width="1"
                />
                <path
                  v-for="(ln, i) in layout.lines"
                  :key="'ln-' + i"
                  :d="ln.d"
                  :stroke="ln.color"
                  :stroke-dasharray="ln.dashed ? '5 3' : undefined"
                  :stroke-width="ln.rollback ? 2.4 : 1.6"
                  fill="none"
                  :marker-end="'url(#ft-arr-' + ln.marker + ')'"
                  opacity="0.88"
                />
                <g
                  v-for="p in layout.points"
                  :key="p.id"
                  class="ft-node"
                  :class="{ hl: p.id === highlightId || p.id === selectedId }"
                  @click="onPick(p)"
                  @mouseenter="showTip(p, $event)"
                  @mousemove="showTip(p, $event)"
                  @mouseleave="hideTip"
                >
                  <circle :cx="p.x" :cy="p.y" r="13" :fill="p.color" fill-opacity="0.18" />
                  <circle
                    :cx="p.x"
                    :cy="p.y"
                    :r="p.id === highlightId || p.id === selectedId ? 9 : 8"
                    :fill="p.hollow ? '#fff' : p.color"
                    :stroke="p.hollow ? p.color : '#fff'"
                    :stroke-width="p.hollow ? 2.2 : 2"
                  />
                  <template v-if="p.icon === 'pause'">
                    <rect :x="p.x - 3.5" :y="p.y - 3.5" width="2" height="7" :fill="p.color" />
                    <rect :x="p.x + 1.5" :y="p.y - 3.5" width="2" height="7" :fill="p.color" />
                  </template>
                  <polygon
                    v-else-if="p.icon === 'play'"
                    :points="playPoints(p)"
                    :fill="p.color"
                  />
                  <text
                    v-else-if="p.icon === 'rollback'"
                    :x="p.x"
                    :y="p.y + 4"
                    text-anchor="middle"
                    font-size="12"
                    font-weight="700"
                    :fill="p.color"
                  >↺</text>
                  <text :x="p.x" :y="p.y - 14" text-anchor="middle" class="ft-name" fill="#1a1d23">
                    {{ p.name }}
                  </text>
                  <text
                    v-if="p.badge"
                    :x="p.x"
                    :y="p.y + 22"
                    text-anchor="middle"
                    class="ft-date"
                    :fill="p.color"
                  >{{ p.badge }}</text>
                </g>
              </svg>
              <div v-if="tip.visible" class="ft-tip" :style="{ left: tip.x + 'px', top: tip.y + 'px' }">
                <div class="ft-tip-title">{{ tip.title }}</div>
                <div class="ft-tip-row">{{ tip.time }}</div>
                <div class="ft-tip-row">{{ tip.stage }}</div>
                <div class="ft-tip-row">{{ tip.result }}</div>
                <div v-if="tip.bizNo" class="ft-tip-row mono">{{ tip.bizNo }}</div>
                <div v-if="tip.chain" class="ft-tip-row">{{ tip.chain }}</div>
              </div>
            </div>
          </div>
        </div>

        <!-- 图表视口底常显横条（箭头所指位置；非页面/弹窗底） -->
        <div class="ft-hbar-row">
          <div class="ft-hbar-corner">左右拖</div>
          <div
            class="ft-hbar-track"
            ref="hbarTrackRef"
            role="scrollbar"
            aria-orientation="horizontal"
            :aria-valuenow="Math.round(scrollLeft)"
            @pointerdown="onTrackPointerDown"
          >
            <div
              class="ft-hbar-thumb"
              :style="thumbStyle"
              @pointerdown.stop="onThumbPointerDown"
            ></div>
          </div>
        </div>
      </div>

      <div v-if="selected" class="ft-detail">
        <div class="ft-detail-title">{{ selected.title || selected.stageLabel || '节点' }}</div>
        <div class="muted">
          {{ formatTime(selected.occurred_at) }}
          · {{ selected._majorLabel || '' }} / {{ selected._subLabel || selected.stageLabel || '—' }}
          · {{ selected.resultLabel || selected.result || '—' }}
          <template v-if="selected.attemptNo != null"> · 第{{ selected.attemptNo }}次</template>
          <template v-if="selected.chainNo"> · {{ selected.chainNo }}</template>
        </div>
        <div v-if="selected.bizNo" class="ft-detail-no">{{ selected.bizNo }}</div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

export type FreezeEvent = Record<string, unknown>

type SubDef = {
  key: string
  major: string
  majorLabel: string
  label: string
  bg: string
  fg: string
  border: string
}

type CatKey = 'ok' | 'fail' | 'suspend' | 'resume' | 'rollback' | 'default'

const CAT_CONFIG: Record<
  CatKey,
  { color: string; label: string; hollow: boolean; icon: string | null; lineDashed: boolean }
> = {
  ok: { color: '#1a7f4b', label: '通过', hollow: false, icon: null, lineDashed: false },
  fail: { color: '#c0392b', label: '失败/叫停', hollow: false, icon: null, lineDashed: true },
  suspend: { color: '#b86e00', label: '挂起', hollow: true, icon: 'pause', lineDashed: true },
  resume: { color: '#1a7f4b', label: '恢复', hollow: true, icon: 'play', lineDashed: true },
  rollback: { color: '#6b5b95', label: '回跳/重做', hollow: true, icon: 'rollback', lineDashed: true },
  default: { color: '#2f6fed', label: '进行中', hollow: false, icon: null, lineDashed: false }
}

const markerColors = Object.entries(CAT_CONFIG).map(([id, c]) => ({ id, color: c.color }))

const props = withDefaults(
  defineProps<{
    events?: FreezeEvent[] | null
    loading?: boolean
    emptyText?: string
    highlightId?: string
  }>(),
  {
    events: () => [],
    loading: false,
    emptyText: '暂无采购历程时间点',
    highlightId: ''
  }
)

const emit = defineEmits<{
  (e: 'select', row: FreezeEvent): void
}>()

const viewportRef = ref<HTMLElement | null>(null)
const hbarTrackRef = ref<HTMLElement | null>(null)
const scrollLeft = ref(0)
const scrollTop = ref(0)
const trackW = ref(0)
const panning = ref(false)
let panMoved = false
let suppressClick = false

function playPoints(p: { x: number; y: number }) {
  return `${p.x - 3},${p.y - 4} ${p.x + 4},${p.y} ${p.x - 3},${p.y + 4}`
}

function viewW() {
  return viewportRef.value?.clientWidth || trackW.value || 1
}

function maxScrollX() {
  return Math.max(0, layout.value.canvasW - viewW())
}

function maxScrollY() {
  return Math.max(0, layout.value.canvasH - (viewportRef.value?.clientHeight || 0))
}

function setScrollLeft(next: number) {
  scrollLeft.value = Math.min(maxScrollX(), Math.max(0, next))
}

function setScrollTop(next: number) {
  const y = Math.min(maxScrollY(), Math.max(0, next))
  scrollTop.value = y
  if (viewportRef.value) viewportRef.value.scrollTop = y
}

const thumbStyle = computed(() => {
  const cw = Math.max(layout.value.canvasW, 1)
  const vw = Math.max(viewW(), 1)
  const tw = Math.max(trackW.value, 1)
  const maxX = Math.max(0, cw - vw)
  const ratio = Math.min(1, vw / cw)
  const thumbW = Math.max(40, Math.round(tw * ratio))
  const travel = Math.max(0, tw - thumbW)
  const left = maxX > 0 ? Math.round((scrollLeft.value / maxX) * travel) : 0
  return { width: `${thumbW}px`, transform: `translateX(${left}px)` }
})

function measureTrack() {
  trackW.value = hbarTrackRef.value?.clientWidth || 0
}

function onTrackPointerDown(ev: PointerEvent) {
  const track = hbarTrackRef.value
  if (!track) return
  const rect = track.getBoundingClientRect()
  const tw = rect.width
  const cw = Math.max(layout.value.canvasW, 1)
  const vw = Math.max(viewW(), 1)
  const maxX = Math.max(0, cw - vw)
  const ratio = Math.min(1, vw / cw)
  const thumbW = Math.max(40, Math.round(tw * ratio))
  const travel = Math.max(0, tw - thumbW)
  const clickX = ev.clientX - rect.left
  setScrollLeft(travel > 0 ? ((clickX - thumbW / 2) / travel) * maxX : 0)
}

function onThumbPointerDown(ev: PointerEvent) {
  const track = hbarTrackRef.value
  if (!track) return
  ev.preventDefault()
  const startX = ev.clientX
  const startLeft = scrollLeft.value
  const rect = track.getBoundingClientRect()
  const tw = rect.width
  const cw = Math.max(layout.value.canvasW, 1)
  const vw = Math.max(viewW(), 1)
  const maxX = Math.max(0, cw - vw)
  const ratio = Math.min(1, vw / cw)
  const thumbW = Math.max(40, Math.round(tw * ratio))
  const travel = Math.max(0, tw - thumbW)
  const onMove = (e: PointerEvent) => {
    if (travel <= 0 || maxX <= 0) return
    setScrollLeft(startLeft + ((e.clientX - startX) / travel) * maxX)
  }
  const onUp = () => {
    window.removeEventListener('pointermove', onMove)
    window.removeEventListener('pointerup', onUp)
  }
  window.addEventListener('pointermove', onMove)
  window.addEventListener('pointerup', onUp)
}

let trackRo: ResizeObserver | null = null
function bindTrackRo() {
  trackRo?.disconnect()
  if (typeof ResizeObserver === 'undefined') {
    measureTrack()
    return
  }
  trackRo = new ResizeObserver(() => measureTrack())
  if (hbarTrackRef.value) trackRo.observe(hbarTrackRef.value)
  if (viewportRef.value) trackRo.observe(viewportRef.value)
  measureTrack()
}
onMounted(() => nextTick(bindTrackRo))
onBeforeUnmount(() => {
  trackRo?.disconnect()
  trackRo = null
})

/** 空白处左键拖拽平移；点在节点上保留点击下钻 */
function onPanStart(ev: PointerEvent) {
  if (ev.button !== 0) return
  const t = ev.target as Element | null
  if (t?.closest?.('.ft-node') || t?.closest?.('.ft-tip')) return
  const startX = ev.clientX
  const startY = ev.clientY
  const startLeft = scrollLeft.value
  const startTop = scrollTop.value
  panMoved = false
  panning.value = true
  const onMove = (e: PointerEvent) => {
    const dx = e.clientX - startX
    const dy = e.clientY - startY
    if (!panMoved && Math.abs(dx) + Math.abs(dy) < 4) return
    panMoved = true
    suppressClick = true
    setScrollLeft(startLeft - dx)
    setScrollTop(startTop - dy)
  }
  const onUp = () => {
    panning.value = false
    window.removeEventListener('pointermove', onMove)
    window.removeEventListener('pointerup', onUp)
    if (panMoved) {
      // 拖拽结束吞掉紧随的 click，避免误下钻
      suppressClick = true
      window.setTimeout(() => {
        suppressClick = false
        panMoved = false
      }, 0)
    }
  }
  window.addEventListener('pointermove', onMove)
  window.addEventListener('pointerup', onUp)
}
const selected = ref<FreezeEvent | null>(null)
const selectedId = ref('')
const tip = ref({
  visible: false,
  x: 0,
  y: 0,
  title: '',
  time: '',
  stage: '',
  result: '',
  bizNo: '',
  chain: ''
})
const rowH = 52
const padL = 56
const padR = 56
const colWDay = 108
const colWTime = 128

const FAIL = new Set(['failed_bid', 'rejected', 'cancelled', 'repacked', 'returned', 'fail', 'voided', 'void'])
const SUSPEND = new Set(['suspend', 'suspended'])
const RESUME = new Set(['resume', 'resumed'])
const ROLLBACK = new Set(['rollback', 'reopen', 'repack'])
const OK = new Set([
  'passed',
  'approved',
  'completed',
  'closed',
  'formal',
  'verified',
  'submitted',
  'backfill',
  'converted',
  'awarded'
])

/** 对齐 HTML SUB_STAGES：有采购节点时展示完整细分泳道 */
const SUB_DEFS: SubDef[] = [
  { key: 'apply_draft', major: 'apply', majorLabel: '①申请域', label: '草稿', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'apply_submit', major: 'apply', majorLabel: '①申请域', label: '提交/撤回', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'apply_accept', major: 'apply', majorLabel: '①申请域', label: '受理/打回', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'apply_approval', major: 'apply', majorLabel: '①申请域', label: '会签/审核终态', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'apply_confirm', major: 'apply', majorLabel: '①申请域', label: '申请确认', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'budget_flow', major: 'budget', majorLabel: '①″预算', label: '来源/核验/占用', bg: '#ecfeff', fg: '#0e7490', border: '#0e7490' },
  { key: 'front_research', major: 'front', majorLabel: '①′前端', label: '需求调研', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'front_engineer', major: 'front', majorLabel: '①′前端', label: '工程师/选型', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'front_argue', major: 'front', majorLabel: '①′前端', label: '论证/上会', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'front_submit', major: 'front', majorLabel: '①′前端', label: '需求提报', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' },
  { key: 'bargain_meet', major: 'bargain', majorLabel: '②议价', label: '议价开会', bg: '#fffaf0', fg: '#b86e00', border: '#b86e00' },
  { key: 'bargain_lock', major: 'bargain', majorLabel: '②议价', label: '审核/办结/挂起', bg: '#fffaf0', fg: '#b86e00', border: '#b86e00' },
  { key: 'pack_doc', major: 'pack', majorLabel: '③组包', label: '组包单/重组', bg: '#fffaf0', fg: '#b86e00', border: '#b86e00' },
  { key: 'pack_lock', major: 'pack', majorLabel: '③组包', label: '自查/锁定', bg: '#fffaf0', fg: '#b86e00', border: '#b86e00' },
  { key: 'method_head', major: 'method', majorLabel: '④采购方式', label: '标包头/立案', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_prep', major: 'method', majorLabel: '④采购方式', label: '情形/公示/预审/自查', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_publish', major: 'method', majorLabel: '④采购方式', label: '发布/澄清答疑', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_bidding', major: 'method', majorLabel: '④采购方式', label: '招标中/谈判/挂起', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_open', major: 'method', majorLabel: '④采购方式', label: '开标', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_eval', major: 'method', majorLabel: '④采购方式', label: '评标', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'method_award', major: 'method', majorLabel: '④采购方式', label: '定标/流标废标', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'con_draft', major: 'contract', majorLabel: '⑤合同', label: '合同草案', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  { key: 'con_check', major: 'contract', majorLabel: '⑤合同', label: '自查三段', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  { key: 'con_sign', major: 'contract', majorLabel: '⑤合同', label: '送签', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  { key: 'con_seal', major: 'contract', majorLabel: '⑤合同', label: '盖章', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  { key: 'con_effect', major: 'contract', majorLabel: '⑤合同', label: '生效/付款旁轨', bg: '#f2faf5', fg: '#1a7f4b', border: '#1a7f4b' },
  { key: 'acc_arrive', major: 'accept', majorLabel: '⑥验收', label: '到货初验/开箱', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_install', major: 'accept', majorLabel: '⑥验收', label: '安装/试运行/培训', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'acc_close', major: 'accept', majorLabel: '⑥验收', label: '终验办结', bg: '#f3f7fb', fg: '#3a6ea5', border: '#3a6ea5' },
  { key: 'led_pre', major: 'ledger', majorLabel: '⑦预台账', label: '预台账/卡片/转资', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'led_convert', major: 'ledger', majorLabel: '⑦预台账', label: '转正提交/通过', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'led_entry', major: 'ledger', majorLabel: '⑦预台账', label: '入库完成', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'led_outbound', major: 'ledger', majorLabel: '⑦预台账', label: '出库衔接', bg: '#f8f5fc', fg: '#6b5b95', border: '#6b5b95' },
  { key: 'war_start', major: 'warranty', majorLabel: '⑧质保', label: '质保启动', bg: '#ecfeff', fg: '#0e7490', border: '#0e7490' }
]

const SUB_BY_KEY = Object.fromEntries(SUB_DEFS.map((s) => [s.key, s])) as Record<string, SubDef>
const MAJOR_ORDER = [...new Set(SUB_DEFS.map((s) => s.major))]

/** 内容区仅纵滚；横移由底栏自绘滑块 + transform 负责 */
function onScroll() {
  scrollTop.value = viewportRef.value?.scrollTop || 0
}

/** 冻结顶轴滚轮 → 横移 */
function onTopWheel(ev: WheelEvent) {
  const dx = Math.abs(ev.deltaX) > Math.abs(ev.deltaY) ? ev.deltaX : ev.deltaY
  if (!dx) return
  ev.preventDefault()
  setScrollLeft(scrollLeft.value + dx)
}

/** 内容区：触控板横滑 / Shift+滚轮 → 横移；纵滚交给原生 */
function onContentWheel(ev: WheelEvent) {
  const dx = ev.deltaX || (ev.shiftKey ? ev.deltaY : 0)
  if (!dx) return
  ev.preventDefault()
  setScrollLeft(scrollLeft.value + dx)
}

/** 冻结左侧域滚轮 → 纵滚 */
function onLeftWheel(ev: WheelEvent) {
  const el = viewportRef.value
  if (!el) return
  const dy = Math.abs(ev.deltaY) > Math.abs(ev.deltaX) ? ev.deltaY : ev.deltaX
  if (!dy) return
  ev.preventDefault()
  el.scrollTop += dy
}

function onPick(p: { id: string; raw: FreezeEvent }) {
  if (suppressClick || panMoved) return
  selected.value = p.raw
  selectedId.value = p.id
  emit('select', p.raw)
}

function formatTime(v: unknown) {
  if (v == null || v === '') return '—'
  const s = String(v)
  return s.length >= 16 ? s.slice(0, 16).replace('T', ' ') : s
}

function dayOf(v: unknown) {
  const s = String(v || '')
  return s.length >= 10 ? s.slice(0, 10) : s || '—'
}

function timeOf(v: unknown) {
  const s = String(v || '').replace('T', ' ')
  if (s.length >= 19) return s.slice(11, 19)
  if (s.length >= 16) return s.slice(11, 16)
  return ''
}

function dateTimeOf(v: unknown) {
  const d = dayOf(v)
  const t = timeOf(v)
  return t ? `${d} ${t}` : d
}

function ts(v: unknown) {
  const t = Date.parse(String(v || ''))
  return Number.isFinite(t) ? t : NaN
}

function tipPos(ev: MouseEvent) {
  const host = (ev.currentTarget as Element)?.closest('.ft-scroll') as HTMLElement | null
  if (!host) return { x: 12, y: 12 }
  const rect = host.getBoundingClientRect()
  let x = ev.clientX - rect.left + 14
  let y = ev.clientY - rect.top + 14
  if (x > rect.width - 220) x = Math.max(8, ev.clientX - rect.left - 230)
  if (y > rect.height - 120) y = Math.max(8, ev.clientY - rect.top - 130)
  return { x, y }
}

function showTip(p: { raw: FreezeEvent; badge: string; cat: CatKey }, ev: MouseEvent) {
  const pos = tipPos(ev)
  const r = p.raw
  const cat = CAT_CONFIG[p.cat]
  tip.value = {
    visible: true,
    x: pos.x,
    y: pos.y,
    title: String(r.title || r.stageLabel || '节点'),
    time: formatTime(r.occurred_at),
    stage: `${r._majorLabel || ''} / ${r._subLabel || r.stageLabel || '—'}`,
    result: `${String(r.resultLabel || r.result || '—')}${p.badge ? ` · ${p.badge}` : ''} · ${cat.label}`,
    bizNo: String(r.bizNo || ''),
    chain: r.chainNo ? String(r.chainNo) : ''
  }
}

function hideTip() {
  tip.value.visible = false
}

function resolveCat(n: FreezeEvent): CatKey {
  const result = String(n.result || '').toLowerCase()
  const title = String(n.title || '')
  const eventType = String(n.eventType || n.event_type || n.code || '').toLowerCase()
  if (SUSPEND.has(result) || SUSPEND.has(eventType) || /挂起/.test(title)) return 'suspend'
  if (RESUME.has(result) || RESUME.has(eventType) || /恢复/.test(title)) return 'resume'
  if (ROLLBACK.has(result) || ROLLBACK.has(eventType) || /回跳|重组|重做|重新/.test(title)) return 'rollback'
  if (FAIL.has(result) || /流标|废标|未通过|失败|作废|叫停/.test(title + String(n.resultLabel || ''))) {
    return 'fail'
  }
  if (OK.has(result)) return 'ok'
  if (['in_progress', 'pending', 'draft', 'planning', 'discovered'].includes(result)) return 'default'
  return 'ok'
}

function shortName(n: FreezeEvent): string {
  const t = String(n.title || n.stageLabel || n._subLabel || '节点')
  return t.length > 8 ? t.slice(0, 7) + '…' : t
}

function resolveSubKey(n: FreezeEvent): string {
  const stage = String(n.stage || '')
  const table = String(n.refTable || '')
  const no = String(n.bizNo || '')
  const title = String(n.title || '')
  const result = String(n.result || '')
  const cat = resolveCat(n)
  // 后端已按 HTML 细分码投影时直接落行
  if (SUB_BY_KEY[stage]) return stage

  if (stage === 'demand_research' || (no.startsWith('FS-') && title.includes('调研'))) return 'front_research'
  if (stage === 'engineer_review') return 'front_engineer'
  if (stage === 'argumentation' || stage === 'meeting') return 'front_argue'
  if (stage === 'demand_submit') return 'front_submit'
  if (table === 'purchase_front_stage') {
    if (stage === 'demand_research' || /调研/.test(title)) return 'front_research'
    if (stage === 'engineer_review' || /工程师/.test(title)) return 'front_engineer'
    if (stage === 'argumentation' || /论证/.test(title)) return 'front_argue'
    if (stage === 'demand_submit' || /提报/.test(title)) return 'front_submit'
    return 'front_research'
  }
  if (stage === 'bargain' || no.startsWith('OR-') || table.includes('bargain')) {
    if (cat === 'suspend' || cat === 'resume' || FAIL.has(result) || /未通过|失败|办结|审核/.test(title)) {
      return 'bargain_lock'
    }
    return 'bargain_meet'
  }
  if (stage === 'project') return 'pack_doc'
  if (stage === 'bidding' || no.startsWith('BD-') || table.includes('bidding') || table === 'purchase_bid') {
    if (FAIL.has(result) || /流标|废标|未通过|定标|中标/.test(String(n.resultLabel || title))) return 'method_award'
    if (/开标/.test(title)) return 'method_open'
    if (/评标/.test(title)) return 'method_eval'
    if (/发布|公告|澄清/.test(title)) return 'method_publish'
    return 'method_bidding'
  }
  if (stage === 'contract' || no.startsWith('CT-') || table === 'purchase_contract') {
    if (/付款|payment/i.test(title) || stage === 'payment') return 'con_effect'
    if (/签|章/.test(title)) return 'con_sign'
    return 'con_draft'
  }
  if (stage === 'payment' || no.startsWith('PAY-') || table === 'contract_payment') return 'con_effect'
  if (stage === 'acceptance' || no.startsWith('AC-') || table === 'purchase_acceptance') {
    if (/到货|ARRIVE|初验|开箱/.test(title + no)) return 'acc_arrive'
    if (/安装|试运行/.test(title)) return 'acc_install'
    return 'acc_close'
  }
  if (stage === 'pre_device' || no.startsWith('PD-') || table === 'purchase_pre_device') {
    if (/转正|convert/i.test(title)) return 'led_convert'
    return 'led_pre'
  }
  if (stage === 'entry' || no.startsWith('EN-') || table === 'device_entry') return 'led_entry'
  if (stage === 'issue' || no.startsWith('OB-') || table === 'device_outbound') return 'led_outbound'
  if (stage === 'apply_approve' || /批复|会签|审核终|审核完成/.test(title)) return 'apply_approval'
  if (stage === 'apply' || table === 'purchase_plan' || table === 'sys_doc_change_log') {
    if (/确认/.test(title) || result === 'confirm') return 'apply_confirm'
    if (/打回|退回|受理/.test(title) || result === 'returned' || result === 'accepted') return 'apply_accept'
    if (/提交|撤回/.test(title) || result === 'submitted') return 'apply_submit'
    if (/草稿|创建/.test(title) || result === 'draft') return 'apply_draft'
    if (result === 'approved' || result === 'passed') return 'apply_approval'
    if (/挂起|恢复/.test(title)) return 'apply_approval'
    return 'apply_confirm'
  }
  if (stage === 'pack' || no.startsWith('PKG-') || table === 'purchase_package') {
    return /锁|自查/.test(title) ? 'pack_lock' : 'pack_doc'
  }
  if (no.startsWith('PP-')) return 'apply_confirm'
  if (stage === 'budget') return 'budget_flow'
  if (stage === 'warranty') return 'war_start'
  const fallback: Record<string, string> = {
    apply: 'apply_confirm',
    front: 'front_research',
    bargain: 'bargain_meet',
    pack: 'pack_doc',
    method: 'method_bidding',
    contract: 'con_draft',
    accept: 'acc_close',
    ledger: 'led_pre'
  }
  return fallback[stage] || 'apply_confirm'
}

function isMetaNoise(n: FreezeEvent) {
  const stage = String(n.stage || '')
  const table = String(n.refTable || '')
  if (['repair', 'maintain', 'inspect', 'pm', 'metrology', 'loan', 'inventory', 'adverse', 'scrap', 'in_use'].includes(stage)) {
    return true
  }
  // 链/关联元数据不是业务时间线节点
  if (stage === 'link' || table === 'purchase_biz_chain' || table === 'device_lifecycle_link') return true
  if (table === 'purchase_biz_attempt' && !n.title && !n.bizNo) return true
  return false
}

function majorIndexOf(subKey: string) {
  const def = SUB_BY_KEY[subKey]
  if (!def) return 0
  const i = MAJOR_ORDER.indexOf(def.major)
  return i < 0 ? 0 : i
}

function orthoPath(x1: number, y1: number, x2: number, y2: number) {
  const dy = y2 - y1
  const dx = x2 - x1
  if (Math.abs(dy) < 1) return `M ${x1} ${y1} L ${x2} ${y2}`
  const midX = x1 + dx * 0.5
  const r = Math.min(8, Math.abs(dx) * 0.3, Math.abs(dy) * 0.3)
  if (r < 1) {
    return `M ${x1} ${y1} L ${midX} ${y1} L ${midX} ${y2} L ${x2} ${y2}`
  }
  const sy = dy > 0 ? 1 : -1
  return (
    `M ${x1} ${y1}` +
    ` L ${midX - r} ${y1}` +
    ` Q ${midX} ${y1} ${midX} ${y1 + sy * r}` +
    ` L ${midX} ${y2 - sy * r}` +
    ` Q ${midX} ${y2} ${midX + r} ${y2}` +
    ` L ${x2} ${y2}`
  )
}

function rollbackPath(x1: number, y1: number, x2: number, y2: number) {
  const midX = (x1 + x2) / 2
  const dx = Math.abs(x2 - x1)
  const dy = Math.abs(y2 - y1)
  const arcH = Math.max(28, Math.min(64, dx * 0.22 + dy * 0.22))
  const topY = Math.min(y1, y2) - arcH
  return `M ${x1} ${y1} Q ${midX} ${topY} ${x2} ${y2}`
}

const enriched = computed(() => {
  const list = (props.events || [])
    .filter((n) => !isMetaNoise(n) && Number.isFinite(ts(n.occurred_at)))
    .map((n) => {
      const subKey = resolveSubKey(n)
      const def = SUB_BY_KEY[subKey] || SUB_DEFS[0]
      const cat = resolveCat(n)
      return {
        ...n,
        _subKey: subKey,
        _major: def.major,
        _majorLabel: def.majorLabel,
        _subLabel: def.label,
        _cat: cat,
        _chain: String(n.chainNo || n.chain_no || '') || '_orphan'
      } as FreezeEvent
    })
  return [...list].sort((a, b) => {
    const dt = ts(a.occurred_at) - ts(b.occurred_at)
    if (dt !== 0) return dt
    return String(a._subKey).localeCompare(String(b._subKey))
  })
})

const layout = computed(() => {
  const evs = enriched.value
  // 对齐 HTML：有节点时展示完整 SUB_STAGES，避免草稿/提交等空泳道被裁掉
  const rowsSrc =
    evs.length > 0
      ? SUB_DEFS
      : [{ key: 'apply_confirm', major: 'apply', majorLabel: '①申请域', label: '节点', bg: '#f5f8ff', fg: '#2f6fed', border: '#2f6fed' }]

  const rows: {
    key: string
    subLabel: string
    major: string
    majorLabel: string
    majorEnd: boolean
    y: number
    bg: string
    fg: string
    border: string
  }[] = []
  let i = 0
  while (i < rowsSrc.length) {
    const major = rowsSrc[i].major
    let span = 0
    while (i + span < rowsSrc.length && rowsSrc[i + span].major === major) span++
    for (let j = 0; j < span; j++) {
      const s = rowsSrc[i + j]
      rows.push({
        key: s.key,
        subLabel: s.label,
        major: s.major,
        majorLabel: s.majorLabel,
        majorEnd: j === span - 1,
        y: (i + j) * rowH,
        bg: s.bg,
        fg: s.fg,
        border: s.border
      })
    }
    i += span
  }

  const majors: { key: string; label: string; y: number; h: number; bg: string; border: string }[] = []
  i = 0
  while (i < rows.length) {
    const major = rows[i].major
    let span = 0
    while (i + span < rows.length && rows[i + span].major === major) span++
    const rawLabel = rows[i].majorLabel
    // 短标签保持一行；较长则在数字圈后换行，避免被压成「①申 / 请」
    const label =
      rawLabel.length > 3 && /^[①②③④⑤⑥⑦⑧⑨⑩⑪⑫′″]/.test(rawLabel)
        ? rawLabel.replace(/^(①′|①″|②′|③′|[①②③④⑤⑥⑦⑧⑨⑩])/, '$1\n')
        : rawLabel
    majors.push({
      key: major,
      label,
      y: rows[i].y + 3,
      h: span * rowH - 6,
      bg: rows[i].bg,
      border: rows[i].border
    })
    i += span
  }

  const rowY = new Map(rows.map((r) => [r.key, r.y + rowH / 2]))
  type Tick = {
    key: string
    label: string
    x: number
    xLeft: number
    showTime: boolean
    day: string
    time: string
  }
  type Pt = {
    id: string
    x: number
    y: number
    color: string
    hollow: boolean
    icon: string | null
    cat: CatKey
    badge: string
    name: string
    dateLabel: string
    raw: FreezeEvent
    _chain: string
    _t: number
    _majorIdx: number
    _idx: number
  }
  if (!evs.length || !rows.length) {
    return {
      rows,
      majors,
      ticks: [] as Tick[],
      points: [] as Pt[],
      lines: [] as { d: string; dashed: boolean; color: string; marker: string; rollback: boolean }[],
      colEdges: [] as number[],
      canvasW: 480,
      canvasH: Math.max(rowH, rows.length * rowH),
      colW: colWDay
    }
  }

  // 一节点一列：同日仅 1 事件 → 列头日期；同日多事件 → 每列显示到秒
  const dayCount = new Map<string, number>()
  for (const e of evs) {
    const d = dayOf(e.occurred_at)
    dayCount.set(d, (dayCount.get(d) || 0) + 1)
  }
  const anyMulti = [...dayCount.values()].some((c) => c > 1)
  const colW = anyMulti ? colWTime : colWDay

  const points: Pt[] = evs.map((e, idx) => {
    const sub = String(e._subKey)
    const t = ts(e.occurred_at)
    const day = dayOf(e.occurred_at)
    const showTime = (dayCount.get(day) || 0) > 1
    const x = padL + idx * colW + colW / 2
    const cat = (e._cat as CatKey) || 'ok'
    const cfg = CAT_CONFIG[cat]
    const id = String(e.refId || e.bizNo || `${sub}-${idx}`)
    const att = e.attemptNo != null ? `A${e.attemptNo}` : ''
    return {
      id,
      x,
      y: rowY.get(sub) ?? rowH / 2,
      color: cfg.color,
      hollow: cfg.hollow,
      icon: cfg.icon,
      cat,
      badge: att,
      name: shortName(e),
      dateLabel: '',
      raw: e,
      _chain: String(e._chain),
      _t: t,
      _majorIdx: majorIndexOf(sub),
      _idx: idx,
      _showTime: showTime,
      _day: day,
      _time: timeOf(e.occurred_at)
    } as Pt & { _showTime: boolean; _day: string; _time: string }
  })

  const ticks: Tick[] = points.map((p, idx) => {
    const showTime = (p as Pt & { _showTime?: boolean })._showTime === true
    const day = (p as Pt & { _day?: string })._day || dayOf(p.raw.occurred_at)
    const time = (p as Pt & { _time?: string })._time || timeOf(p.raw.occurred_at)
    const xLeft = padL + idx * colW
    return {
      key: `col-${idx}-${p.id}`,
      label: showTime ? dateTimeOf(p.raw.occurred_at) : day,
      x: p.x,
      xLeft,
      showTime,
      day,
      time
    }
  })

  // 列边（含最右）：竖线落在日期两侧，不穿过日期中心
  const colEdges: number[] = []
  for (let i = 0; i <= points.length; i++) colEdges.push(padL + i * colW)

  const canvasW = Math.ceil(padL + points.length * colW + padR)
  const canvasH = rows.length * rowH

  // 连线：同链时间序（列序即时间序）；阶段回退用弧线
  const lines: { d: string; dashed: boolean; color: string; marker: string; rollback: boolean }[] = []
  const byChain = new Map<string, Pt[]>()
  for (const p of points) {
    const k = p._chain
    if (!byChain.has(k)) byChain.set(k, [])
    byChain.get(k)!.push(p)
  }
  for (const group of byChain.values()) {
    const sorted = [...group].sort((a, b) => a._t - b._t || a._idx - b._idx)
    for (let k = 0; k < sorted.length - 1; k++) {
      const a = sorted[k]
      const b = sorted[k + 1]
      if (b.x + 4 < a.x) continue
      const cfg = CAT_CONFIG[a.cat]
      const stageBack = b._majorIdx < a._majorIdx
      const rollback = stageBack || a.cat === 'rollback' || b.cat === 'rollback'
      const dashed = rollback || cfg.lineDashed || b.cat === 'suspend' || b.cat === 'resume' || b.cat === 'fail'
      const color = rollback ? CAT_CONFIG.rollback.color : cfg.color
      const marker = rollback ? 'rollback' : a.cat
      const d = rollback ? rollbackPath(a.x, a.y, b.x, b.y) : orthoPath(a.x, a.y, b.x, b.y)
      lines.push({ d, dashed, color, marker, rollback })
    }
  }

  return { rows, majors, ticks, points, lines, colEdges, canvasW, canvasH, colW }
})

watch(
  () => layout.value.points.length,
  () => nextTick(bindTrackRo)
)

const topInnerStyle = computed(() => ({
  width: layout.value.canvasW + 'px',
  transform: `translateX(${-scrollLeft.value}px)`
}))
const leftInnerStyle = computed(() => ({
  height: layout.value.canvasH + 'px',
  transform: `translateY(${-scrollTop.value}px)`
}))
/** 纵滚原生；横移 transform 与底栏横条同步 */
const scrollStyle = computed(() => ({
  width: layout.value.canvasW + 'px',
  height: layout.value.canvasH + 'px',
  transform: `translateX(${-scrollLeft.value}px)`
}))

watch(
  () => props.highlightId,
  (id) => {
    if (!id) return
    const hit = layout.value.points.find((p) => p.id === id)
    if (hit) {
      selected.value = hit.raw
      selectedId.value = hit.id
    }
  }
)

watch(
  enriched,
  () => {
    selected.value = null
    selectedId.value = ''
  },
  { deep: true }
)
</script>

<style scoped>
.ft-legend {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 8px;
}
.ft-legend .hint {
  margin-left: auto;
  color: var(--el-text-color-placeholder);
}
.dot {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  margin-right: 4px;
  vertical-align: -1px;
}
.dot.ok {
  background: #1a7f4b;
}
.dot.fail {
  background: #c0392b;
}
.dot.run {
  background: #2f6fed;
}
.hollow {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  margin-right: 4px;
  vertical-align: -1px;
  background: #fff;
  border: 2px solid #b86e00;
  box-sizing: border-box;
}
.hollow.resume {
  border-color: #1a7f4b;
}
.hollow.rollback {
  border-color: #6b5b95;
}
.ln {
  display: inline-block;
  width: 18px;
  height: 0;
  margin-right: 4px;
  vertical-align: 3px;
}
.ln.solid {
  border-top: 2px solid #67c23a;
}
.ln.dash {
  border-top: 2px dashed #c0392b;
}
.ft-viewport {
  --ft-label-w: 220px;
  --ft-top-h: 56px;
  --ft-hbar-h: 22px;
  display: flex;
  flex-direction: column;
  width: 100%;
  height: 560px;
  max-height: min(560px, 72vh);
  min-height: 360px;
  overflow: hidden;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  background: #fff;
  user-select: none;
}
.ft-main {
  position: relative;
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
}
.ft-freeze-corner {
  position: absolute;
  left: 0;
  top: 0;
  width: var(--ft-label-w);
  height: var(--ft-top-h);
  z-index: 6;
  display: grid;
  grid-template-columns: 88px 1fr;
  grid-template-rows: auto auto;
  gap: 0 4px;
  align-content: center;
  background: #eef2f7;
  border-right: 2px solid #cbd5e1;
  border-bottom: 2px solid #cbd5e1;
  padding: 6px 8px;
  font-size: 11px;
  font-weight: 600;
  box-sizing: border-box;
  box-shadow: 2px 2px 4px rgba(0, 0, 0, 0.06);
}
.ft-corner-major,
.ft-corner-sub {
  line-height: 1.2;
}
.ft-freeze-corner small {
  grid-column: 1 / -1;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}
.ft-freeze-top {
  position: absolute;
  left: var(--ft-label-w);
  top: 0;
  right: 0;
  height: var(--ft-top-h);
  z-index: 5;
  overflow: hidden;
  background: #fcfdff;
  border-bottom: 2px solid #cbd5e1;
  box-shadow: 0 2px 5px rgba(0, 0, 0, 0.05);
}
.ft-freeze-top-inner {
  position: relative;
  height: 100%;
  will-change: transform;
}
.ft-tick {
  position: absolute;
  top: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 700;
  color: #475569;
  white-space: nowrap;
  line-height: 1.15;
  text-align: center;
  box-sizing: border-box;
  padding: 0 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  /* 边框在日期两侧（列边），不穿过文字中心；相邻列共用竖线 */
  border-left: 1px solid #cbd5e1;
  background: #fcfdff;
}
.ft-tick:last-child {
  border-right: 1px solid #cbd5e1;
}
.ft-tick.is-dt {
  font-size: 10px;
  white-space: normal;
}
.ft-tick-d,
.ft-tick-t {
  display: block;
  line-height: 1.2;
}
.ft-tick-t {
  font-weight: 600;
  color: #64748b;
  font-variant-numeric: tabular-nums;
}
.ft-freeze-left {
  position: absolute;
  left: 0;
  top: var(--ft-top-h);
  bottom: 0;
  width: var(--ft-label-w);
  z-index: 5;
  overflow: hidden;
  background: #fcfdff;
  border-right: 2px solid #cbd5e1;
  box-shadow: 2px 0 5px rgba(0, 0, 0, 0.05);
}
.ft-freeze-left-inner {
  position: relative;
  will-change: transform;
}
.ft-major-band {
  position: absolute;
  left: 4px;
  width: 80px;
  z-index: 2;
  border: 1.5px solid;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  pointer-events: none;
}
.ft-major-text {
  font-size: 11px;
  font-weight: 700;
  text-align: center;
  line-height: 1.35;
  padding: 4px;
  max-width: 72px;
  white-space: pre-line;
  word-break: keep-all;
}
.ft-row {
  display: grid;
  grid-template-columns: 88px 1fr;
  box-sizing: border-box;
  border-bottom: 1px solid #e2e8f0;
  position: relative;
}
.ft-major-slot {
  width: 88px;
  border-right: 1px solid #e2e8f0;
  box-sizing: border-box;
}
.ft-sub {
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 4px 6px;
  padding: 0 6px;
  font-size: 11px;
  font-weight: 600;
  border-radius: 4px;
  border: 1px solid #e2e8f0;
  box-sizing: border-box;
}
.ft-scroll-viewport {
  position: absolute;
  left: var(--ft-label-w);
  top: var(--ft-top-h);
  right: 0;
  bottom: 0;
  overflow-x: hidden;
  overflow-y: auto;
  background: #fff;
  z-index: 1;
  scrollbar-width: thin;
  cursor: grab;
}
.ft-scroll-viewport.dragging {
  cursor: grabbing;
}
.ft-scroll-viewport.dragging .ft-node {
  pointer-events: none;
}
.ft-scroll {
  position: relative;
  will-change: transform;
}
/* 图表视口底常显横条（flex 文档流，始终贴图表底边） */
.ft-hbar-row {
  flex: 0 0 var(--ft-hbar-h);
  height: var(--ft-hbar-h);
  display: flex;
  align-items: stretch;
  border-top: 1px solid #64748b;
  background: #94a3b8;
  z-index: 8;
}
.ft-hbar-corner {
  flex: 0 0 var(--ft-label-w);
  width: var(--ft-label-w);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 700;
  color: #f8fafc;
  background: #64748b;
  border-right: 2px solid #475569;
  box-sizing: border-box;
}
.ft-hbar-track {
  flex: 1 1 auto;
  position: relative;
  min-width: 0;
  margin: 4px 8px;
  border-radius: 6px;
  background: #e2e8f0;
  box-shadow: inset 0 0 0 1px #64748b;
  cursor: pointer;
}
.ft-hbar-thumb {
  position: absolute;
  top: 2px;
  bottom: 2px;
  left: 0;
  min-width: 40px;
  border-radius: 5px;
  background: #1e293b;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.3);
  cursor: grab;
}
.ft-hbar-thumb:active {
  cursor: grabbing;
  background: #0f172a;
}
.ft-tip {
  position: absolute;
  z-index: 20;
  min-width: 180px;
  max-width: 260px;
  padding: 8px 10px;
  border-radius: 6px;
  background: rgba(48, 49, 51, 0.94);
  color: #fff;
  font-size: 12px;
  line-height: 1.45;
  pointer-events: none;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.18);
}
.ft-tip-title {
  font-weight: 600;
  margin-bottom: 4px;
}
.ft-tip-row {
  opacity: 0.92;
}
.ft-tip-row.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  color: #a0cfff;
}
.ft-svg {
  display: block;
}
.ft-node {
  cursor: pointer;
}
.ft-node:hover circle {
  filter: brightness(1.06);
}
.ft-name {
  font-size: 9.5px;
  font-weight: 600;
  pointer-events: none;
}
.ft-date {
  font-size: 9.5px;
  font-weight: 500;
  pointer-events: none;
}
.ft-detail {
  margin-top: 10px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-fill-color-blank);
}
.ft-detail-title {
  font-weight: 600;
  font-size: 13px;
  margin-bottom: 4px;
}
.ft-detail-no {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-color-primary);
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
