<template>
  <div class="stat-card" :style="{ '--stat-accent': color, '--stat-accent-bg': bgColor }">
    <div class="stat-icon">
      <el-icon :size="22"><component :is="icon" /></el-icon>
    </div>
    <div class="stat-body">
      <div class="stat-line">
        <span v-if="prefix" class="stat-prefix">{{ prefix }}</span>
        <span class="stat-value">{{ displayValue }}</span>
        <span v-if="unit" class="stat-unit">{{ unit }}</span>
      </div>
      <div class="stat-title">{{ title }}</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, type Component } from 'vue'

const props = defineProps<{
  title: string
  value: number | string
  icon: Component
  /** 数值前文案，如「维修中」 */
  prefix?: string
  /** 数值单位，如「台」「单」 */
  unit?: string
  color?: string
  bgColor?: string
  hint?: string
}>()

const displayValue = computed(() => {
  const n = Number(props.value)
  return Number.isFinite(n) ? n.toLocaleString('zh-CN') : props.value
})

const color = computed(() => props.color ?? '#1677ff')
const bgColor = computed(() => props.bgColor ?? 'rgba(22, 119, 255, 0.08)')
</script>

<style scoped>
.stat-card {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  min-height: 116px;
  padding: 22px 14px;
  background: #fff;
  border: 1px solid var(--meis-border-light);
  border-radius: 10px;
  box-shadow: 0 2px 8px rgba(15, 35, 80, 0.06);
  transform-origin: center center;
  transition:
    transform 0.22s ease,
    box-shadow 0.22s ease,
    border-color 0.22s ease;
  will-change: transform;
}

/* 顶部 KPI 悬停质感：略外扩 + 白描边 + 更深投影（DASH-UI-12） */
.stat-card:hover {
  z-index: 2;
  transform: scale(1.045);
  border-color: #fff;
  box-shadow:
    0 0 0 1.5px #fff,
    0 10px 28px rgba(15, 35, 80, 0.18),
    0 4px 10px rgba(15, 35, 80, 0.1);
}

.stat-icon {
  flex-shrink: 0;
  width: 44px;
  height: 44px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  color: var(--stat-accent);
  background: var(--stat-accent-bg);
}

.stat-body {
  min-width: 0;
  flex: 1;
}

.stat-line {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 4px;
  line-height: 1.25;
  color: var(--meis-text-primary);
}

.stat-prefix,
.stat-unit {
  font-size: 13px;
  color: var(--meis-text-regular, #606266);
}

.stat-value {
  font-size: 22px;
  font-weight: 700;
  color: #1f2a44;
  font-variant-numeric: tabular-nums;
}

.stat-title {
  margin-top: 6px;
  font-size: 13px;
  color: var(--meis-text-secondary, #909399);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
