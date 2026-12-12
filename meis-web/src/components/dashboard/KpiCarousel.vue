<template>
  <div
    class="kpi-carousel"
    @mouseenter="hoverPaused = true"
    @mouseleave="hoverPaused = false"
  >
    <button
      v-if="canSlide"
      type="button"
      class="kpi-nav kpi-nav--prev"
      aria-label="上一张"
      @click="go(-1)"
    >
      <el-icon :size="22"><ArrowLeft /></el-icon>
    </button>

    <div
      ref="viewportRef"
      class="kpi-viewport"
      :class="{ 'is-swipeable': canSlide }"
      @pointerdown="onPointerDown"
      @pointermove="onPointerMove"
      @pointerup="onPointerUp"
      @pointercancel="onPointerUp"
    >
      <div
        class="kpi-track"
        :style="trackStyle"
        @transitionend="onTrackTransitionEnd"
      >
        <div
          v-for="(item, idx) in loopItems"
          :key="`${item.key}-${idx}`"
          class="kpi-item"
          :style="itemStyle"
        >
          <StatCard
            :title="item.title"
            :prefix="item.prefix"
            :unit="item.unit"
            :value="item.value"
            :icon="item.icon"
            :color="item.color"
            :bg-color="item.bgColor"
            :hint="item.hint"
          />
        </div>
      </div>
    </div>

    <button
      v-if="canSlide"
      type="button"
      class="kpi-nav kpi-nav--next"
      aria-label="下一张"
      @click="go(1)"
    >
      <el-icon :size="22"><ArrowRight /></el-icon>
    </button>
  </div>
</template>

<script setup lang="ts">
import {
  computed,
  nextTick,
  onActivated,
  onDeactivated,
  onMounted,
  onUnmounted,
  ref,
  watch,
  type Component,
  type CSSProperties
} from 'vue'
import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import StatCard from '@/components/dashboard/StatCard.vue'

export interface KpiCarouselItem {
  key: string
  title: string
  value: number | string
  icon: Component
  prefix?: string
  unit?: string
  color?: string
  bgColor?: string
  hint?: string
}

/** 视口同时可见张数 */
const VISIBLE = 6
const ROTATE_MS = 8000
const SWIPE_THRESHOLD = 48
const GAP_PX = 12

const props = defineProps<{
  items: KpiCarouselItem[]
}>()

const viewportRef = ref<HTMLElement | null>(null)
const viewportWidth = ref(0)
/** 当前偏移（张）；可达 items.length（落在克隆区，过渡结束后无缝跳回 0） */
const offset = ref(0)
const hoverPaused = ref(false)
const dragOffsetPx = ref(0)
const dragging = ref(false)
const animating = ref(false)
const jumpInstant = ref(false)

let rotateTimer: ReturnType<typeof setInterval> | null = null
let pointerId: number | null = null
let startX = 0
let resizeObserver: ResizeObserver | null = null

const itemCount = computed(() => props.items.length)
const canSlide = computed(() => itemCount.value > VISIBLE)

/** 末尾克隆前 VISIBLE 张，实现向前无缝循环 */
const loopItems = computed(() => {
  const list = props.items
  if (!list.length) return [] as KpiCarouselItem[]
  if (!canSlide.value) return list
  return [...list, ...list.slice(0, VISIBLE)]
})

const cardWidthPx = computed(() => {
  const w = viewportWidth.value
  if (w <= 0) return 0
  return (w - GAP_PX * (VISIBLE - 1)) / VISIBLE
})

/** 每滑一张：卡宽 + 间距 */
const stepPx = computed(() => cardWidthPx.value + GAP_PX)

const itemStyle = computed<CSSProperties>(() => ({
  width: cardWidthPx.value > 0 ? `${cardWidthPx.value}px` : `calc((100% - ${(VISIBLE - 1) * GAP_PX}px) / ${VISIBLE})`,
  flex: '0 0 auto'
}))

const trackStyle = computed<CSSProperties>(() => {
  const x = -offset.value * stepPx.value + (dragging.value ? dragOffsetPx.value : 0)
  return {
    transform: `translateX(${x}px)`,
    transition: jumpInstant.value || dragging.value ? 'none' : 'transform 0.35s ease',
    gap: `${GAP_PX}px`
  }
})

function measure() {
  viewportWidth.value = viewportRef.value?.clientWidth ?? 0
}

function go(delta: number) {
  if (!canSlide.value || animating.value || stepPx.value <= 0) return
  if (delta > 0) {
    animating.value = true
    offset.value += 1
    return
  }
  if (offset.value === 0) {
    jumpInstant.value = true
    offset.value = itemCount.value
    void nextTick(() => {
      void viewportRef.value?.offsetWidth
      jumpInstant.value = false
      animating.value = true
      offset.value = itemCount.value - 1
    })
    return
  }
  animating.value = true
  offset.value -= 1
}

function onTrackTransitionEnd(e: TransitionEvent) {
  if (e.target !== e.currentTarget) return
  if (e.propertyName && e.propertyName !== 'transform') return
  if (offset.value >= itemCount.value) {
    jumpInstant.value = true
    offset.value = 0
    void nextTick(() => {
      void viewportRef.value?.offsetWidth
      jumpInstant.value = false
      animating.value = false
    })
    return
  }
  animating.value = false
}

function stopRotate() {
  if (rotateTimer != null) {
    clearInterval(rotateTimer)
    rotateTimer = null
  }
}

function startRotate() {
  stopRotate()
  if (!canSlide.value) return
  rotateTimer = setInterval(() => {
    if (hoverPaused.value || dragging.value || animating.value) return
    go(1)
  }, ROTATE_MS)
}

function onPointerDown(e: PointerEvent) {
  if (!canSlide.value) return
  if (e.button !== 0 && e.pointerType === 'mouse') return
  pointerId = e.pointerId
  startX = e.clientX
  dragOffsetPx.value = 0
  dragging.value = true
  viewportRef.value?.setPointerCapture(e.pointerId)
}

function onPointerMove(e: PointerEvent) {
  if (!dragging.value || pointerId !== e.pointerId) return
  dragOffsetPx.value = e.clientX - startX
}

function onPointerUp() {
  if (!dragging.value) return
  const dx = dragOffsetPx.value
  dragging.value = false
  pointerId = null
  dragOffsetPx.value = 0
  if (Math.abs(dx) >= SWIPE_THRESHOLD) {
    go(dx < 0 ? 1 : -1)
  }
}

watch(itemCount, () => {
  offset.value = 0
  animating.value = false
  startRotate()
})

function resetAnimState() {
  animating.value = false
  jumpInstant.value = false
  dragging.value = false
  dragOffsetPx.value = 0
  pointerId = null
}

onMounted(() => {
  measure()
  resizeObserver = new ResizeObserver(() => measure())
  if (viewportRef.value) resizeObserver.observe(viewportRef.value)
  startRotate()
})

// 工作台 keep-alive：切页签可能打断 transitionend，导致 animating 卡死
onDeactivated(() => {
  stopRotate()
  resetAnimState()
})

onActivated(() => {
  resetAnimState()
  measure()
  startRotate()
})

onUnmounted(() => {
  stopRotate()
  resizeObserver?.disconnect()
  resizeObserver = null
})
</script>

<style scoped>
.kpi-carousel {
  position: relative;
  /* 与下方快捷入口区间隙对称 */
  margin-top: 12px;
  margin-bottom: 12px;
  user-select: none;
}

.kpi-viewport {
  width: 100%;
  overflow: hidden;
  touch-action: pan-y;
  /* 预留悬停外扩空间，避免被裁切 */
  padding: 10px 4px;
  margin: -10px -4px;
  min-width: 0;
}

.kpi-viewport.is-swipeable {
  cursor: grab;
}

.kpi-viewport.is-swipeable:active {
  cursor: grabbing;
}

.kpi-track {
  display: flex;
  width: max-content;
  max-width: none;
  will-change: transform;
  box-sizing: border-box;
}

.kpi-item {
  position: relative;
  min-width: 0;
  box-sizing: border-box;
}

.kpi-item:hover {
  z-index: 3;
}

.kpi-nav {
  position: absolute;
  top: 50%;
  z-index: 2;
  width: 44px;
  height: 44px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0;
  border: 1px solid var(--meis-border-light, #e4e7ed);
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.98);
  color: var(--meis-text-regular, #606266);
  box-shadow: 0 3px 12px rgba(15, 35, 80, 0.16);
  cursor: pointer;
  transform: translateY(-50%);
  transition: color 0.15s ease, border-color 0.15s ease, box-shadow 0.15s ease, transform 0.15s ease;
}

.kpi-nav--prev {
  left: 2px;
}

.kpi-nav--next {
  right: 2px;
}

.kpi-nav:hover {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary-light-5);
  box-shadow: 0 4px 14px rgba(22, 119, 255, 0.22);
  transform: translateY(-50%) scale(1.05);
}
</style>
