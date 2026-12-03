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
          <text class="item-title">{{ it.device_name || '—' }}（{{ it.device_code || '—' }}）</text>
          <text class="meta">账面 {{ it.book_qty ?? '—' }} · 实盘 {{ it.actual_qty ?? '—' }}</text>
          <text class="meta">结果：{{ resolveStatusLabel('inventory_item_result', it.check_result) || it.check_result || '—' }}</text>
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
  padding: 24rpx 28rpx 80rpx;
  background: $meis-page-bg;
  box-sizing: border-box;
}
.card {
  background: #fff;
  border-radius: $meis-radius-lg;
  padding: 24rpx 28rpx;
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
  margin-bottom: 16rpx;
}
.meta {
  display: block;
  font-size: 24rpx;
  color: $meis-text-secondary;
  margin-top: 4rpx;
}
.item {
  padding: 16rpx 0;
  border-top: 1px solid $meis-border;
}
.item-title {
  display: block;
  font-size: 28rpx;
  font-weight: 500;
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
