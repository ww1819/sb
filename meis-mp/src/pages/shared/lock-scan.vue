<template>
  <view class="page">
    <view class="section-label">母端业务码</view>
    <view class="card row">
      <input
        v-model="hostCode"
        class="input"
        placeholder="扫码或手输"
        confirm-type="search"
        @confirm="preview"
      />
      <button size="mini" type="primary" :disabled="busy" @click="scan">扫码</button>
      <button size="mini" :disabled="busy" @click="preview">预览</button>
    </view>

    <view v-if="previewData" class="card">
      <text class="msg">{{ previewData.message }}</text>
      <text v-if="deviceLabel" class="line">设备 {{ deviceLabel }}</text>
      <text v-if="loanLabel" class="line">借调 {{ loanLabel }}</text>
      <text class="line">锁状态 {{ lockStatusLabel }}</text>
    </view>

    <view class="actions">
      <button
        type="primary"
        :disabled="busy || previewData?.suggested_action !== 'unlock'"
        @click="doUnlock"
      >
        开锁借出
      </button>
      <button
        type="warn"
        :disabled="busy || previewData?.suggested_action !== 'return'"
        @click="doReturn"
      >
        合扣确认归还
      </button>
    </view>
    <view class="hint">{{ hintText }}</view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { useAuthStore } from '@/stores/auth'
import { http } from '@/api/http'
import { resolveStatusLabel } from '@/utils/statusLabels'
import { scanBarcode } from '@/utils/scanCode'

const auth = useAuthStore()
const hostCode = ref('')
const busy = ref(false)
const previewData = ref<Record<string, unknown> | null>(null)

const hintText = computed(() => {
  if (previewData.value?.skip_approval_enabled) {
    return previewData.value?.skip_authorized
      ? '免审授权有效：可直接开锁（将自动建批准借出单）；归还允许代还。'
      : '免审开关已开：须在授权名单，或先有批准借出单；归还允许代还。'
  }
  return '须先有批准的借出单才可开锁（免审开关关闭）；归还允许代还。'
})

const pair = computed(() => (previewData.value?.pair as Record<string, unknown>) || null)
const deviceLabel = computed(() => {
  if (!pair.value) return ''
  return `${pair.value.device_code || ''} ${pair.value.device_name || ''}`.trim()
})
const loanLabel = computed(() => {
  const onLoan = previewData.value?.on_loan as Record<string, unknown> | undefined
  const approved = previewData.value?.approved_loan as Record<string, unknown> | undefined
  const loan = onLoan || approved
  if (!loan) return ''
  return String(loan.loan_no || '')
})
const lockStatusLabel = computed(() => {
  const s = previewData.value?.lock_status
  if (s == null || s === '') return '—'
  return resolveStatusLabel('lock_status', s)
})

onShow(() => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
  }
})

async function scan() {
  const code = await scanBarcode()
  if (!code) return
  hostCode.value = code
  await preview()
}

async function preview() {
  const code = hostCode.value.trim()
  if (!code) {
    uni.showToast({ title: '请输入母端码', icon: 'none' })
    return
  }
  busy.value = true
  try {
    previewData.value = await http.get<Record<string, unknown>>('/shared/lock/unmanned/preview', {
      hostCode: code
    })
  } catch (e: unknown) {
    previewData.value = null
    uni.showToast({ title: e instanceof Error ? e.message : '预览失败', icon: 'none' })
  } finally {
    busy.value = false
  }
}

async function doUnlock() {
  const code = hostCode.value.trim()
  if (!code) return
  const ok = await new Promise<boolean>((resolve) => {
    uni.showModal({
      title: '开锁借出',
      content: '确认开锁？计费从开锁时刻起算。',
      success: (res) => resolve(!!res.confirm)
    })
  })
  if (!ok) return
  busy.value = true
  try {
    await http.post('/shared/lock/unlock', { host_code: code, client: 'mp' })
    uni.showToast({ title: '开锁成功', icon: 'success' })
    await preview()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '开锁失败', icon: 'none' })
  } finally {
    busy.value = false
  }
}

async function doReturn() {
  const code = hostCode.value.trim()
  if (!code) return
  const ok = await new Promise<boolean>((resolve) => {
    uni.showModal({
      title: '合扣归还',
      content: '确认已合扣？将结束计费并生成费用。',
      success: (res) => resolve(!!res.confirm)
    })
  })
  if (!ok) return
  busy.value = true
  try {
    await http.post('/shared/lock/return-confirm', { host_code: code, client: 'mp' })
    uni.showToast({ title: '归还成功', icon: 'success' })
    await preview()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '归还失败', icon: 'none' })
  } finally {
    busy.value = false
  }
}
</script>

<style lang="scss" scoped>
@import '../../uni.scss';

.page {
  min-height: 100vh;
  padding: 24rpx;
  background: $meis-page-bg;
  box-sizing: border-box;
}
.section-label {
  margin: 0 8rpx 12rpx;
  font-size: 24rpx;
  color: $meis-text-muted;
}
.card {
  background: #fff;
  border-radius: $meis-radius-lg;
  padding: 24rpx;
  margin-bottom: 16rpx;
  border: 1px solid $meis-border;
}
.row {
  display: flex;
  align-items: center;
  gap: 12rpx;
}
.input {
  flex: 1;
  min-width: 0;
  height: 64rpx;
  padding: 0 16rpx;
  background: $meis-page-bg;
  border-radius: 8rpx;
  font-size: 28rpx;
}
.msg {
  display: block;
  font-size: 28rpx;
  color: $meis-text;
  margin-bottom: 8rpx;
}
.line {
  display: block;
  font-size: 24rpx;
  color: $meis-text-secondary;
  margin-top: 4rpx;
}
.actions {
  display: flex;
  flex-direction: column;
  gap: 16rpx;
  margin-top: 8rpx;
}
.hint {
  margin-top: 24rpx;
  font-size: 22rpx;
  color: $meis-text-muted;
  line-height: 1.5;
}
</style>
