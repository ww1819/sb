<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中…</view>
    <template v-else-if="master">
      <view class="card">
        <text class="no">{{ master.check_no || '—' }}</text>
        <text class="meta">状态：{{ statusLabel(master.status) }}</text>
        <text class="meta">类型：{{ typeLabel(master.check_type) }} · 科室：{{ master.dept_name || '—' }}</text>
        <text class="meta">计划日期：{{ master.plan_date || '—' }}</text>
      </view>

      <view class="card">
        <text class="section">明细（{{ items.length }}）</text>
        <view v-for="it in items" :key="String(it.id)" class="item">
          <view class="item-head">
            <text class="item-title">{{ it.device_name || '—' }}</text>
            <text class="item-code">{{ it.device_code || '—' }}</text>
          </view>
          <view class="chips">
            <text v-if="it.serial_number" class="chip">SN {{ it.serial_number }}</text>
            <text class="chip">
              {{ resolveStatusLabel('inventory_item_result', it.check_result) || it.check_result || '未盘' }}
            </text>
          </view>
          <text class="meta">账面 {{ it.book_qty ?? '—' }} · 实盘 {{ it.actual_qty ?? '—' }}</text>
        </view>
        <view v-if="!items.length" class="empty-sm">暂无明细</view>
      </view>
    </template>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { resolveStatusLabel } from '@/utils/statusLabels'

const auth = useAuthStore()
const id = ref('')
const master = ref<Record<string, unknown> | null>(null)
const items = ref<Record<string, unknown>[]>([])
const loading = ref(true)

function statusLabel(s: unknown) {
  return resolveStatusLabel('inventory_check_status', s) || resolveStatusLabel('check_status', s) || String(s ?? '—')
}
function typeLabel(s: unknown) {
  return resolveStatusLabel('check_type', s) || String(s ?? '—')
}

onLoad((q) => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  id.value = String(q?.id || '')
  load()
})

async function load() {
  loading.value = true
  try {
    const data = await http.get<Record<string, unknown>>(`/asset/inventory/${id.value}`)
    master.value = data
    const raw = data?.items
    items.value = Array.isArray(raw) ? (raw as Record<string, unknown>[]) : []
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}
</script>

<style lang="scss" scoped>
@import '../../uni.scss';
.page {
  min-height: 100vh;
  padding: 24rpx 24rpx calc(48rpx + env(safe-area-inset-bottom));
  background: $meis-page-bg;
  box-sizing: border-box;
}
.card {
  background: #fff;
  border-radius: $meis-radius-lg;
  padding: 24rpx;
  margin-bottom: 20rpx;
  border: 1px solid $meis-border;
}
.no {
  display: block;
  font-size: 32rpx;
  font-weight: 600;
  color: $meis-primary;
  margin-bottom: 8rpx;
}
.section {
  display: block;
  font-size: 28rpx;
  font-weight: 600;
  margin-bottom: 8rpx;
}
.meta {
  display: block;
  font-size: 24rpx;
  color: $meis-text-secondary;
  margin-top: 6rpx;
}
.item {
  padding: 18rpx 0;
  border-top: 1px solid $meis-border;
}
.item:first-of-type {
  border-top: none;
  padding-top: 8rpx;
}
.item-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12rpx;
}
.item-title {
  flex: 1;
  font-size: 28rpx;
  font-weight: 600;
  color: $meis-text;
  min-width: 0;
}
.item-code {
  flex-shrink: 0;
  font-size: 22rpx;
  color: $meis-text-muted;
}
.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8rpx;
  margin-top: 10rpx;
}
.chip {
  font-size: 22rpx;
  color: $meis-primary-dark;
  background: rgba(22, 119, 255, 0.08);
  border-radius: 999rpx;
  padding: 4rpx 14rpx;
}
.empty,
.empty-sm {
  text-align: center;
  color: $meis-text-secondary;
  padding: 40rpx 0;
  font-size: 26rpx;
}
.empty-sm {
  padding: 20rpx 0;
}
</style>
