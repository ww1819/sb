<template>
  <view class="page">
    <view class="hint">不强制阶段顺序；保存后可在列表裁定通过/驳回。</view>
    <view v-if="!editable" class="hint">裁定结果：{{ resolveStatusLabel('lifecycle_result', result) }}</view>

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

    <view v-if="stage === 'engineer_review'" class="section">
      <text class="section-title">工程师审核清单</text>
      <picker :range="checkOptions" range-key="label" :value="checkIndex(chkParamOk)" :disabled="!editable" @change="(e) => onCheckChange('param', e)">
        <view class="field">
          <text class="label">参数符合</text>
          <text class="value">{{ checkLabel(chkParamOk) }}</text>
        </view>
      </picker>
      <picker :range="checkOptions" range-key="label" :value="checkIndex(chkSiteOk)" :disabled="!editable" @change="(e) => onCheckChange('site', e)">
        <view class="field">
          <text class="label">场地符合</text>
          <text class="value">{{ checkLabel(chkSiteOk) }}</text>
        </view>
      </picker>
      <picker :range="checkOptions" range-key="label" :value="checkIndex(chkQualOk)" :disabled="!editable" @change="(e) => onCheckChange('qual', e)">
        <view class="field">
          <text class="label">资质符合</text>
          <text class="value">{{ checkLabel(chkQualOk) }}</text>
        </view>
      </picker>
      <view class="field col">
        <text class="label">利用率说明</text>
        <textarea v-model="utilizationNote" class="textarea" :disabled="!editable" maxlength="1000" />
      </view>
      <view class="field col">
        <text class="label">TCO 初审</text>
        <textarea v-model="tcoPrecheckNote" class="textarea" :disabled="!editable" maxlength="1000" />
      </view>
    </view>

    <view v-if="stage === 'argumentation'" class="section">
      <text class="section-title">论证 TCO</text>
      <picker :range="demoOptions" range-key="label" :value="demoIndex" :disabled="!editable" @change="onDemoChange">
        <view class="field">
          <text class="label">论证等级</text>
          <text class="value">{{ demoLabel }}</text>
        </view>
      </picker>
      <view class="field">
        <text class="label">年服务量</text>
        <input v-model="annualVolume" class="input" type="number" :disabled="!editable" />
      </view>
      <view class="field">
        <text class="label">设备原值</text>
        <input v-model="equipOriginalValue" class="input" type="digit" :disabled="!editable" />
      </view>
      <view class="field">
        <text class="label">年维保</text>
        <input v-model="annualMaint" class="input" type="digit" :disabled="!editable" />
      </view>
      <view class="field">
        <text class="label">年耗材</text>
        <input v-model="annualConsumable" class="input" type="digit" :disabled="!editable" />
      </view>
      <view class="field">
        <text class="label">年能耗</text>
        <input v-model="annualEnergy" class="input" type="digit" :disabled="!editable" />
      </view>
      <view class="field">
        <text class="label">年人工</text>
        <input v-model="annualLabor" class="input" type="digit" :disabled="!editable" />
      </view>
      <view class="field">
        <text class="label">年运行成本</text>
        <text class="value">{{ annualOperating.toFixed(2) }}</text>
      </view>
      <view class="field">
        <text class="label">单位服务成本</text>
        <text class="value">{{ unitServiceCostText }}</text>
      </view>
      <view class="field">
        <text class="label">回收周期(年)</text>
        <input v-model="paybackYears" class="input" type="digit" :disabled="!editable" />
      </view>
      <view class="field col">
        <text class="label">互补性说明</text>
        <textarea v-model="complementarityNote" class="textarea" :disabled="!editable" maxlength="1000" />
      </view>
      <view class="field">
        <text class="label">采购建议</text>
        <input v-model="procurementSuggestion" class="input" :disabled="!editable" />
      </view>
    </view>

    <view v-if="stage === 'argumentation'" class="section">
      <view class="section-head">
        <text class="section-title">专家意见</text>
        <text v-if="editable" class="link-btn" @click="addExpert">添加</text>
      </view>
      <view v-if="!experts.length" class="empty-inline">暂无专家意见</view>
      <view v-for="(row, idx) in experts" :key="row._key" class="expert-card">
        <view class="expert-head">
          <text class="expert-title">专家 {{ idx + 1 }}</text>
          <text v-if="editable" class="link-btn danger" @click="removeExpert(idx)">删除</text>
        </view>
        <view class="field col">
          <text class="label">姓名（必填）</text>
          <input v-model="row.expert_name" class="input" :disabled="!editable" placeholder="必填" />
        </view>
        <view class="field col">
          <text class="label">单位</text>
          <input v-model="row.organization" class="input" :disabled="!editable" />
        </view>
        <view class="field col">
          <text class="label">职称</text>
          <input v-model="row.title" class="input" :disabled="!editable" />
        </view>
        <picker
          :range="recommendOptions"
          range-key="label"
          :value="recommendIndex(row.recommend)"
          :disabled="!editable"
          @change="(e) => onRecommendChange(idx, e)"
        >
          <view class="field">
            <text class="label">建议</text>
            <text class="value">{{ recommendLabel(row.recommend) }}</text>
          </view>
        </picker>
        <view class="field col">
          <text class="label">意见</text>
          <textarea v-model="row.opinion" class="textarea" :disabled="!editable" maxlength="2000" />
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
const chkParamOk = ref<number | undefined>()
const chkSiteOk = ref<number | undefined>()
const chkQualOk = ref<number | undefined>()
const utilizationNote = ref('')
const tcoPrecheckNote = ref('')
const demoLevel = ref('')
const annualVolume = ref('')
const equipOriginalValue = ref('')
const annualMaint = ref('')
const paybackYears = ref('')
const annualConsumable = ref('')
const annualEnergy = ref('')
const annualLabor = ref('')
const complementarityNote = ref('')
const procurementSuggestion = ref('')
type ExpertRow = {
  _key: string
  expert_name: string
  organization: string
  title: string
  recommend: string
  opinion: string
}
let expertKeySeq = 0
function nextExpertKey() {
  expertKeySeq += 1
  return `exp-${expertKeySeq}`
}
function blankExpert(): ExpertRow {
  return {
    _key: nextExpertKey(),
    expert_name: '',
    organization: '',
    title: '',
    recommend: '',
    opinion: ''
  }
}
const experts = ref<ExpertRow[]>([])
const checkOptions = [
  { value: '', label: '未填' },
  { value: 1, label: '符合' },
  { value: 0, label: '不符合' }
]
const demoOptions = [
  { value: '', label: '未填' },
  { value: 'routine', label: resolveStatusLabel('demo_level', 'routine') },
  { value: 'class_b', label: resolveStatusLabel('demo_level', 'class_b') },
  { value: 'class_a', label: resolveStatusLabel('demo_level', 'class_a') }
]
const recommendOptions = [
  { value: '', label: '未填' },
  { value: 'agree', label: resolveStatusLabel('expert_recommend', 'agree') },
  { value: 'disagree', label: resolveStatusLabel('expert_recommend', 'disagree') },
  { value: 'conditional', label: resolveStatusLabel('expert_recommend', 'conditional') }
]
function recommendLabel(code: string) {
  if (!code) return '未填'
  return resolveStatusLabel('expert_recommend', code)
}
function recommendIndex(code: string) {
  const i = recommendOptions.findIndex((o) => o.value === code)
  return i >= 0 ? i : 0
}
function onRecommendChange(idx: number, e: { detail: { value: string } }) {
  const i = Number(e.detail.value)
  const row = experts.value[idx]
  if (!row) return
  row.recommend = String(recommendOptions[i]?.value || '')
}
function addExpert() {
  experts.value.push(blankExpert())
}
function removeExpert(idx: number) {
  experts.value.splice(idx, 1)
}
function isExpertBlank(row: ExpertRow) {
  return (
    !row.expert_name.trim() &&
    !row.organization.trim() &&
    !row.title.trim() &&
    !row.recommend &&
    !row.opinion.trim()
  )
}
function checkLabel(v: number | undefined) {
  if (v === 1) return '符合'
  if (v === 0) return '不符合'
  return '未填'
}
function checkIndex(v: number | undefined) {
  if (v === 1) return 1
  if (v === 0) return 2
  return 0
}
function onCheckChange(kind: 'param' | 'site' | 'qual', e: { detail: { value: string } }) {
  const i = Number(e.detail.value)
  const val = i === 1 ? 1 : i === 2 ? 0 : undefined
  if (kind === 'param') chkParamOk.value = val
  else if (kind === 'site') chkSiteOk.value = val
  else chkQualOk.value = val
}
const demoIndex = computed(() => Math.max(0, demoOptions.findIndex((o) => o.value === demoLevel.value)))
const demoLabel = computed(() => demoOptions[demoIndex.value]?.label || '未填')
function onDemoChange(e: { detail: { value: string } }) {
  const i = Number(e.detail.value)
  demoLevel.value = String(demoOptions[i]?.value || '')
}
function numOf(s: string) {
  const n = Number(s)
  return Number.isFinite(n) ? n : 0
}
const annualOperating = computed(
  () => numOf(annualMaint.value) + numOf(annualConsumable.value) + numOf(annualEnergy.value) + numOf(annualLabor.value)
)
const unitServiceCostText = computed(() => {
  const vol = Number(annualVolume.value)
  if (!Number.isFinite(vol) || vol <= 0) return '—'
  return (annualOperating.value / vol).toFixed(4)
})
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
    uni.setNavigationBarTitle({
      title: result.value === 'draft' || result.value === 'in_progress' ? '编辑招标前阶段' : '查看招标前阶段'
    })
    chkParamOk.value = data.chk_param_ok == null || data.chk_param_ok === '' ? undefined : Number(data.chk_param_ok)
    chkSiteOk.value = data.chk_site_ok == null || data.chk_site_ok === '' ? undefined : Number(data.chk_site_ok)
    chkQualOk.value =
      data.chk_qualification_ok == null || data.chk_qualification_ok === '' ? undefined : Number(data.chk_qualification_ok)
    utilizationNote.value = data.utilization_check_note ? String(data.utilization_check_note) : ''
    tcoPrecheckNote.value = data.tco_precheck_note ? String(data.tco_precheck_note) : ''
    demoLevel.value = data.demo_level ? String(data.demo_level) : ''
    annualVolume.value = data.expected_annual_volume != null ? String(data.expected_annual_volume) : ''
    equipOriginalValue.value = data.equip_original_value != null ? String(data.equip_original_value) : ''
    annualMaint.value = data.annual_maint_cost != null ? String(data.annual_maint_cost) : ''
    paybackYears.value = data.payback_years != null ? String(data.payback_years) : ''
    annualConsumable.value = data.annual_consumable_cost != null ? String(data.annual_consumable_cost) : ''
    annualEnergy.value = data.annual_energy_cost != null ? String(data.annual_energy_cost) : ''
    annualLabor.value = data.annual_labor_cost != null ? String(data.annual_labor_cost) : ''
    complementarityNote.value = data.complementarity_note ? String(data.complementarity_note) : ''
    procurementSuggestion.value = data.procurement_suggestion ? String(data.procurement_suggestion) : ''
    const rawExperts = Array.isArray(data.experts) ? data.experts : []
    experts.value = rawExperts
      .filter((item): item is Record<string, unknown> => !!item && typeof item === 'object')
      .map((e) => ({
        _key: nextExpertKey(),
        expert_name: e.expert_name != null ? String(e.expert_name) : '',
        organization: e.organization != null ? String(e.organization) : '',
        title: e.title != null ? String(e.title) : '',
        recommend: e.recommend != null ? String(e.recommend) : '',
        opinion: e.opinion != null ? String(e.opinion) : ''
      }))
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
  const expertPayload: Record<string, unknown>[] = []
  for (let i = 0; i < experts.value.length; i++) {
    const row = experts.value[i]
    if (isExpertBlank(row)) continue
    if (!row.expert_name.trim()) {
      uni.showToast({ title: `专家意见第 ${i + 1} 行：姓名必填`, icon: 'none' })
      return
    }
    expertPayload.push({
      expert_name: row.expert_name.trim(),
      organization: row.organization.trim() || undefined,
      title: row.title.trim() || undefined,
      recommend: row.recommend || undefined,
      opinion: row.opinion.trim() || undefined
    })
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
      chk_param_ok: chkParamOk.value,
      chk_site_ok: chkSiteOk.value,
      chk_qualification_ok: chkQualOk.value,
      utilization_check_note: utilizationNote.value.trim() || undefined,
      tco_precheck_note: tcoPrecheckNote.value.trim() || undefined,
      demo_level: demoLevel.value || undefined,
      expected_annual_volume: annualVolume.value ? Number(annualVolume.value) : undefined,
      equip_original_value: equipOriginalValue.value ? Number(equipOriginalValue.value) : undefined,
      annual_maint_cost: annualMaint.value ? Number(annualMaint.value) : undefined,
      payback_years: paybackYears.value ? Number(paybackYears.value) : undefined,
      annual_consumable_cost: annualConsumable.value ? Number(annualConsumable.value) : undefined,
      annual_energy_cost: annualEnergy.value ? Number(annualEnergy.value) : undefined,
      annual_labor_cost: annualLabor.value ? Number(annualLabor.value) : undefined,
      complementarity_note: complementarityNote.value.trim() || undefined,
      procurement_suggestion: procurementSuggestion.value.trim() || undefined,
      experts: expertPayload,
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
.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
}
.section-head .section-title {
  padding-bottom: 0;
}
.link-btn {
  font-size: 26rpx;
  color: $meis-primary;
  flex-shrink: 0;
}
.link-btn.danger {
  color: #c0392b;
}
.empty-inline {
  padding: 16rpx 0 24rpx;
  font-size: 24rpx;
  color: $meis-text-muted;
}
.expert-card {
  margin: 8rpx 0 16rpx;
  padding: 8rpx 16rpx 4rpx;
  border: 1px solid $meis-border;
  border-radius: $meis-radius-lg;
  background: #fafafa;
}
.expert-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8rpx 0 4rpx;
}
.expert-title {
  font-size: 24rpx;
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
  max-height: 75vh;
  background: #fff;
  border-radius: 24rpx 24rpx 0 0;
  padding: 24rpx;
  padding-bottom: calc(24rpx + env(safe-area-inset-bottom));
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  min-height: 0;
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
  flex: 1;
  min-height: 200rpx;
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
