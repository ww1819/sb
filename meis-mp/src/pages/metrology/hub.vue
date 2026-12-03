<template>
  <view class="page">
    <view class="toolbar">
      <button size="mini" :loading="loading" @click="load">刷新</button>
    </view>

    <view class="section-label">到期计划（30 天内）</view>
    <view v-if="loading && !duePlans.length" class="empty">加载中…</view>
    <view v-else-if="!duePlans.length" class="empty">暂无到期计划</view>
    <view
      v-for="p in duePlans"
      :key="String(p.id)"
      class="card"
      @click="generateFromPlan(p)"
    >
      <text class="title">{{ p.plan_no || p.plan_name || '计量计划' }}</text>
      <text class="meta">到期 {{ p.next_due_date || p.due_date || '—' }}</text>
    </view>

    <view class="section-label">进行中执行单</view>
    <view v-if="!openExecs.length" class="empty">暂无进行中执行单</view>
    <view
      v-for="e in openExecs"
      :key="String(e.id)"
      class="card"
      @click="openExecution(String(e.id))"
    >
      <text class="title">{{ e.execution_no || e.id }}</text>
      <text class="meta">状态 {{ statusLabel(e.status) }}</text>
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
const loading = ref(false)
const generating = ref(false)
const duePlans = ref<Record<string, unknown>[]>([])
const openExecs = ref<Record<string, unknown>[]>([])

function statusLabel(s: unknown) {
  return (
    resolveStatusLabel('ops_execution_status', s) ||
    resolveStatusLabel('maintain_exec_status', s) ||
    String(s ?? '—')
  )
}

async function load() {
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  loading.value = true
  try {
    const due = await http.get<Record<string, unknown>[]>('/metrology/plan/due')
    duePlans.value = Array.isArray(due) ? due : []
    const page = await http.get<{ records?: Record<string, unknown>[] }>('/metrology/execution/page', {
      page: 1,
      size: 30
    })
    const raw = page?.records ?? []
    openExecs.value = raw.filter((e) => {
      const st = String(e.status ?? '')
      return st === 'draft' || st === 'pending' || st === 'in_progress'
    })
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

async function generateFromPlan(plan: Record<string, unknown>) {
  const planId = plan.id ? String(plan.id) : ''
  if (!planId || generating.value) return
  generating.value = true
  try {
    const data = await http.post<Record<string, unknown>>(`/metrology/plan/${planId}/generate-execution`, {
      client: 'mp'
    })
    const execId = String(data?.id ?? data?.execution_id ?? '')
    if (!execId) throw new Error('未返回执行单')
    await openExecution(execId)
    await load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '生成失败', icon: 'none' })
  } finally {
    generating.value = false
  }
}

async function openExecution(execId: string) {
  try {
    const data = await http.get<Record<string, unknown>>(`/metrology/execution/${execId}`)
    const items = Array.isArray(data?.items) ? (data.items as Record<string, unknown>[]) : []
    let first = items.find((it) => String(it.status ?? '') !== 'completed')
    if (!first && items.length) first = items[0]
    const itemId = first?.id ? String(first.id) : ''
    if (!itemId) {
      uni.showToast({ title: '执行单无设备明细', icon: 'none' })
      return
    }
    uni.navigateTo({
      url: `/pages/metrology/detail?executionId=${execId}&itemId=${itemId}`
    })
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '打开失败', icon: 'none' })
  }
}

onShow(() => {
  auth.restore()
  load()
})
</script>

<style lang="scss" scoped>
@import '../../uni.scss';
.page {
  min-height: 100vh;
  padding: 24rpx 28rpx 80rpx;
  background: $meis-page-bg;
  box-sizing: border-box;
}
.toolbar {
  margin-bottom: 16rpx;
}
.section-label {
  font-size: 26rpx;
  color: $meis-text-secondary;
  margin: 16rpx 0 12rpx;
}
.card {
  background: #fff;
  border: 1px solid $meis-border;
  border-radius: $meis-radius-lg;
  padding: 24rpx 28rpx;
  margin-bottom: 16rpx;
}
.title {
  display: block;
  font-size: 30rpx;
  font-weight: 600;
  color: $meis-text;
}
.meta {
  display: block;
  margin-top: 6rpx;
  font-size: 24rpx;
  color: $meis-text-secondary;
}
.empty {
  text-align: center;
  color: $meis-text-secondary;
  padding: 32rpx 0;
  font-size: 26rpx;
}
</style>
