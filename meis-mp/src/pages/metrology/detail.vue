<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中…</view>
    <template v-else>
      <view class="card">
        <text class="title">执行单：{{ exec?.execution_no || executionId }}</text>
        <text class="meta">设备：{{ item?.device_code || '—' }} · {{ item?.device_name || '' }}</text>
        <text class="meta">
          制单途径：{{ channelLabel(exec?.create_channel) }} · 状态：{{ statusLabel(exec?.status) }}
        </text>
      </view>

      <view class="card">
        <view class="field">
          <text class="label">总体结果</text>
          <picker :range="overallLabels" :value="overallIndex" :disabled="!editable" @change="onOverall">
            <view class="picker">{{ overallLabels[overallIndex] }}</view>
          </picker>
        </view>
        <view class="field">
          <text class="label">证书编号</text>
          <input v-model="certNo" class="input" :disabled="!editable" placeholder="可选" />
        </view>
        <view class="field">
          <text class="label">备注</text>
          <textarea v-model="remark" class="textarea" :disabled="!editable" maxlength="400" />
        </view>
        <view v-for="(r, i) in results" :key="String(r.id || i)" class="result-row">
          <text class="result-title">{{ r.item_name || r.check_item || `项目 ${i + 1}` }}</text>
          <picker
            :range="resultStatusLabels"
            :value="resultStatusIndex(r.result_status)"
            :disabled="!editable"
            @change="(e: any) => onResultStatus(i, e)"
          >
            <view class="picker">{{ resultStatusLabel(r.result_status) }}</view>
          </picker>
          <input
            v-model="r.result_value"
            class="input"
            :disabled="!editable"
            placeholder="结果值"
          />
        </view>
      </view>

      <button v-if="editable" type="primary" :loading="saving" @click="complete">完成该项</button>
    </template>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { resolveStatusLabel } from '@/utils/statusLabels'

const auth = useAuthStore()
const executionId = ref('')
const itemId = ref('')
const exec = ref<Record<string, unknown> | null>(null)
const item = ref<Record<string, unknown> | null>(null)
const results = ref<Record<string, unknown>[]>([])
const overall = ref('pass')
const certNo = ref('')
const remark = ref('')
const loading = ref(true)
const saving = ref(false)

const overallOptions = [
  { value: 'pass', label: '合格' },
  { value: 'fail', label: '不合格' },
  { value: 'na', label: '不适用' }
]
const overallLabels = overallOptions.map((o) => o.label)
const overallIndex = computed(() =>
  Math.max(0, overallOptions.findIndex((o) => o.value === overall.value))
)

const resultStatusOptions = [
  { value: 'pass', label: '合格' },
  { value: 'fail', label: '不合格' },
  { value: 'na', label: '不适用' }
]
const resultStatusLabels = resultStatusOptions.map((o) => o.label)

const editable = computed(() => {
  const st = String(exec.value?.status ?? '')
  const ist = String(item.value?.status ?? '')
  return (st === 'draft' || st === 'in_progress' || st === 'pending') && ist !== 'completed'
})

function statusLabel(s: unknown) {
  return resolveStatusLabel('ops_execution_status', s) || String(s ?? '—')
}
function channelLabel(s: unknown) {
  return resolveStatusLabel('execution_channel', s) || '—'
}
function resultStatusLabel(s: unknown) {
  return resolveStatusLabel('metrology_result', s) || String(s ?? '—')
}
function resultStatusIndex(s: unknown) {
  const i = resultStatusOptions.findIndex((o) => o.value === String(s ?? ''))
  return i >= 0 ? i : 0
}

function onOverall(e: { detail: { value: string } }) {
  overall.value = overallOptions[Number(e.detail.value) || 0]?.value || 'pass'
}
function onResultStatus(i: number, e: { detail: { value: string } }) {
  const v = resultStatusOptions[Number(e.detail.value) || 0]?.value || 'pass'
  results.value[i] = { ...results.value[i], result_status: v }
}

onLoad((q) => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  executionId.value = String(q?.executionId || '')
  itemId.value = String(q?.itemId || '')
  load()
})

async function load() {
  loading.value = true
  try {
    const data = await http.get<Record<string, unknown>>(`/metrology/execution/${executionId.value}`)
    exec.value = data
    const items = Array.isArray(data?.items) ? (data.items as Record<string, unknown>[]) : []
    item.value = items.find((it) => String(it.id) === itemId.value) || items[0] || null
    if (item.value?.id) itemId.value = String(item.value.id)
    overall.value = String(item.value?.overall_result ?? 'pass')
    certNo.value = String(item.value?.certificate_no ?? '')
    remark.value = String(item.value?.remark ?? '')
    const rawResults = item.value?.results
    results.value = Array.isArray(rawResults)
      ? rawResults.map((r) => ({ ...(r as Record<string, unknown>) }))
      : []
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

async function complete() {
  if (!editable.value) return
  saving.value = true
  try {
    const st = String(exec.value?.status ?? '')
    if (st === 'draft' || st === 'pending') {
      await http.post(`/metrology/execution/${executionId.value}/start`, { client: 'mp' })
    }
    await http.post(`/metrology/execution/item/${itemId.value}/complete`, {
      client: 'mp',
      overall_result: overall.value,
      certificate_no: certNo.value.trim() || null,
      remark: remark.value.trim() || null,
      results: results.value.map((r) => ({
        id: r.id,
        result_status: r.result_status,
        result_value: r.result_value,
        remark: r.remark
      }))
    })
    uni.showToast({ title: '已完成', icon: 'success' })
    setTimeout(() => uni.navigateBack(), 600)
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '提交失败', icon: 'none' })
  } finally {
    saving.value = false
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
.title {
  display: block;
  font-size: 30rpx;
  font-weight: 600;
}
.meta {
  display: block;
  margin-top: 6rpx;
  font-size: 24rpx;
  color: $meis-text-secondary;
}
.field {
  margin-bottom: 20rpx;
}
.label {
  display: block;
  font-size: 24rpx;
  color: $meis-text-secondary;
  margin-bottom: 8rpx;
}
.input,
.picker,
.textarea {
  width: 100%;
  box-sizing: border-box;
  background: #f7f8fa;
  border-radius: 8rpx;
  padding: 16rpx 20rpx;
  font-size: 28rpx;
}
.textarea {
  min-height: 120rpx;
}
.result-row {
  border-top: 1px solid $meis-border;
  padding-top: 16rpx;
  margin-top: 16rpx;
}
.result-title {
  display: block;
  font-size: 26rpx;
  font-weight: 500;
  margin-bottom: 8rpx;
}
.empty {
  text-align: center;
  padding: 80rpx 0;
  color: $meis-text-secondary;
}
</style>
