<template>
  <view class="page">
    <view v-if="checking" class="empty">校验工程师身份…</view>
    <view v-else-if="!isEngineer" class="empty">
      当前账号不是维修工程师
      <text class="sub">请在 Web「维修工程师管理」中勾选</text>
    </view>
    <template v-else>
      <view class="tabs">
        <view
          v-for="t in tabs"
          :key="t.scope"
          class="tab"
          :class="{ active: scope === t.scope }"
          @click="switchScope(t.scope)"
        >
          {{ t.label }}
        </view>
      </view>
      <view v-if="loading" class="empty">加载中…</view>
      <view v-else-if="!rows.length" class="empty">暂无工单</view>
      <view
        v-for="r in rows"
        :key="String(r.id)"
        class="card"
        @click="openDetail(String(r.id))"
      >
        <view class="row-main">
          <text class="no">{{ r.wo_no || '—' }}</text>
          <text class="status">{{ statusLabel(r.status) }}</text>
        </view>
        <text class="meta">{{ r.device_name || '—' }} · {{ r.device_code || '' }}</text>
        <text class="desc">{{ r.fault_description || '' }}</text>
      </view>
    </template>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { resolveStatusLabel } from '@/utils/statusLabels'

const auth = useAuthStore()
const checking = ref(true)
const isEngineer = ref(false)
const loading = ref(false)
const scope = ref<'grab' | 'pending' | 'mine'>('grab')
const rows = ref<Record<string, unknown>[]>([])

const tabs = [
  { scope: 'grab' as const, label: '可抢单' },
  { scope: 'pending' as const, label: '待接单' },
  { scope: 'mine' as const, label: '我的工单' }
]

function statusLabel(s: unknown) {
  return resolveStatusLabel('wo_status', s)
}

async function checkRole() {
  checking.value = true
  try {
    const me = await http.get<Record<string, unknown>>('/repair/engineer/me')
    isEngineer.value = !!me && me.isRepairEngineer === true
  } catch {
    isEngineer.value = false
  } finally {
    checking.value = false
  }
}

async function load() {
  if (!isEngineer.value) return
  loading.value = true
  try {
    const page = await http.get<{ records?: Record<string, unknown>[] }>('/repair/workorder/engineer-inbox', {
      scope: scope.value,
      page: 1,
      size: 50
    })
    rows.value = page?.records ?? []
  } catch (e: unknown) {
    rows.value = []
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

function switchScope(s: 'grab' | 'pending' | 'mine') {
  scope.value = s
  load()
}

function openDetail(id: string) {
  uni.navigateTo({ url: `/pages/engineer/detail?id=${id}` })
}

onShow(async () => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  await checkRole()
  if (isEngineer.value) await load()
})
</script>

<style lang="scss" scoped>
@import '../../uni.scss';
.page {
  min-height: 100vh;
  padding: 0 0 80rpx;
  background: $meis-page-bg;
}
.tabs {
  display: flex;
  background: #fff;
  border-bottom: 1px solid $meis-border;
  position: sticky;
  top: 0;
  z-index: 2;
}
.tab {
  flex: 1;
  text-align: center;
  padding: 24rpx 0;
  font-size: 28rpx;
  color: $meis-text-secondary;
}
.tab.active {
  color: $meis-primary;
  font-weight: 600;
  border-bottom: 4rpx solid $meis-primary;
}
.card {
  margin: 20rpx 28rpx 0;
  background: #fff;
  border: 1px solid $meis-border;
  border-radius: $meis-radius-lg;
  padding: 24rpx 28rpx;
}
.row-main {
  display: flex;
  justify-content: space-between;
  align-items: center;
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
.meta,
.desc {
  display: block;
  margin-top: 8rpx;
  font-size: 24rpx;
  color: $meis-text-secondary;
}
.desc {
  color: $meis-text;
  font-size: 26rpx;
}
.empty {
  text-align: center;
  padding: 120rpx 40rpx;
  color: $meis-text-secondary;
  font-size: 28rpx;
  line-height: 1.6;
}
.sub {
  display: block;
  margin-top: 12rpx;
  font-size: 24rpx;
}
</style>
