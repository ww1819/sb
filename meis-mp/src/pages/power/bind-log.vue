<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="error" class="empty">{{ error }}</view>
    <view v-else-if="!rows.length" class="empty">暂无绑定记录</view>
    <view v-for="(r, i) in rows" :key="String(r.id || i)" class="card">
      <text class="title">{{ r.device_code || '—' }} {{ r.device_name || '' }}</text>
      <text class="meta">开始 {{ r.bound_at || '—' }}</text>
      <text class="meta">结束 {{ r.unbound_at || '当前有效' }}</text>
      <text v-if="r.remark" class="meta">{{ r.remark }}</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const rows = ref<Record<string, unknown>[]>([])
const loading = ref(false)
const error = ref('')

onLoad(async (q) => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  const id = String(q?.id || '')
  loading.value = true
  error.value = ''
  try {
    const data = await http.get<Record<string, unknown>[]>(`/power/tag/${id}/bind-log`)
    rows.value = Array.isArray(data) ? data : []
  } catch (e: unknown) {
    error.value = e instanceof Error ? e.message : '加载失败'
    uni.showToast({ title: error.value, icon: 'none' })
  } finally {
    loading.value = false
  }
})
</script>

<style lang="scss" scoped>
@import '../../uni.scss';
.page { padding: 24rpx; min-height: 100vh; background: $meis-page-bg; }
.card { background: #fff; border: 1px solid $meis-border; border-radius: $meis-radius-lg; padding: 24rpx; margin-bottom: 16rpx; }
.title { display: block; font-weight: 600; color: $meis-text-primary; }
.meta { display: block; margin-top: 8rpx; color: $meis-text-secondary; font-size: 24rpx; }
.empty { text-align: center; padding: 80rpx; color: $meis-text-secondary; }
</style>
