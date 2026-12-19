<template>
  <view class="page">
    <view class="hint">招标前阶段挂采购计划；不强制阶段顺序。</view>
    <view class="tabs">
      <button size="mini" @click="load">刷新</button>
      <button size="mini" type="primary" @click="goNew">新建</button>
    </view>

    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!rows.length" class="empty">暂无单据</view>

    <view v-for="r in rows" :key="String(r.id)" class="card">
      <view @click="open(r)">
        <text class="no">{{ r.stage_no || '草稿' }}</text>
        <text class="meta">
          {{ stageLabel(r.stage) }} · {{ resultLabel(r.result) }}
        </text>
        <text class="desc">
          {{ r.plan_code || '—' }}
          <text v-if="r.title"> · {{ r.title }}</text>
          <text v-if="r.estimated_amount != null"> · 预算 {{ r.estimated_amount }}</text>
          <text v-if="r.applicant_name"> · {{ r.applicant_name }}</text>
          <text> · {{ recordModeLabel(r.record_mode) }}</text>
          <text v-if="r.operate_channel || r.create_channel"> · {{ channelLabel(r.operate_channel || r.create_channel) }}</text>
        </text>
      </view>
      <view v-if="editable(r)" class="row-ops" @click.stop>
        <button size="mini" @click="editRow(r)">编辑</button>
        <button size="mini" type="primary" @click="decide(r, 'pass')">通过</button>
        <button size="mini" @click="decide(r, 'reject')">驳回</button>
        <button size="mini" type="warn" @click="removeRow(r)">删除</button>
      </view>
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
const rows = ref<Record<string, unknown>[]>([])
const loading = ref(false)

function stageLabel(s: unknown) {
  return resolveStatusLabel('lifecycle_stage', s)
}
function resultLabel(s: unknown) {
  return resolveStatusLabel('lifecycle_result', s)
}
function recordModeLabel(s: unknown) {
  return resolveStatusLabel('record_mode', s || 'realtime')
}
function channelLabel(s: unknown) {
  return resolveStatusLabel('execution_channel', s)
}
function editable(r: Record<string, unknown>) {
  return r.result === 'draft' || r.result === 'in_progress'
}

function asRecords(data: unknown): Record<string, unknown>[] {
  if (Array.isArray(data)) return data as Record<string, unknown>[]
  if (data && typeof data === 'object' && Array.isArray((data as { records?: unknown[] }).records)) {
    return (data as { records: Record<string, unknown>[] }).records
  }
  return []
}

onShow(() => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  load()
})

function goNew() {
  uni.navigateTo({ url: '/pages/purchase/front-form' })
}
function editRow(r: Record<string, unknown>) {
  uni.navigateTo({ url: `/pages/purchase/front-form?id=${r.id}` })
}
function open(r: Record<string, unknown>) {
  editRow(r)
}

async function load() {
  loading.value = true
  try {
    const data = await http.get<unknown>('/purchase/front-stage/page', { page: 1, size: 50 })
    rows.value = asRecords(data)
  } catch (e: unknown) {
    rows.value = []
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

async function decide(r: Record<string, unknown>, action: 'pass' | 'reject') {
  const title = action === 'pass' ? '通过' : '驳回'
  const ok = await new Promise<boolean>((resolve) => {
    uni.showModal({
      title: `${title}确认`,
      content: `确认将「${r.stage_no || ''}」标记为${title}？`,
      success: (res) => resolve(!!res.confirm)
    })
  })
  if (!ok) return
  try {
    await http.post(`/purchase/front-stage/${r.id}/${action}`, { client: 'mp' })
    uni.showToast({ title: `已${title}`, icon: 'success' })
    await load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : `${title}失败`, icon: 'none' })
  }
}

async function removeRow(r: Record<string, unknown>) {
  const ok = await new Promise<boolean>((resolve) => {
    uni.showModal({
      title: '删除草稿',
      content: `确认删除「${r.stage_no || ''}」？`,
      success: (res) => resolve(!!res.confirm)
    })
  })
  if (!ok) return
  try {
    await http.delete(`/purchase/front-stage/${r.id}`, { client: 'mp' })
    uni.showToast({ title: '已删除', icon: 'success' })
    await load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '删除失败', icon: 'none' })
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
.hint {
  font-size: 22rpx;
  color: $meis-text-muted;
  margin-bottom: 12rpx;
  line-height: 1.4;
}
.tabs {
  display: flex;
  gap: 12rpx;
  margin-bottom: 16rpx;
  flex-wrap: wrap;
}
.tabs button {
  margin: 0;
}
.empty {
  text-align: center;
  padding: 80rpx;
  color: $meis-text-muted;
}
.card {
  background: #fff;
  border-radius: $meis-radius-lg;
  padding: 28rpx 24rpx;
  margin-bottom: 16rpx;
  border: 1px solid $meis-border;
}
.no {
  display: block;
  font-size: 30rpx;
  font-weight: 600;
  color: $meis-text;
}
.meta {
  display: block;
  margin-top: 8rpx;
  font-size: 24rpx;
  color: $meis-text-secondary;
}
.desc {
  display: block;
  margin-top: 10rpx;
  font-size: 26rpx;
  color: $meis-text;
}
.row-ops {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 16rpx;
  padding-top: 12rpx;
  border-top: 1px solid $meis-border;
}
.row-ops button {
  margin: 0;
}
</style>
