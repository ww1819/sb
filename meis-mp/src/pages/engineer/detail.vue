<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中…</view>
    <template v-else-if="wo">
      <view class="card">
        <text class="no">{{ wo.wo_no }}</text>
        <text class="meta">{{ wo.device_name }}（{{ wo.device_code }}）</text>
        <text class="meta">状态：{{ statusLabel(wo.status) }}</text>
        <text class="meta">
          制单途径：{{ channelLabel(wo.create_channel) }} · 提交途径：{{ channelLabel(wo.submit_channel) }}
        </text>
        <text class="desc">{{ wo.fault_description }}</text>
        <text class="meta">故障原因：{{ causeLabel(wo.cause_code) }}</text>
        <text class="meta">SLA到期：{{ wo.sla_due_at || '—' }}</text>
        <text class="meta">厂家工单号：{{ wo.vendor_ticket_no || '—' }}</text>
      </view>

      <view v-if="opsEditable" class="card">
        <text class="section">运维信息</text>
        <view class="field">
          <text class="label">故障原因</text>
          <picker :range="causeLabels" :value="causeIndex" @change="onCauseChange">
            <view class="picker">{{ causeLabels[causeIndex] || '可选' }}</view>
          </picker>
        </view>
        <view class="field">
          <text class="label">SLA到期</text>
          <input v-model="slaDueAt" class="input" placeholder="YYYY-MM-DD HH:mm" />
        </view>
        <view class="field">
          <text class="label">厂家工单号</text>
          <input v-model="vendorTicketNo" class="input" placeholder="可选" />
        </view>
        <button size="mini" type="primary" :loading="busy" @click="saveOps">保存运维信息</button>
      </view>

      <view class="card">
        <text class="section">进程段</text>
        <view v-for="(s, i) in segments" :key="String(s.id || i)" class="line">
          <text class="line-title">{{ s.process_type_name || s.type_name || s.process_type || '进程' }}</text>
          <text class="line-meta">
            {{ s.started_at || s.created_at || '' }}
            <text v-if="s.ended_at"> ～ {{ s.ended_at }}</text>
          </text>
        </view>
        <view v-if="!segments.length" class="empty-sm">暂无进程</view>
      </view>

      <view class="actions">
        <button v-if="canGrab" type="primary" :loading="busy" @click="grab">抢单</button>
        <button v-if="canAccept" type="primary" :loading="busy" @click="accept">接单并开始</button>
        <button v-if="canComplete" type="primary" :loading="busy" @click="complete">提交完工</button>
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
import { warnDeviceExpiry } from '@/utils/deviceExpiryWarn'

const auth = useAuthStore()
const id = ref('')
const wo = ref<Record<string, unknown> | null>(null)
const segments = ref<Record<string, unknown>[]>([])
const loading = ref(true)
const busy = ref(false)
const slaDueAt = ref('')
const vendorTicketNo = ref('')
const causeOptions = [
  { value: '', label: '未选择' },
  { value: 'mechanical', label: '机械故障' },
  { value: 'electrical', label: '电气故障' },
  { value: 'software', label: '软件故障' },
  { value: 'human', label: '人为损坏' },
  { value: 'consumable', label: '耗材/附件' },
  { value: 'other', label: '其他' }
]
const causeLabels = causeOptions.map((o) => o.label)
const causeIndex = ref(0)
function onCauseChange(e: { detail: { value: string } }) {
  causeIndex.value = Number(e.detail.value)
}
function causeLabel(s: unknown) {
  return resolveStatusLabel('repair_cause', s)
}

function statusLabel(s: unknown) {
  return resolveStatusLabel('wo_status', s)
}
function channelLabel(s: unknown) {
  return resolveStatusLabel('execution_channel', s) || '—'
}

const status = computed(() => String(wo.value?.status ?? ''))
const unassigned = computed(() => {
  const v = wo.value?.assigned_user_id
  return v == null || v === '' || v === 'null'
})
const canGrab = computed(
  () => unassigned.value && (status.value === 'reported' || status.value === 'dispatching')
)
const canAccept = computed(
  () => !unassigned.value && (status.value === 'pending_accept' || status.value === 'dispatching')
)
const canComplete = computed(() => status.value === 'repairing' || status.value === 'verify_rejected')
const opsEditable = computed(
  () => !!wo.value && !['draft', 'closed', 'cancelled', 'verified'].includes(status.value)
)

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
    const cause = String(wo.value?.cause_code || '')
    causeIndex.value = Math.max(0, causeOptions.findIndex((o) => o.value === cause))
    slaDueAt.value = wo.value?.sla_due_at ? String(wo.value.sla_due_at).replace('T', ' ').slice(0, 16) : ''
    vendorTicketNo.value = wo.value?.vendor_ticket_no ? String(wo.value.vendor_ticket_no) : ''
    const segs = await http.get<Record<string, unknown>[]>(`/repair/workorder/${id.value}/segments`)
    segments.value = Array.isArray(segs) ? segs : []
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

async function grab() {
  busy.value = true
  try {
    await http.post(`/repair/workorder/${id.value}/grab`, { client: 'mp' })
    uni.showToast({ title: '抢单成功', icon: 'success' })
    await load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '抢单失败', icon: 'none' })
  } finally {
    busy.value = false
  }
}

async function accept() {
  busy.value = true
  try {
    await http.post(`/repair/workorder/${id.value}/accept`, { client: 'mp', startRepair: true })
    uni.showToast({ title: '已接单', icon: 'success' })
    await load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '接单失败', icon: 'none' })
  } finally {
    busy.value = false
  }
}

async function saveOps() {
  if (!opsEditable.value) return
  busy.value = true
  try {
    await http.put(`/repair/workorder/${id.value}`, {
      client: 'mp',
      cause_code: causeOptions[causeIndex.value]?.value || null,
      sla_due_at: slaDueAt.value.trim() || null,
      vendor_ticket_no: vendorTicketNo.value.trim() || null
    })
    uni.showToast({ title: '运维信息已保存', icon: 'success' })
    await load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '保存失败', icon: 'none' })
  } finally {
    busy.value = false
  }
}

async function complete() {
  const res = await new Promise<string | null>((resolve) => {
    uni.showModal({
      title: '提交完工',
      editable: true,
      placeholderText: '处理说明（可选）',
      success: (r) => resolve(r.confirm ? (r.content || '') : null),
      fail: () => resolve(null)
    })
  })
  if (res === null) return
  busy.value = true
  try {
    await http.post(`/repair/workorder/${id.value}/complete`, {
      client: 'mp',
      solution_description: res
    })
    uni.showToast({ title: '已提交验收', icon: 'success' })
    await load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '提交失败', icon: 'none' })
  } finally {
    busy.value = false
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
  border: 1px solid $meis-border;
  border-radius: $meis-radius-lg;
  padding: 24rpx 28rpx;
  margin-bottom: 20rpx;
}
.no {
  display: block;
  font-size: 32rpx;
  font-weight: 600;
  color: $meis-primary;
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
  font-size: 28rpx;
}
.section {
  display: block;
  font-weight: 600;
  margin-bottom: 12rpx;
}
.line {
  padding: 12rpx 0;
  border-top: 1px solid $meis-border;
}
.line-title {
  display: block;
  font-size: 28rpx;
}
.line-meta {
  display: block;
  font-size: 22rpx;
  color: $meis-text-secondary;
  margin-top: 4rpx;
}
.field {
  margin-bottom: 16rpx;
}
.label {
  display: block;
  font-size: 24rpx;
  color: $meis-text-secondary;
  margin-bottom: 8rpx;
}
.input,
.picker {
  background: #f7f8fa;
  border-radius: 8rpx;
  padding: 12rpx 16rpx;
  font-size: 28rpx;
}
.actions {
  display: flex;
  flex-direction: column;
  gap: 16rpx;
}
.empty,
.empty-sm {
  text-align: center;
  color: $meis-text-secondary;
  padding: 40rpx 0;
}
.empty-sm {
  padding: 16rpx 0;
}
</style>
