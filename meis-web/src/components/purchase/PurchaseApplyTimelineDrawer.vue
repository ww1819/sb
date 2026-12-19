<template>
  <el-drawer
    v-model="visible"
    :title="title"
    direction="rtl"
    size="520px"
    append-to-body
    destroy-on-close
  >
    <div v-loading="loading" class="timeline-body">
      <el-alert
        v-if="summary?.flow_stage_label"
        :title="`当前进度：${summary.flow_stage_label}`"
        :type="alertType"
        show-icon
        :closable="false"
        class="status-alert"
      />
      <div v-if="summary" class="summary-meta">
        <span v-if="summary.plan_code">单号 {{ summary.plan_code }}</span>
        <span v-if="summary.purchase_phase_label">采购阶段 {{ summary.purchase_phase_label }}</span>
      </div>

      <div class="backfill-block">
        <div class="backfill-toolbar">
          <span class="backfill-title">补录历史节点</span>
          <el-button type="primary" link @click="openCreate">新增补录</el-button>
          <el-button link @click="() => { void loadBackfill(); void loadSlots() }">刷新</el-button>
        </div>
        <p class="backfill-hint">保存为待确认。确认后进入历程，且不可改删。节点全部确认后，须再确认补录生效并声明台数。</p>
        <div v-if="canConfirmEffective" class="effective-box">
          <el-input-number v-model="effectiveQty" :min="1" :max="500" size="small" />
          <el-select
            v-model="effectiveDeviceIds"
            multiple
            filterable
            remote
            clearable
            collapse-tags
            placeholder="可选：勾选正式台账"
            :remote-method="searchDevices"
            :loading="deviceLoading"
            size="small"
            style="min-width: 200px"
          >
            <el-option
              v-for="d in deviceOptions"
              :key="String(d.id)"
              :label="`${d.device_code || ''} ${d.device_name || ''}`"
              :value="String(d.id)"
            />
          </el-select>
          <el-select
            v-model="effectivePreIds"
            multiple
            filterable
            remote
            clearable
            collapse-tags
            placeholder="可选：勾选预台账"
            :remote-method="searchPres"
            :loading="preLoading"
            size="small"
            style="min-width: 200px"
          >
            <el-option
              v-for="d in preOptions"
              :key="String(d.id)"
              :label="`${d.pre_no || ''} ${d.device_name || ''}`"
              :value="String(d.id)"
            />
          </el-select>
          <el-button type="success" size="small" :loading="effectiveSaving" @click="confirmEffective">
            确认补录生效
          </el-button>
        </div>
        <p v-else-if="hasActiveSlots" class="backfill-hint">台份已生成，可在列表「台份」中查看与绑定。</p>
        <el-table v-loading="bfLoading" :data="backfillRows" size="small" border>
          <el-table-column label="事件" min-width="100">
            <template #default="{ row }">
              {{ resolveCodedLabel({ dictType: 'doc_event_type', value: row.event_type }) || row.event_type }}
            </template>
          </el-table-column>
          <el-table-column label="发生时间" width="150">
            <template #default="{ row }">{{ formatTime(row.occurred_at) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.confirm_status === 'confirmed' ? 'success' : 'warning'">
                {{ row.confirm_status === 'confirmed' ? '已确认' : '待确认' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <template v-if="row.confirm_status === 'draft'">
                <el-button link type="primary" @click="openEdit(row)">修改</el-button>
                <el-button link type="success" @click="onConfirm(row)">确认</el-button>
                <el-button link type="danger" @click="onDelete(row)">删除</el-button>
              </template>
              <span v-else class="locked">已生效</span>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <el-empty v-if="!loading && !events.length" description="暂无历程记录" />
      <el-timeline v-else>
        <el-timeline-item
          v-for="e in events"
          :key="String(e.id)"
          :type="itemType(e.event_type)"
          :timestamp="formatTime(e.occurred_at)"
          placement="top"
        >
          <div class="node-card">
            <div class="node-title">
              <span class="name">{{ historyEventLabel(e.event_type, e.event_type_label) }}</span>
              <el-tag v-if="e.synthesized" size="small" type="info">回补</el-tag>
              <el-tag v-if="e.backfill" size="small" type="warning">补录</el-tag>
            </div>
            <div v-if="e.operator_name" class="meta">操作人：{{ e.operator_name }}</div>
            <div v-if="e.client" class="meta">途径：{{ channelLabel(e.client) }}</div>
            <div v-if="e.remark" class="comment">{{ e.remark }}</div>
          </div>
        </el-timeline-item>
      </el-timeline>
    </div>

    <AppModal v-model="formVisible" :title="form.id ? '编辑补录' : '新增补录'" size="sm">
      <el-form label-width="100px">
        <el-form-item label="事件类型" required>
          <el-select v-model="form.event_type" style="width: 100%">
            <el-option
              v-for="t in eventTypes"
              :key="t"
              :label="resolveCodedLabel({ dictType: 'doc_event_type', value: t }) || t"
              :value="t"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="发生时间" required>
          <el-date-picker
            v-model="form.occurred_at"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="发生人">
          <RefSelect v-model="form.occurred_by" link-table="sys_user" placeholder="可选" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="将自动标注补录" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveForm">保存草稿</el-button>
      </template>
    </AppModal>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import RefSelect from '@/components/form/RefSelect.vue'
import { formatDisplayDateTime } from '@/utils/datetime'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { historyEventLabel } from '@/utils/purchaseHistory'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    planId?: string | null
    title?: string
  }>(),
  { title: '申请历程' }
)
const emit = defineEmits<{ 'update:modelValue': [v: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const loading = ref(false)
const bfLoading = ref(false)
const saving = ref(false)
const summary = ref<Record<string, unknown> | null>(null)
const events = ref<Record<string, unknown>[]>([])
const backfillRows = ref<Record<string, unknown>[]>([])
const effectiveQty = ref(1)
const effectiveDeviceIds = ref<string[]>([])
const effectivePreIds = ref<string[]>([])
const effectiveSaving = ref(false)
const deviceLoading = ref(false)
const preLoading = ref(false)
const deviceOptions = ref<Record<string, unknown>[]>([])
const preOptions = ref<Record<string, unknown>[]>([])
const hasActiveSlots = ref(false)
const canConfirmEffective = computed(() => {
  if (hasActiveSlots.value) return false
  const rows = backfillRows.value
  if (!rows.length) return false
  if (rows.some((r) => r.confirm_status === 'draft')) return false
  return rows.some((r) => r.confirm_status === 'confirmed')
})
const formVisible = ref(false)
const form = reactive({
  id: '',
  event_type: 'submit',
  occurred_at: '',
  occurred_by: '' as string,
  remark: ''
})

const eventTypes = [
  'created',
  'submit',
  'withdraw',
  'accept',
  'return',
  'reject',
  'audit_complete',
  'suspend',
  'resume',
  'confirm',
  'void'
] as const

const alertType = computed(() => {
  const s = String(summary.value?.flow_stage_label ?? '')
  if (s.includes('驳回') || s.includes('作废') || s.includes('中止')) return 'error'
  if (s.includes('挂起') || s.includes('待')) return 'warning'
  if (s.includes('通过') || s.includes('闭环')) return 'success'
  return 'info'
})

watch(
  () => [props.modelValue, props.planId] as const,
  ([open, id]) => {
    if (open && id) {
      void load(id)
      void loadBackfill()
      void loadSlots()
    }
    if (!open) {
      summary.value = null
      events.value = []
      backfillRows.value = []
      hasActiveSlots.value = false
      effectiveDeviceIds.value = []
      effectivePreIds.value = []
    }
  }
)

async function load(id: string) {
  loading.value = true
  try {
    const { data } = await http.get(`/purchase/plan/${id}/timeline`)
    const body = (data.data as Record<string, unknown>) ?? {}
    summary.value = (body.summary as Record<string, unknown>) ?? null
    events.value = (body.events as Record<string, unknown>[]) ?? []
  } catch {
    summary.value = null
    events.value = []
  } finally {
    loading.value = false
  }
}

async function loadBackfill() {
  if (!props.planId) return
  bfLoading.value = true
  try {
    const { data } = await http.get(`/purchase/plan/${props.planId}/backfill-events`)
    backfillRows.value = (data.data as Record<string, unknown>[]) ?? []
  } catch {
    backfillRows.value = []
  } finally {
    bfLoading.value = false
  }
}

async function loadSlots() {
  if (!props.planId) return
  try {
    const { data } = await http.get(`/purchase/unit-slot/by-plan/${props.planId}`)
    const rows = (data.data as Record<string, unknown>[]) ?? []
    hasActiveSlots.value = rows.some((r) => r.status === 'unbound' || r.status === 'bound')
  } catch {
    hasActiveSlots.value = false
  }
}

function openCreate() {
  form.id = ''
  form.event_type = 'submit'
  form.occurred_at = ''
  form.occurred_by = ''
  form.remark = ''
  formVisible.value = true
}

function openEdit(row: Record<string, unknown>) {
  form.id = String(row.id ?? '')
  form.event_type = String(row.event_type ?? 'submit')
  const at = String(row.occurred_at ?? '')
  form.occurred_at = at.length >= 19 ? at.slice(0, 19).replace(' ', 'T') : at
  form.occurred_by = row.occurred_by != null ? String(row.occurred_by) : ''
  form.remark = String(row.remark ?? '')
  formVisible.value = true
}

async function saveForm() {
  if (!props.planId) return
  if (!form.event_type || !form.occurred_at) {
    ElMessage.warning('请填写事件类型与发生时间')
    return
  }
  saving.value = true
  try {
    const body = {
      event_type: form.event_type,
      occurred_at: form.occurred_at,
      occurred_by: form.occurred_by || undefined,
      remark: form.remark || undefined,
      client: 'web'
    }
    if (form.id) {
      await http.put(`/purchase/plan/${props.planId}/backfill-events/${form.id}`, body)
    } else {
      await http.post(`/purchase/plan/${props.planId}/backfill-events`, body)
    }
    ElMessage.success('已保存草稿')
    formVisible.value = false
    await loadBackfill()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function searchDevices(kw: string) {
  deviceLoading.value = true
  try {
    const { data } = await http.get('/asset/device/page', { params: { page: 1, size: 20, keyword: kw } })
    deviceOptions.value = ((data?.data?.records ?? data?.data ?? []) as Record<string, unknown>[])
  } finally {
    deviceLoading.value = false
  }
}

async function searchPres(kw: string) {
  preLoading.value = true
  try {
    const { data } = await http.get('/purchase/pre-device/page', { params: { page: 1, size: 20, keyword: kw } })
    preOptions.value = ((data?.data?.records ?? data?.data ?? []) as Record<string, unknown>[])
  } finally {
    preLoading.value = false
  }
}

async function confirmEffective() {
  if (!props.planId) return
  const qty = Number(effectiveQty.value || 0)
  const picked = effectiveDeviceIds.value.length + effectivePreIds.value.length
  if (qty <= 0 && picked <= 0) {
    ElMessage.warning('请填写台数，或勾选已有设备')
    return
  }
  if (qty > 0 && picked > 0 && qty !== picked) {
    ElMessage.warning('填写的台数须与勾选设备台数一致')
    return
  }
  effectiveSaving.value = true
  try {
    await http.post(`/purchase/plan/${props.planId}/backfill-effective`, {
      quantity: qty > 0 ? qty : undefined,
      device_ids: effectiveDeviceIds.value,
      pre_device_ids: effectivePreIds.value,
      client: 'web'
    })
    ElMessage.success('补录已生效，台份已生成')
    await Promise.all([loadBackfill(), loadSlots(), load(props.planId)])
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '确认生效失败')
  } finally {
    effectiveSaving.value = false
  }
}

async function onConfirm(row: Record<string, unknown>) {
  if (!props.planId) return
  try {
    await ElMessageBox.confirm('确认后进入历程且不可改删，是否继续？', '确认补录')
    await http.post(`/purchase/plan/${props.planId}/backfill-events/${row.id}/confirm`, { client: 'web' })
    ElMessage.success('已确认')
    await Promise.all([loadBackfill(), loadSlots(), load(props.planId)])
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '确认失败')
  }
}

async function onDelete(row: Record<string, unknown>) {
  if (!props.planId) return
  try {
    await ElMessageBox.confirm('确认删除该补录草稿？', '删除', { type: 'warning' })
    await http.delete(`/purchase/plan/${props.planId}/backfill-events/${row.id}`)
    ElMessage.success('已删除')
    await loadBackfill()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '删除失败')
  }
}

function formatTime(v: unknown) {
  return formatDisplayDateTime(v) || ''
}

function channelLabel(c: unknown) {
  const s = String(c ?? '')
  if (s === 'web') return 'Web'
  if (s === 'app') return 'App'
  if (s === 'mp') return '小程序'
  return s || '—'
}

function itemType(eventType: unknown): '' | 'primary' | 'success' | 'warning' | 'danger' | 'info' {
  const t = String(eventType ?? '')
  if (['reject', 'void', 'phase_aborted', 'return', 'manual_audit_abort'].includes(t)) return 'danger'
  if (['suspend', 'withdraw'].includes(t)) return 'warning'
  if (['audit_complete', 'confirm', 'accept', 'phase_closed', 'phase_awarded', 'phase_contracted', 'manual_audit_confirm'].includes(t)) {
    return 'success'
  }
  if (t.startsWith('phase_')) return 'primary'
  return 'info'
}
</script>

<style scoped>
.timeline-body {
  padding: 0 4px 12px;
}
.status-alert {
  margin-bottom: 12px;
}
.summary-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 14px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.backfill-block {
  margin-bottom: 16px;
}
.backfill-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}
.backfill-title {
  font-weight: 600;
  margin-right: 4px;
}
.backfill-hint {
  margin: 0 0 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.effective-box {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 10px;
}
.locked {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.node-card {
  padding: 2px 0 6px;
}
.node-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}
.node-title .name {
  font-weight: 600;
}
.meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.5;
}
.comment {
  margin-top: 4px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  white-space: pre-wrap;
}
</style>
