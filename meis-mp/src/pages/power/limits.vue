<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="error" class="empty">{{ error }}</view>
    <view v-else>
      <view class="hint">关联设备：{{ deviceLabel }}。上下限为设备台账属性，保存后回写台账。</view>
      <view class="field">
        <text class="label">待机电流上限(mA)</text>
        <input class="input" type="digit" v-model="maxMa" />
      </view>
      <view class="field">
        <text class="label">待机电流下限(mA)</text>
        <input class="input" type="digit" v-model="minMa" />
      </view>
      <button type="primary" :disabled="saving" @click="save">保存到设备台账</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const tagId = ref('')
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const tag = ref<Record<string, unknown> | null>(null)
const maxMa = ref('')
const minMa = ref('')

const deviceLabel = computed(() => {
  const code = tag.value?.device_code ? String(tag.value.device_code) : ''
  const name = tag.value?.device_name ? String(tag.value.device_name) : ''
  return [code, name].filter(Boolean).join(' ') || '—'
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const row = await http.get<Record<string, unknown>>(`/power/tag/${tagId.value}`)
    if (!row?.device_id) {
      error.value = '该标签未关联设备，无法维护待机电流'
      return
    }
    tag.value = row
    maxMa.value = row.standby_current_max_ma != null ? String(row.standby_current_max_ma) : ''
    minMa.value = row.standby_current_min_ma != null ? String(row.standby_current_min_ma) : ''
  } catch (e: unknown) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}

async function save() {
  if (!maxMa.value || !minMa.value) {
    uni.showToast({ title: '请填写待机电流上下限', icon: 'none' })
    return
  }
  saving.value = true
  try {
    await http.put(`/power/tag/${tagId.value}/standby-limits`, {
      standby_current_max_ma: Number(maxMa.value),
      standby_current_min_ma: Number(minMa.value)
    })
    uni.showToast({ title: '已回写设备台账', icon: 'success' })
    setTimeout(() => uni.navigateBack(), 400)
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '保存失败', icon: 'none' })
  } finally {
    saving.value = false
  }
}

onLoad((q) => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  tagId.value = String(q?.id || '')
  load()
})
</script>

<style lang="scss" scoped>
@import '../../uni.scss';
.page { padding: 24rpx; min-height: 100vh; background: $meis-page-bg; }
.hint { color: $meis-text-secondary; font-size: 24rpx; margin-bottom: 20rpx; }
.field { background: #fff; border: 1px solid $meis-border; border-radius: $meis-radius-md; padding: 20rpx; margin-bottom: 16rpx; }
.label { display: block; color: $meis-text-secondary; font-size: 24rpx; margin-bottom: 8rpx; }
.input { font-size: 28rpx; }
.empty { text-align: center; padding: 80rpx; color: $meis-text-secondary; }
</style>
