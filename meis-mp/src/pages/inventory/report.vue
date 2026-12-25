<template>
  <view class="page">
    <view class="tabs">
      <button size="mini" :type="summary ? 'default' : 'primary'" @click="switchMode(false)">明细</button>
      <button size="mini" :type="summary ? 'primary' : 'default'" @click="switchMode(true)">科室汇总</button>
    </view>
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!rows.length" class="empty">暂无报表数据</view>
    <view v-for="(r, i) in rows" :key="String(r.id || i)" class="card">
      <template v-if="summary">
        <text class="no">{{ r.dept_code || '' }} {{ r.dept_name || '—' }}</text>
        <text class="meta">单数 {{ r.check_count || 0 }} · 应盘 {{ r.total_count || 0 }} · 已盘 {{ r.checked_count || 0 }} · 盘亏 {{ r.missing_count || 0 }}</text>
      </template>
      <template v-else>
        <text class="no">{{ r.check_no || '—' }} · {{ r.check_name || '' }}</text>
        <text class="meta">
          {{ deptLabel(r) }} · {{ resolveStatusLabel('check_type', r.check_type) }} ·
          {{ resolveStatusLabel('check_status', r.status) }}
        </text>
        <text class="meta">应盘 {{ r.total_count || 0 }} · 已盘 {{ r.checked_count || 0 }} · 盘亏 {{ r.missing_count || 0 }}</text>
      </template>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { resolveStatusLabel } from '@/utils/statusLabels'

const auth = useAuthStore()
const summary = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const path = summary.value ? '/asset/inventory/report/dept-summary' : '/asset/inventory/report'
    const data = await http.get<Record<string, unknown>[]>(path, { checkYear: new Date().getFullYear() })
    rows.value = Array.isArray(data) ? data : []
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

function switchMode(v: boolean) {
  summary.value = v
  load()
}

function deptLabel(row: Record<string, unknown>) {
  const label = `${row.dept_code || ''} ${row.dept_name || ''}`.trim()
  return label || '—'
}

onShow(() => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  load()
})
</script>

<style lang="scss" scoped>
@import '../../uni.scss';
.page { padding: 24rpx; min-height: 100vh; background: $meis-page-bg; }
.tabs { display: flex; gap: 16rpx; margin-bottom: 16rpx; }
.card { background: #fff; border: 1px solid $meis-border; border-radius: $meis-radius-lg; padding: 24rpx; margin-bottom: 16rpx; }
.no { display: block; font-weight: 600; }
.meta { display: block; margin-top: 8rpx; color: $meis-text-secondary; font-size: 24rpx; }
.empty { text-align: center; padding: 80rpx; color: $meis-text-secondary; }
</style>
