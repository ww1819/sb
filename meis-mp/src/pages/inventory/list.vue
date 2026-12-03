<template>
  <view class="page">
    <view v-if="loading && !rows.length" class="empty">加载中…</view>
    <view v-else-if="!rows.length" class="empty">暂无盘点单</view>

    <view v-for="item in rows" :key="String(item.id)" class="card" @click="openDetail(item)">
      <view class="row-main">
        <text class="no">{{ item.check_no || '—' }}</text>
        <text class="status">{{ statusLabel(item.status) }}</text>
      </view>
      <text class="meta">
        {{ typeLabel(item.check_type) }} · {{ item.dept_name || '—' }}
      </text>
      <text class="meta">计划 {{ item.plan_date || '—' }} · {{ item.created_at || '' }}</text>
    </view>

    <view v-if="rows.length && hasMore" class="more" @click="loadMore">加载更多</view>
    <view v-else-if="rows.length" class="more muted">没有更多了</view>
    <view class="tip">一期仅在线查看/进入明细；离线盘点请用 App。</view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { resolveStatusLabel } from '@/utils/statusLabels'

interface CheckRow {
  id: string
  check_no?: string
  check_type?: string
  status?: string
  dept_name?: string
  plan_date?: string
  created_at?: string
}

const auth = useAuthStore()
const rows = ref<CheckRow[]>([])
const page = ref(1)
const size = 20
const total = ref(0)
const loading = ref(false)
const hasMore = computed(() => rows.value.length < total.value)

function statusLabel(s?: string) {
  return resolveStatusLabel('inventory_check_status', s) || resolveStatusLabel('check_status', s) || s || '—'
}
function typeLabel(s?: string) {
  return resolveStatusLabel('check_type', s) || s || '—'
}

async function load(reset = false) {
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  if (reset) {
    page.value = 1
    rows.value = []
  }
  loading.value = true
  try {
    const data = await http.get<{ records: CheckRow[]; total: number }>('/asset/inventory/page', {
      page: page.value,
      size
    })
    const list = data?.records ?? []
    total.value = Number(data?.total ?? list.length)
    rows.value = reset ? list : [...rows.value, ...list]
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

function loadMore() {
  if (!hasMore.value || loading.value) return
  page.value += 1
  load(false)
}

function openDetail(item: CheckRow) {
  if (!item.id) return
  uni.navigateTo({ url: `/pages/inventory/detail?id=${item.id}` })
}

onShow(() => {
  auth.restore()
  load(true)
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
.card {
  background: #fff;
  border-radius: $meis-radius-lg;
  padding: 24rpx 28rpx;
  margin-bottom: 20rpx;
  border: 1px solid $meis-border;
}
.row-main {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8rpx;
}
.no {
  font-size: 30rpx;
  font-weight: 600;
  color: $meis-primary;
}
.status {
  font-size: 24rpx;
  color: $meis-text-secondary;
}
.meta {
  display: block;
  font-size: 24rpx;
  color: $meis-text-secondary;
  margin-top: 4rpx;
}
.empty,
.more {
  text-align: center;
  padding: 40rpx 0;
  color: $meis-text-secondary;
  font-size: 26rpx;
}
.more.muted {
  opacity: 0.7;
}
.tip {
  margin-top: 16rpx;
  font-size: 22rpx;
  color: $meis-text-secondary;
  line-height: 1.5;
}
</style>
