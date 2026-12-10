<template>
  <div
    class="kpi-carousel"
    @mouseenter="hoverPaused = true"
    @mouseleave="hoverPaused = false"
  >
    <button
      v-if="pageCount > 1"
      type="button"
      class="kpi-nav kpi-nav--prev"
      :disabled="pageCount <= 1"
      aria-label="上一页"
      @click="goToPage(activePage - 1)"
    >
      <el-icon :size="16"><ArrowLeft /></el-icon>
    </button>

    <div
      ref="viewportRef"
      class="kpi-viewport"
      :class="{ 'is-swipeable': pageCount > 1 }"
      @pointerdown="onPointerDown"
      @pointermove="onPointerMove"
      @pointerup="onPointerUp"
      @pointercancel="onPointerUp"
    >
      <div class="kpi-track" :style="trackStyle">
        <div
          v-for="(page, pageIdx) in pages"
          :key="pageIdx"
          class="kpi-page"
          :style="{ '--kpi-cols': String(PAGE_SIZE) }"
        >
          <div v-for="item in page" :key="item.key" class="kpi-item">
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
    </div>

    <button
      v-if="pageCount > 1"
      type="button"
      class="kpi-nav kpi-nav--next"
      :disabled="pageCount <= 1"
      aria-label="下一页"
      @click="goToPage(activePage + 1)"
    >
      <el-icon :size="16"><ArrowRight /></el-icon>
    </button>

  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch, type Component, type CSSProperties } from 'vue'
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

/** 每页展示张数 */
const PAGE_SIZE = 6
const ROTATE_MS = 8000
const SWIPE_THRESHOLD = 48

const props = defineProps<{
  items: KpiCarouselItem[]
}>()

const viewportRef = ref<HTMLElement | null>(null)
const activePage = ref(0)
const hoverPaused = ref(false)
const dragOffsetPx = ref(0)
const dragging = ref(false)

let rotateTimer: ReturnType<typeof setInterval> | null = null
let pointerId: number | null = null
let startX = 0

const pages = computed(() => {
  const list = props.items
  if (!list.length) return [[]] as KpiCarouselItem[][]
  const out: KpiCarouselItem[][] = []
  for (let i = 0; i < list.length; i += PAGE_SIZE) {
    out.push(list.slice(i, i + PAGE_SIZE))
  }
  return out
})

const pageCount = computed(() => pages.value.length)

const trackStyle = computed<CSSProperties>(() => {
  const base = -activePage.value * 100
  const dragPct =
    viewportRef.value && dragging.value
      ? (dragOffsetPx.value / viewportRef.value.clientWidth) * 100
      : 0
  return {
    transform: `translateX(calc(${base}% + ${dragPct}%))`,
    transition: dragging.value ? 'none' : 'transform 0.35s ease'
  }
})

function clampPage(idx: number) {
  const max = Math.max(0, pageCount.value - 1)
  if (idx < 0) return max
  if (idx > max) return 0
  return idx
}

function goToPage(idx: number) {
  activePage.value = clampPage(idx)
}

function stopRotate() {
  if (rotateTimer != null) {
    clearInterval(rotateTimer)
    rotateTimer = null
  }
}

function startRotate() {
  stopRotate()
  if (pageCount.value < 2) return
  rotateTimer = setInterval(() => {
    if (hoverPaused.value || dragging.value) return
    activePage.value = clampPage(activePage.value + 1)
  }, ROTATE_MS)
}

function onPointerDown(e: PointerEvent) {
  if (pageCount.value < 2) return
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

function onPointerUp(e: PointerEvent) {
  if (!dragging.value || (pointerId != null && pointerId !== e.pointerId)) return
  const dx = dragOffsetPx.value
  dragging.value = false
  pointerId = null
  dragOffsetPx.value = 0
  if (Math.abs(dx) >= SWIPE_THRESHOLD) {
    goToPage(activePage.value + (dx < 0 ? 1 : -1))
  }
}

watch(pageCount, (n) => {
  if (activePage.value >= n) activePage.value = Math.max(0, n - 1)
  startRotate()
})

onMounted(() => startRotate())
onUnmounted(() => stopRotate())
</script>

<style scoped>
.kpi-carousel {
  position: relative;
  margin-bottom: 12px;
  user-select: none;
}

.kpi-viewport {
  width: 100%;
  overflow: hidden;
  touch-action: pan-y;
  padding: 4px 0;
  margin: -4px 0;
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
  width: 100%;
  will-change: transform;
}

.kpi-page {
  flex: 0 0 100%;
  /* 固定每页列数，末页卡片与首页等宽（不因少卡而拉长） */
  display: grid;
  grid-template-columns: repeat(var(--kpi-cols, 6), minmax(0, 1fr));
  gap: 12px;
  min-width: 0;
  box-sizing: border-box;
  justify-items: stretch;
}

.kpi-item {
  min-width: 0;
  width: 100%;
}

.kpi-nav {
  position: absolute;
  top: 50%;
  z-index: 2;
  width: 28px;
  height: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0;
  border: 1px solid var(--meis-border-light, #e4e7ed);
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.96);
  color: var(--meis-text-regular, #606266);
  box-shadow: 0 2px 8px rgba(15, 35, 80, 0.14);
  cursor: pointer;
  transform: translateY(-50%);
  transition: color 0.15s ease, border-color 0.15s ease, box-shadow 0.15s ease, opacity 0.15s ease;
}

.kpi-nav--prev {
  left: 6px;
}

.kpi-nav--next {
  right: 6px;
}

.kpi-nav:hover:not(:disabled) {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary-light-5);
  box-shadow: 0 3px 10px rgba(22, 119, 255, 0.2);
}

.kpi-nav:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

</style>
