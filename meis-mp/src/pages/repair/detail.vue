<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中…</view>
    <template v-else-if="wo">
      <view class="card">
        <text class="no">{{ wo.wo_no }}</text>
        <text class="meta">{{ wo.device_name }}（{{ wo.device_code }}）</text>
        <text class="meta">状态：{{ statusLabel(wo.status) }}</text>
        <view v-if="wo.contact_phone" class="phone-row">
          <text class="meta">联系电话</text>
          <text class="phone">{{ wo.contact_phone }}</text>
        </view>
        <text class="meta channel">
          {{ channelLabel(wo.create_channel) }} / {{ channelLabel(wo.submit_channel) }}
          · {{ channelLabel(wo.update_channel) }} / {{ channelLabel(wo.confirm_channel) }}
        </text>
        <text class="desc">{{ wo.fault_description }}</text>
        <text v-if="wo.cause_code" class="meta">故障原因：{{ causeLabel(wo.cause_code) }}</text>
        <text v-if="wo.sla_due_at" class="meta">SLA到期：{{ formatDisplayDateTime(wo.sla_due_at) }}</text>
        <text v-if="wo.vendor_ticket_no" class="meta">厂家工单号：{{ wo.vendor_ticket_no }}</text>
      </view>

      <view class="card">
        <text class="section">进度</text>
        <view v-for="(m, i) in milestones" :key="i" class="line">
          <text class="line-title">{{ m.title || m.name || resolveStatusLabel('doc_event_type', m.event_type) }}</text>
          <text class="line-meta">{{ formatDisplayDateTime(m.at || m.time || m.created_at) }}</text>
        </view>
        <view v-if="!milestones.length" class="empty-sm">暂无时间线</view>
      </view>

      <view v-if="canVerify" class="actions">
        <button type="primary" :loading="submitting" @click="verifyPass">验收通过</button>
        <button :loading="submitting" @click="verifyFail">拒绝验收</button>
      </view>
      <view v-if="canWithdraw" class="actions">
        <button :loading="submitting" @click="withdraw">撤回报修</button>
      </view>
      <view v-if="canEditDraft" class="actions">
        <button type="primary" @click="editDraft">编辑草稿</button>
      </view>
    </template>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { resolveStatusLabel } from '@/utils/statusLabels'
import { formatDisplayDateTime } from '@/utils/datetime'
import { warnDeviceExpiry } from '@/utils/deviceExpiryWarn'

const auth = useAuthStore()
const id = ref('')
const wo = ref<Record<string, unknown> | null>(null)
const milestones = ref<Record<string, unknown>[]>([])
const loading = ref(true)
const submitting = ref(false)

function statusLabel(s: unknown) {
  return resolveStatusLabel('wo_status', s)
}

function channelLabel(s: unknown) {
  return resolveStatusLabel('execution_channel', s) || '—'
}

function causeLabel(s: unknown) {
  return resolveStatusLabel('repair_cause', s)
}

const canVerify = computed(() => wo.value?.status === 'pending_verify')
const canEditDraft = computed(() => wo.value?.status === 'draft')
const canWithdraw = computed(() => wo.value?.status === 'reported')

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
    wo.value = await http.get(`/repair/workorder/${id.value}`)
    if (wo.value?.device_id) void warnDeviceExpiry(wo.value.device_id)
    const tl = await http.get<Record<string, unknown>>(`/repair/workorder/${id.value}/timeline`)
    const ms = Array.isArray(tl?.milestones) ? (tl.milestones as Record<string, unknown>[]) : []
    const ev = Array.isArray(tl?.events) ? (tl.events as Record<string, unknown>[]) : []
    milestones.value = ms.length ? ms : ev
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

async function verifyPass() {
  const rating = await new Promise<number | null>((resolve) => {
    uni.showActionSheet({
      itemList: ['5 星', '4 星', '3 星', '2 星', '1 星'],
      success: (r) => resolve(5 - r.tapIndex),
      fail: () => resolve(null)
    })
  })
  if (rating == null) return
  const comment = await new Promise<string | null>((resolve) => {
    uni.showModal({
      title: '评价（可选）',
      editable: true,
      placeholderText: '可填写满意度评价',
      success: (res) => {
        if (!res.confirm) {
          resolve(null)
          return
        }
        resolve((res.content || '').trim())
      },
      fail: () => resolve('')
    })
  })
  if (comment === null) return
  submitting.value = true
  try {
    await http.post(`/repair/workorder/${id.value}/verify`, {
      client: 'mp',
      verify_result: 'pass',
      satisfaction_rating: rating,
      ...(comment ? { satisfaction_comment: comment } : {})
    })
    uni.showToast({ title: '验收通过', icon: 'success' })
    await load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '失败', icon: 'none' })
  } finally {
    submitting.value = false
  }
}

function editDraft() {
  uni.navigateTo({ url: `/pages/repair/scan?id=${id.value}` })
}

async function withdraw() {
  const ok = await new Promise<boolean>((resolve) => {
    uni.showModal({
      title: '撤回报修',
      content: '撤回后将回到草稿，可再次修改并提交。',
      success: (res) => resolve(!!res.confirm)
    })
  })
  if (!ok) return
  submitting.value = true
  try {
    await http.post(`/repair/workorder/${id.value}/withdraw`, { remark: '用户撤回', client: 'mp' })
    uni.showToast({ title: '已撤回', icon: 'success' })
    await load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '撤回失败', icon: 'none' })
  } finally {
    submitting.value = false
  }
}

async function verifyFail() {
  uni.showModal({
    title: '拒绝验收',
    editable: true,
    placeholderText: '请填写拒绝原因',
    success: async (res) => {
      if (!res.confirm) return
      const comment = (res.content || '').trim()
      if (!comment) {
        uni.showToast({ title: '请填写拒绝原因', icon: 'none' })
        return
      }
      submitting.value = true
      try {
        await http.post(`/repair/workorder/${id.value}/verify`, {
          client: 'mp',
          verify_result: 'fail',
          verify_comment: comment
        })
        uni.showToast({ title: '已拒绝', icon: 'success' })
        await load()
      } catch (e: unknown) {
        uni.showToast({ title: e instanceof Error ? e.message : '失败', icon: 'none' })
      } finally {
        submitting.value = false
      }
    }
  })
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
.empty {
  text-align: center;
  padding: 80rpx;
  color: $meis-text-muted;
}
.empty-sm {
  font-size: 24rpx;
  color: $meis-text-muted;
  padding: 12rpx 0;
}
.card {
  background: #fff;
  border-radius: $meis-radius-lg;
  padding: 28rpx 24rpx;
  margin-bottom: 20rpx;
  border: 1px solid $meis-border;
}
.no {
  display: block;
  font-size: 32rpx;
  font-weight: 600;
  color: $meis-text;
}
.meta {
  display: block;
  margin-top: 8rpx;
  font-size: 24rpx;
  color: $meis-text-secondary;
}
.meta.channel {
  line-height: 1.4;
}
.phone-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16rpx;
  margin-top: 8rpx;
}
.phone-row .meta {
  margin-top: 0;
}
.phone {
  font-size: 28rpx;
  font-weight: 600;
  color: $meis-primary;
}
.desc {
  display: block;
  margin-top: 16rpx;
  font-size: 28rpx;
  line-height: 1.5;
  color: $meis-text;
}
.section {
  display: block;
  font-size: 28rpx;
  font-weight: 600;
  margin-bottom: 16rpx;
  color: $meis-text;
}
.line {
  padding: 12rpx 0;
  border-bottom: 1px solid $meis-border;
}
.line-title {
  display: block;
  font-size: 26rpx;
  color: $meis-text;
}
.line-meta {
  display: block;
  margin-top: 4rpx;
  font-size: 22rpx;
  color: $meis-text-muted;
}
.actions {
  display: flex;
  flex-direction: column;
  gap: 16rpx;
}
.actions button {
  margin: 0;
}
</style>
