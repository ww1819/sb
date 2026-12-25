<template>
  <view class="hub">
    <view class="toolbar">
      <button type="primary" size="mini" @click="scanAndExecute">扫码执行</button>
      <button size="mini" @click="manualSearch">搜索设备</button>
      <button size="mini" @click="loadDue">刷新到期</button>
    </view>

    <view class="section-label">到期计划明细</view>
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!dueItems.length" class="empty">暂无到期项</view>
    <view
      v-for="(row, idx) in dueItems"
      :key="String(row.id || idx)"
      class="due-item"
      @click="onDueTap(row)"
    >
      <text class="due-title">{{ row.device_name || row.device_code || '设备' }}</text>
      <text class="due-meta">
        {{ row.device_code || '' }} · {{ row.plan_no || '' }} · 到期 {{ formatDisplayDate(row.next_due_date) }}
      </text>
    </view>

    <!-- 通用可选列表（突破 ActionSheet 6 条） -->
    <view v-if="picker.visible" class="overlay" @click="closePicker">
      <view class="sheet" @click.stop>
        <view class="sheet-title">{{ picker.title }}</view>
        <scroll-view scroll-y class="sheet-list">
          <view
            v-for="(row, idx) in picker.rows"
            :key="String(row.key || idx)"
            class="sheet-row"
            @click="onPickRow(idx)"
          >
            <text class="sheet-row-title">{{ row.title }}</text>
            <text v-if="row.subtitle" class="sheet-row-sub">{{ row.subtitle }}</text>
          </view>
          <view v-if="!picker.rows.length" class="empty">暂无数据</view>
        </scroll-view>
        <button size="mini" @click="closePicker">取消</button>
      </view>
    </view>

    <!-- 直开表单 -->
    <view v-if="adhoc.visible" class="overlay" @click="closeAdhoc">
      <view class="sheet adhoc-sheet" @click.stop>
        <view class="sheet-title">无计划直开</view>
        <view class="form-row" @click="pickTemplate">
          <text class="label">模板</text>
          <text class="value">{{ adhoc.templateName || '请选择' }}</text>
        </view>
        <view class="form-row" @click="pickLevel">
          <text class="label">{{ cfg.levelLabel }}</text>
          <text class="value">{{ adhoc.levelLabel || '请选择' }}</text>
        </view>
        <view class="form-row">
          <text class="label">周期类型</text>
          <picker :range="cycleTypeLabels" :value="cycleTypeIndex" @change="onCycleTypeChange">
            <text class="value">{{ cycleTypeLabels[cycleTypeIndex] }}</text>
          </picker>
        </view>
        <view class="form-row">
          <text class="label">周期值</text>
          <input v-model="adhoc.cycleValue" class="input" type="number" placeholder="如 1" />
        </view>
        <view class="hint">周期天数：{{ adhocCycleDays ?? '—' }}</view>
        <view class="form-row">
          <text class="label">执行日期</text>
          <picker mode="date" :value="adhoc.plannedDate" @change="onPlannedDateChange">
            <text class="value">{{ adhoc.plannedDate }}</text>
          </picker>
        </view>
        <view class="hint">起止默认 {{ adhoc.plannedDate }} 00:00:00 ～ 23:59:59</view>
        <view class="adhoc-actions">
          <button size="mini" @click="closeAdhoc">取消</button>
          <button type="primary" size="mini" :loading="adhoc.saving" @click="submitAdhoc">创建</button>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { OPS_MODULES, type OpsModule, type OpsModuleConfig } from '@/config/ops'
import { useAuthStore } from '@/stores/auth'
import { calcCycleDays, todayYmd } from '@/utils/cycleDays'
import { formatDisplayDate, toDateParam } from '@/utils/datetime'
import { scanBarcode } from '@/utils/scanCode'
import { opsExecItemStatusLabel, resolveStatusLabel, resolveStatusLabelAny } from '@/utils/statusLabels'

const auth = useAuthStore()
const moduleKey = ref<OpsModule>('maintain')
const cfg = ref<OpsModuleConfig>(OPS_MODULES.maintain)
const dueItems = ref<Record<string, unknown>[]>([])
const loading = ref(false)

type PickerRow = { key?: string; title: string; subtitle?: string; raw: Record<string, unknown> }
const picker = reactive({
  visible: false,
  title: '',
  rows: [] as PickerRow[],
  onSelect: null as null | ((row: Record<string, unknown>) => void)
})

const cycleTypes = ['day', 'week', 'month', 'year'] as const
const cycleTypeLabels = ['天', '周', '月', '年']
const adhoc = reactive({
  visible: false,
  saving: false,
  device: null as Record<string, unknown> | null,
  templates: [] as Record<string, unknown>[],
  levels: [] as Record<string, unknown>[],
  templateId: '',
  templateName: '',
  levelId: '',
  level: '',
  levelLabel: '',
  cycleType: 'month' as string,
  cycleValue: '1',
  plannedDate: todayYmd()
})

const cycleTypeIndex = computed(() => {
  const i = cycleTypes.indexOf(adhoc.cycleType as (typeof cycleTypes)[number])
  return i >= 0 ? i : 2
})

const adhocCycleDays = computed(() =>
  calcCycleDays(adhoc.cycleType, Number(adhoc.cycleValue))
)

onLoad((query) => {
  const m = (query?.module as OpsModule) || 'maintain'
  moduleKey.value = m in OPS_MODULES ? m : 'maintain'
  cfg.value = OPS_MODULES[moduleKey.value]
  uni.setNavigationBarTitle({ title: cfg.value.title })
})

onShow(() => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  loadDue()
})

function onPlannedDateChange(e: { detail: { value: string } }) {
  adhoc.plannedDate = toDateParam(e.detail.value) || todayYmd()
}

function closePicker() {
  picker.visible = false
  picker.rows = []
  picker.onSelect = null
}

function openPicker(title: string, rows: PickerRow[], onSelect: (row: Record<string, unknown>) => void) {
  picker.title = title
  picker.rows = rows
  picker.onSelect = onSelect
  picker.visible = true
}

function onPickRow(idx: number) {
  const row = picker.rows[idx]
  const cb = picker.onSelect
  closePicker()
  if (row && cb) cb(row.raw)
}

async function loadDue() {
  loading.value = true
  try {
    const raw = await http.get<unknown>(cfg.value.planDuePath)
    const list = Array.isArray(raw) ? raw : (raw as { records?: unknown[] })?.records || []
    dueItems.value = list.map((e) => ({ ...(e as object) })) as Record<string, unknown>[]
  } catch {
    dueItems.value = []
  } finally {
    loading.value = false
  }
}

async function scanAndExecute() {
  const code = await scanBarcode()
  if (!code) return
  openByQuery(code)
}

function manualSearch() {
  uni.showModal({
    title: '搜索设备',
    editable: true,
    placeholderText: '编码 / 名称 / 首拼',
    success: (res) => {
      if (res.confirm && res.content) openByQuery(res.content.trim())
    }
  })
}

async function openByQuery(code: string) {
  uni.showLoading({ title: '查找设备' })
  try {
    const list = await http.get<Record<string, unknown>[]>('/repair/workorder/devices/lookup', {
      q: code
    })
    const devices = Array.isArray(list) ? list : []
    if (!devices.length) {
      uni.showToast({ title: '未找到设备', icon: 'none' })
      return
    }
    if (devices.length === 1) {
      await openDeviceTasks(devices[0])
      return
    }
    openPicker(
      '选择设备',
      devices.map((d) => ({
        key: String(d.id || ''),
        title: String(d.device_name || d.device_code || '设备'),
        subtitle: [d.device_code, d.dept_name, d.pinyin_code].filter(Boolean).join(' · '),
        raw: d
      })),
      (d) => {
        void openDeviceTasks(d)
      }
    )
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '查找失败', icon: 'none' })
  } finally {
    uni.hideLoading()
  }
}

async function onDueTap(row: Record<string, unknown>) {
  if (row.device_id || row.device_code) {
    await openDeviceTasks({
      id: row.device_id,
      device_code: row.device_code,
      device_name: row.device_name,
      dept_id: row.dept_id,
      dept_name: row.dept_name
    })
  }
}

async function openDeviceTasks(device: Record<string, unknown>) {
  const deviceId = device.id?.toString()
  if (!deviceId) return
  uni.showActionSheet({
    itemList: ['新增执行单', '申请纳入计划', '执行明细', '确认明细'],
    success: async (r) => {
      if (r.tapIndex === 0) await createAdHoc(device)
      else if (r.tapIndex === 1) await applyInclude(device)
      else if (r.tapIndex === 2) await pickOpenItem(device, false)
      else if (r.tapIndex === 3) await pickOpenItem(device, true)
    }
  })
}

async function applyInclude(device: Record<string, unknown>) {
  try {
    uni.showLoading({ title: '加载计划' })
    const raw = await http.get<Record<string, unknown>[]>(
      `/${cfg.value.module}/plan/include-request/approved-plans`,
      { device_ids: String(device.id || '') }
    )
    const plans = Array.isArray(raw) ? raw : []
    uni.hideLoading()
    if (!plans.length) {
      uni.showToast({ title: '暂无可申请计划', icon: 'none' })
      return
    }
    openPicker(
      '申请纳入计划',
      plans.map((p) => ({
        key: String(p.id || ''),
        title: String(p.plan_name || p.plan_no || p.id || ''),
        subtitle: [
          p.plan_no,
          p.template_name,
          p.type_label,
          p.dept_name,
          p.cycle_days != null ? `${p.cycle_days}天` : '',
          p.next_due_date ? `到期 ${formatDisplayDate(p.next_due_date)}` : '',
          p.item_count != null ? `明细 ${p.item_count}` : ''
        ]
          .filter(Boolean)
          .join(' · '),
        raw: p
      })),
      async (plan) => {
        try {
          uni.showLoading({ title: '提交中' })
          await http.post(`/${cfg.value.module}/plan/include-request`, {
            client: 'mp',
            plan_id: plan.id,
            device_id: device.id,
            device_code: device.device_code,
            device_name: device.device_name,
            dept_id: device.dept_id
          })
          uni.showToast({ title: '已提交，待 Web 确认（申请途径：小程序）', icon: 'none', duration: 2500 })
        } catch (e: unknown) {
          uni.showToast({ title: e instanceof Error ? e.message : '提交失败', icon: 'none' })
        } finally {
          uni.hideLoading()
        }
      }
    )
  } catch (e: unknown) {
    uni.hideLoading()
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  }
}

async function pickOpenItem(device: Record<string, unknown>, forConfirm: boolean) {
  const deviceId = device.id?.toString()
  if (!deviceId) return
  try {
    uni.showLoading({ title: '加载明细' })
    const raw = await http.get<Record<string, unknown>[]>(
      `${cfg.value.executionBase}/by-device/${deviceId}`,
      { openOnly: true }
    )
    let items = Array.isArray(raw) ? raw : []
    // 执行入口不列已确认；确认入口也不列已确认
    items = items.filter((it) => String(it.status || '') !== 'confirmed')
    uni.hideLoading()
    if (!items.length) {
      uni.showToast({
        title: forConfirm ? '暂无可确认明细' : '暂无待执行明细',
        icon: 'none'
      })
      return
    }
    openPicker(
      forConfirm ? '确认明细' : '执行明细',
      items.map((it) => {
        const st = String(it.status || '')
        const execSt = it.execution_status
        const itemLabel = opsExecItemStatusLabel(st)
        const execLabel = resolveStatusLabelAny(['ops_execution_status', 'maintain_exec_status'], execSt)
        return {
          key: String(it.id || ''),
          title: String(it.execution_no || it.id || ''),
          subtitle: forConfirm
            ? `${itemLabel} · ${resolveStatusLabel('ops_source_type', it.source_type)}`
            : `${execLabel} · ${itemLabel}${st === 'completed' ? '（可修改）' : ''}`,
          raw: it
        }
      }),
      async (it) => {
        if (forConfirm) {
          const itemId = it.id?.toString()
          if (!itemId) return
          const ok = await new Promise<boolean>((resolve) => {
            uni.showModal({
              title: '确认明细',
              content:
                String(it.status) === 'completed'
                  ? '确认该设备执行结果？'
                  : '结果未填完也可确认，将自动完成后再确认。是否继续？',
              success: (m) => resolve(!!m.confirm)
            })
          })
          if (!ok) return
          try {
            await http.post(`${cfg.value.executionBase}/item/${itemId}/confirm`, { client: 'mp' })
            uni.showToast({ title: '已确认', icon: 'success' })
          } catch (e: unknown) {
            uni.showToast({
              title: e instanceof Error ? e.message : '确认失败',
              icon: 'none'
            })
          }
          return
        }
        const execId = it.execution_id?.toString()
        const itemId = it.id?.toString()
        if (execId && itemId) openDetail(execId, itemId)
      }
    )
  } catch (e: unknown) {
    uni.hideLoading()
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  }
}

function levelOptionLabel(o: Record<string, unknown>) {
  const name = String(o[cfg.value.levelOptionLabelKey] || '')
  const code = String(o[cfg.value.levelOptionCodeKey] || '')
  if (name && code) return `${name}（${code}）`
  return name || code || String(o.id || '')
}

function matchLevelId(t: Record<string, unknown> | null | undefined) {
  if (!t || !adhoc.levels.length) return ''
  const fromId = String(t[cfg.value.levelIdField] || '')
  if (fromId && adhoc.levels.some((o) => String(o.id) === fromId)) return fromId
  const codeOrName =
    String(t[cfg.value.levelField] || '') ||
    String(t.maintenance_level || '') ||
    String(t.inspection_type || '') ||
    String(t.inspection_type_name || '') ||
    String(t.pm_type || '') ||
    String(t.type_name || '')
  if (!codeOrName) return ''
  const hit = adhoc.levels.find(
    (o) =>
      String(o[cfg.value.levelOptionCodeKey] || '') === codeOrName ||
      String(o[cfg.value.levelOptionLabelKey] || '') === codeOrName
  )
  return hit ? String(hit.id) : ''
}

function applyLevel(o: Record<string, unknown>) {
  adhoc.levelId = String(o.id || '')
  adhoc.level = String(o[cfg.value.levelOptionCodeKey] || o[cfg.value.levelOptionLabelKey] || '')
  adhoc.levelLabel = levelOptionLabel(o)
}

function levelFromTemplate(t: Record<string, unknown>) {
  return (
    String(t[cfg.value.levelField] || '') ||
    String(t.maintenance_level || '') ||
    String(t.inspection_type || '') ||
    String(t.pm_type || '') ||
    ''
  )
}

function applyTemplate(t: Record<string, unknown>) {
  adhoc.templateId = String(t.id || '')
  adhoc.templateName = String(t.template_name || t.id || '')
  const lid = matchLevelId(t)
  if (lid) {
    const row = adhoc.levels.find((o) => String(o.id) === lid)
    if (row) applyLevel(row)
  }
  if (t.cycle_type) adhoc.cycleType = String(t.cycle_type)
  if (t.cycle_value != null && t.cycle_value !== '') adhoc.cycleValue = String(t.cycle_value)
}

function pickTemplate() {
  openPicker(
    '选择模板',
    adhoc.templates.map((t) => ({
      key: String(t.id || ''),
      title: String(t.template_name || t.id || ''),
      subtitle: levelFromTemplate(t) || undefined,
      raw: t
    })),
    (t) => applyTemplate(t)
  )
}

function pickLevel() {
  if (!adhoc.levels.length) {
    uni.showToast({ title: `暂无${cfg.value.levelLabel}`, icon: 'none' })
    return
  }
  openPicker(
    `选择${cfg.value.levelLabel}`,
    adhoc.levels.map((o) => ({
      key: String(o.id || ''),
      title: levelOptionLabel(o),
      raw: o
    })),
    (o) => applyLevel(o)
  )
}

function onCycleTypeChange(e: { detail: { value: string } }) {
  const idx = Number(e.detail.value)
  adhoc.cycleType = cycleTypes[idx] || 'month'
}

function closeAdhoc() {
  adhoc.visible = false
  adhoc.saving = false
  adhoc.device = null
}

async function createAdHoc(device: Record<string, unknown>) {
  let templates: Record<string, unknown>[] = []
  let levels: Record<string, unknown>[] = []
  try {
    const raw = await http.get<unknown>(cfg.value.templateListPath, { limit: 50 })
    const list = Array.isArray(raw) ? raw : (raw as { records?: unknown[] })?.records || []
    templates = list.map((e) => ({ ...(e as object) })) as Record<string, unknown>[]
  } catch {
    templates = []
  }
  try {
    const raw = await http.get<unknown>(cfg.value.levelListPath, { limit: 100 })
    const list = Array.isArray(raw) ? raw : (raw as { records?: unknown[] })?.records || []
    levels = list.map((e) => ({ ...(e as object) })) as Record<string, unknown>[]
  } catch {
    levels = []
  }
  if (!templates.length) {
    uni.showToast({ title: '暂无可用模板', icon: 'none' })
    return
  }
  if (!levels.length) {
    uni.showToast({ title: `暂无${cfg.value.levelLabel}主数据`, icon: 'none' })
    return
  }
  adhoc.device = device
  adhoc.templates = templates
  adhoc.levels = levels
  adhoc.plannedDate = todayYmd()
  adhoc.cycleType = 'month'
  adhoc.cycleValue = '1'
  adhoc.levelId = ''
  adhoc.level = ''
  adhoc.levelLabel = ''
  applyTemplate(templates[0])
  if (!adhoc.levelId && levels[0]) applyLevel(levels[0])
  adhoc.visible = true
}

async function submitAdhoc() {
  if (!adhoc.device || !adhoc.templateId) {
    uni.showToast({ title: '请选择模板', icon: 'none' })
    return
  }
  if (!adhoc.levelId) {
    uni.showToast({ title: `请选择${cfg.value.levelLabel}`, icon: 'none' })
    return
  }
  const cycleValue = Number(adhoc.cycleValue)
  const cycleDays = calcCycleDays(adhoc.cycleType, cycleValue)
  if (!Number.isFinite(cycleValue) || cycleValue <= 0 || cycleDays == null) {
    uni.showToast({ title: '请填写有效周期', icon: 'none' })
    return
  }
  const plannedDate = adhoc.plannedDate || todayYmd()
  adhoc.saving = true
  try {
    const body: Record<string, unknown> = {
      template_id: adhoc.templateId,
      template_name: adhoc.templateName,
      [cfg.value.levelIdField]: adhoc.levelId,
      [cfg.value.levelField]: adhoc.level.trim(),
      device_id: adhoc.device.id,
      cycle_type: adhoc.cycleType,
      cycle_value: cycleValue,
      cycle_days: cycleDays,
      planned_date: plannedDate,
      execute_start_time: `${plannedDate} 00:00:00`,
      execute_end_time: `${plannedDate} 23:59:59`,
      client: 'mp'
    }
    const created = await http.post<Record<string, unknown>>(
      `${cfg.value.executionBase}/ad-hoc`,
      body
    )
    const execId = created?.id?.toString()
    if (!execId) throw new Error('创建失败')
    const detail = await http.get<Record<string, unknown>>(`${cfg.value.executionBase}/${execId}`)
    const items = Array.isArray(detail?.items) ? (detail.items as Record<string, unknown>[]) : []
    let itemId = items.find((it) => String(it.device_id) === String(adhoc.device?.id))?.id
    if (!itemId && items[0]) itemId = items[0].id
    closeAdhoc()
    if (itemId) openDetail(execId, String(itemId))
    loadDue()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '创建失败', icon: 'none' })
  } finally {
    adhoc.saving = false
  }
}

function openDetail(execId: string, itemId: string) {
  uni.navigateTo({
    url: `/pages/ops/detail?module=${moduleKey.value}&executionId=${execId}&itemId=${itemId}`
  })
}
</script>

<style lang="scss" scoped>
@import '../../uni.scss';

.hub {
  min-height: 100vh;
  padding: 24rpx 24rpx 48rpx;
  background: $meis-page-bg;
  box-sizing: border-box;
}
.toolbar {
  display: flex;
  gap: 12rpx;
  margin-bottom: 24rpx;
  flex-wrap: wrap;
}
.toolbar button {
  margin: 0;
}
.section-label {
  font-size: 24rpx;
  color: $meis-text-muted;
  margin: 0 8rpx 16rpx;
}
.empty {
  text-align: center;
  color: $meis-text-muted;
  padding: 48rpx;
  font-size: 26rpx;
}
.due-item {
  background: #fff;
  border-radius: $meis-radius-lg;
  padding: 28rpx 24rpx;
  margin-bottom: 16rpx;
  border: 1px solid $meis-border;
}
.due-title {
  display: block;
  font-size: 30rpx;
  font-weight: 600;
  color: $meis-text;
}
.due-meta {
  display: block;
  margin-top: 8rpx;
  font-size: 24rpx;
  color: $meis-text-secondary;
}
.overlay {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.4);
  z-index: 1000;
  display: flex;
  align-items: flex-end;
}
.sheet {
  width: 100%;
  max-height: 70vh;
  background: #fff;
  border-radius: 20rpx 20rpx 0 0;
  padding: 28rpx 28rpx 40rpx;
  box-sizing: border-box;
}
.adhoc-sheet {
  max-height: 85vh;
}
.sheet-title {
  font-size: 32rpx;
  font-weight: 600;
  margin-bottom: 20rpx;
  color: $meis-text;
}
.sheet-list {
  max-height: 52vh;
  margin-bottom: 20rpx;
}
.sheet-row {
  padding: 22rpx 8rpx;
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
.form-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  padding: 18rpx 0;
  border-bottom: 1px solid $meis-border;
}
.form-row .label {
  flex-shrink: 0;
  font-size: 28rpx;
  color: $meis-text-secondary;
}
.form-row .value,
.form-row .input {
  flex: 1;
  text-align: right;
  font-size: 28rpx;
  color: $meis-text;
}
.hint {
  margin: 12rpx 0;
  font-size: 24rpx;
  color: $meis-text-muted;
}
.adhoc-actions {
  display: flex;
  justify-content: flex-end;
  gap: 16rpx;
  margin-top: 24rpx;
}
</style>
