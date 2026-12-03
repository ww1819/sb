<template>
  <view class="page">
    <view class="hint">不强制阶段顺序；保存后可在列表裁定通过/驳回。</view>

    <view class="section">
      <text class="section-title">基本信息</text>
      <picker
        v-if="editable"
        :range="stageOptions"
        range-key="label"
        :value="stageIndex"
        @change="onStageChange"
      >
        <view class="field">
          <text class="label">阶段</text>
          <text class="value">{{ stageLabel(stage) }}</text>
        </view>
      </picker>
      <view v-else class="field">
        <text class="label">阶段</text>
        <text class="value">{{ stageLabel(stage) }}</text>
      </view>

      <view class="field" @click="editable && openPlanPicker()">
        <text class="label">采购计划</text>
        <text class="value link">{{ planLabel || '请选择（必填）' }}</text>
      </view>

      <view class="field">
        <text class="label">预算金额</text>
        <view class="amount-wrap">
          <input
            v-model="estimatedAmount"
            class="input amount"
            type="digit"
            :disabled="!editable"
            placeholder="可选"
          />
          <text class="unit">元</text>
        </view>
      </view>
    </view>

    <view class="section">
      <text class="section-title">说明与附件</text>
      <view class="field col">
        <text class="label">标题</text>
        <input v-model="title" class="input" :disabled="!editable" placeholder="可选" />
      </view>
      <view class="field col">
        <text class="label">摘要</text>
        <textarea
          v-model="summary"
          class="textarea"
          :disabled="!editable"
          placeholder="可选"
          maxlength="2000"
        />
      </view>
      <view class="field col">
        <text class="label">附件 URL</text>
        <input v-model="attachmentUrl" class="input" :disabled="!editable" placeholder="可选" />
      </view>
      <view class="field col">
        <text class="label">备注</text>
        <textarea
          v-model="remark"
          class="textarea"
          :disabled="!editable"
          placeholder="可选"
          maxlength="1000"
        />
      </view>
    </view>

    <view v-if="editable" class="actions">
      <button type="primary" :loading="saving" @click="save">保存</button>
    </view>
    <view v-else class="hint-ro">当前结果不可编辑</view>

    <view v-if="picker.visible" class="overlay" @click="closePicker">
      <view class="sheet" @click.stop>
        <view class="sheet-title">选择采购计划</view>
        <view class="search-row">
          <input v-model="picker.keyword" class="search" placeholder="计划编号/名称" confirm-type="search" @confirm="loadPlans" />
          <button size="mini" @click="loadPlans">搜索</button>
        </view>
        <scroll-view scroll-y class="sheet-list">
          <view
            v-for="(row, idx) in picker.rows"
            :key="String(row.id || idx)"
            class="sheet-row"
            @click="onPickPlan(row)"
          >
            <text class="sheet-row-title">{{ row.plan_code || row.id }}</text>
            <text v-if="row.plan_name" class="sheet-row-sub">{{ row.plan_name }}</text>
          </view>
          <view v-if="!picker.rows.length" class="empty">暂无数据</view>
        </scroll-view>
        <button size="mini" @click="closePicker">取消</button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { resolveStatusLabel } from '@/utils/statusLabels'

const STAGES = [
  'demand_research',
  'engineer_review',
  'argumentation',
  'demand_submit',
  'meeting'
] as const

const auth = useAuthStore()
const id = ref('')
const stage = ref<string>('demand_research')
const planId = ref('')
const planLabel = ref('')
const title = ref('')
const summary = ref('')
const estimatedAmount = ref('')
const attachmentUrl = ref('')
const remark = ref('')
const result = ref('draft')
const saving = ref(false)
const loading = ref(false)

const editable = computed(() => result.value === 'draft' || result.value === 'in_progress')
const stageOptions = STAGES.map((s) => ({
  value: s,
  label: resolveStatusLabel('lifecycle_stage', s)
}))
const stageIndex = computed(() => Math.max(0, STAGES.indexOf(stage.value as (typeof STAGES)[number])))

function stageLabel(s: string) {
  return resolveStatusLabel('lifecycle_stage', s)
}

const picker = reactive({
  visible: false,
  keyword: '',
  rows: [] as Record<string, unknown>[]
})

onLoad((q) => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  if (q?.id) {
    id.value = String(q.id)
    loadDetail(id.value)
  }
})

function onStageChange(e: { detail: { value: string } }) {
  const i = Number(e.detail.value)
  if (!Number.isNaN(i) && STAGES[i]) stage.value = STAGES[i]
}

function asRecords(data: unknown): Record<string, unknown>[] {
  if (Array.isArray(data)) return data as Record<string, unknown>[]
  if (data && typeof data === 'object' && Array.isArray((data as { records?: unknown[] }).records)) {
    return (data as { records: Record<string, unknown>[] }).records
  }
  return []
}

async function loadDetail(stageId: string) {
  loading.value = true
  try {
    const data = await http.get<Record<string, unknown>>(`/purchase/front-stage/${stageId}`)
    id.value = String(data.id || stageId)
    stage.value = String(data.stage || 'demand_research')
    planId.value = data.plan_id ? String(data.plan_id) : ''
    planLabel.value = data.plan_code ? String(data.plan_code) : planId.value
    title.value = data.title ? String(data.title) : ''
    summary.value = data.summary ? String(data.summary) : ''
    estimatedAmount.value = data.estimated_amount != null && data.estimated_amount !== ''
      ? String(data.estimated_amount)
      : ''
    attachmentUrl.value = data.attachment_url ? String(data.attachment_url) : ''
    remark.value = data.remark ? String(data.remark) : ''
    result.value = data.result ? String(data.result) : 'draft'
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

async function openPlanPicker() {
  picker.visible = true
  picker.keyword = ''
  await loadPlans()
}
function closePicker() {
  picker.visible = false
}
async function loadPlans() {
  try {
    const data = await http.get<unknown>('/purchase/plan/page', {
      page: 1,
      size: 30,
      ...(picker.keyword.trim() ? { keyword: picker.keyword.trim() } : {})
    })
    picker.rows = asRecords(data)
  } catch (e: unknown) {
    picker.rows = []
    uni.showToast({ title: e instanceof Error ? e.message : '加载计划失败', icon: 'none' })
  }
}
function onPickPlan(row: Record<string, unknown>) {
  planId.value = String(row.id || '')
  planLabel.value = String(row.plan_code || row.id || '')
  closePicker()
}

async function save() {
  if (!planId.value) {
    uni.showToast({ title: '请选择采购计划', icon: 'none' })
    return
  }
  saving.value = true
  try {
    const amountRaw = estimatedAmount.value.trim()
    const body: Record<string, unknown> = {
      stage: stage.value,
      plan_id: planId.value,
      title: title.value.trim() || undefined,
      summary: summary.value.trim() || undefined,
      estimated_amount: amountRaw ? Number(amountRaw) : undefined,
      attachment_url: attachmentUrl.value.trim() || undefined,
      remark: remark.value.trim() || undefined,
      client: 'mp'
    }
    if (id.value) body.id = id.value
    const saved = await http.post<Record<string, unknown>>('/purchase/front-stage', body)
    if (saved?.id) id.value = String(saved.id)
    uni.showToast({ title: '已保存', icon: 'success' })
    setTimeout(() => uni.navigateBack(), 400)
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '保存失败', icon: 'none' })
  } finally {
    saving.value = false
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
  margin-bottom: 16rpx;
  line-height: 1.4;
}
.hint-ro {
  text-align: center;
  color: $meis-text-muted;
  padding: 24rpx;
}
.section {
  background: #fff;
  border-radius: $meis-radius-lg;
  padding: 8rpx 24rpx 8rpx;
  border: 1px solid $meis-border;
  margin-bottom: 20rpx;
}
.section-title {
  display: block;
  padding: 16rpx 0 4rpx;
  font-size: 26rpx;
  font-weight: 600;
  color: $meis-text;
}
.field {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18rpx 0;
  border-bottom: 1px solid $meis-border;
  gap: 16rpx;
  min-width: 0;
}
.field.col {
  flex-direction: column;
  align-items: stretch;
}
.field:last-child {
  border-bottom: none;
}
.label {
  font-size: 26rpx;
  color: $meis-text-secondary;
  flex-shrink: 0;
  width: 160rpx;
}
.field.col .label {
  width: auto;
}
.value {
  flex: 1;
  font-size: 28rpx;
  color: $meis-text;
  text-align: right;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.value.link {
  color: $meis-primary;
}
.amount-wrap {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 8rpx;
  min-width: 0;
  justify-content: flex-end;
}
.input {
  margin-top: 0;
  font-size: 28rpx;
  padding: 8rpx 0;
  text-align: right;
  min-width: 0;
}
.field.col .input {
  text-align: left;
  margin-top: 8rpx;
}
.amount {
  flex: 1;
  max-width: 280rpx;
}
.unit {
  font-size: 24rpx;
  color: $meis-text-muted;
  flex-shrink: 0;
}
.textarea {
  margin-top: 8rpx;
  min-height: 100rpx;
  font-size: 28rpx;
  width: 100%;
}
.actions {
  display: flex;
  flex-direction: column;
  gap: 16rpx;
}
.actions button {
  margin: 0;
}
.overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.4);
  display: flex;
  align-items: flex-end;
  z-index: 100;
}
.sheet {
  width: 100%;
  max-height: 70vh;
  background: #fff;
  border-radius: 24rpx 24rpx 0 0;
  padding: 24rpx;
  box-sizing: border-box;
}
.sheet-title {
  font-size: 30rpx;
  font-weight: 600;
  margin-bottom: 16rpx;
}
.search-row {
  display: flex;
  gap: 12rpx;
  margin-bottom: 12rpx;
  align-items: center;
}
.search {
  flex: 1;
  border: 1px solid $meis-border;
  border-radius: 8rpx;
  padding: 12rpx 16rpx;
  font-size: 26rpx;
}
.sheet-list {
  max-height: 48vh;
  margin-bottom: 12rpx;
}
.sheet-row {
  padding: 20rpx 0;
  border-bottom: 1px solid $meis-border;
}
.sheet-row-title {
  display: block;
  font-size: 28rpx;
  color: $meis-text;
}
.sheet-row-sub {
  display: block;
  margin-top: 6rpx;
  font-size: 24rpx;
  color: $meis-text-secondary;
}
.empty {
  text-align: center;
  padding: 40rpx;
  color: $meis-text-muted;
}
</style>
