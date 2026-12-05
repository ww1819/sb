<template>
  <div class="biz-manual-audit">
    <div class="biz-manual-audit__toolbar">
      <el-button type="primary" size="small" :disabled="readonly || !entityId || adding" @click="openAdd">
        添加审核进程
      </el-button>
      <el-button size="small" :disabled="!entityId" @click="load">刷新</el-button>
      <el-button
        v-if="showCompleteAudit"
        type="success"
        size="small"
        :disabled="auditCompleted || !canCompleteAudit || completing"
        :loading="completing"
        :title="
          auditCompleted
            ? '已审核完成'
            : processesReady
              ? '写入审核完成时间并将单据置为已审核'
              : '请先添加进程并全部条级确认'
        "
        @click="completeAudit"
      >
        {{ auditCompleted ? '已审核完成' : '审核完成' }}
      </el-button>
    </div>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="hint"
      title="审批级别不限层数，可按实际会签多次添加（如科室主任 → 设备科 → 分管院长）。各条确认后点「审核完成」写入完成时间并置已审核；之后才可单据确认。"
    />

    <div v-if="adding" class="add-form">
      <div class="add-form__title">添加审核进程</div>
      <el-form label-width="96px" @submit.prevent>
        <el-form-item label="审批级别" required>
          <el-input v-model="form.audit_level" placeholder="如：科室主任 / 设备科长 / 分管院长" />
        </el-form-item>
        <el-form-item label="审核人" required>
          <RefSelect
            v-model="form.auditor_id"
            link-table="sys_user"
            hide-code
            placeholder="请选择系统用户（可搜索姓名）"
            :fallback-label="form.auditor_name"
          />
          <div class="field-tip">点击下方箭头打开用户列表后点选；可输入姓名过滤。不可手输非系统用户。</div>
        </el-form-item>
        <el-form-item label="签字时间">
          <el-date-picker
            v-model="form.signed_at"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="意见">
          <el-input v-model="form.opinion" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="签字件">
          <FileUploadField v-model="form.signature_file_url" />
        </el-form-item>
        <el-form-item>
          <el-button @click="cancelAdd">取消</el-button>
          <el-button type="primary" :loading="saving" @click="save">保存</el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-table :data="rows" size="small" border stripe v-loading="loading" empty-text="暂无审核进程">
      <el-table-column type="index" width="50" label="#" />
      <el-table-column prop="audit_level" label="审批级别" min-width="100" />
      <el-table-column prop="auditor_name" label="审核人" width="110" />
      <el-table-column prop="signed_at" label="签字时间" width="160" />
      <el-table-column prop="opinion" label="意见" min-width="120" show-overflow-tooltip />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          {{ row.confirm_status === 'confirmed' ? '已确认' : '草稿' }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="!readonly && row.confirm_status !== 'confirmed'"
            link
            type="success"
            @click="confirmRow(row)"
          >
            确认
          </el-button>
          <el-button
            v-if="!readonly && row.confirm_status !== 'confirmed'"
            link
            type="danger"
            @click="remove(row)"
          >
            删除
          </el-button>
          <span v-if="row.confirm_status === 'confirmed'" class="muted">已锁定</span>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import FileUploadField from '@/components/form/FileUploadField.vue'
import RefSelect from '@/components/form/RefSelect.vue'
import { refSelectConfig } from '@/config/refSelectConfig'
import { formatRefRowLabel } from '@/utils/refLabel'

const props = defineProps<{
  entityType: string
  entityId?: string
  bizNo?: string
  readonly?: boolean
  /** PLT-APPLY-UI-09：显示单据头「审核完成」按钮 */
  showCompleteAudit?: boolean
  /** 已点过审核完成（approval_status=approved） */
  auditCompleted?: boolean
  /** 完成 API，如 /purchase/plan/{id}/complete-audit */
  completeAuditUrl?: string
}>()

const emit = defineEmits<{
  completed: []
  changed: []
}>()

type Row = Record<string, unknown> & { id?: string; confirm_status?: string }

const rows = ref<Row[]>([])
const loading = ref(false)
const saving = ref(false)
const completing = ref(false)
const adding = ref(false)

const processesReady = computed(() => {
  if (!rows.value.length) return false
  return rows.value.every((r) => r.confirm_status === 'confirmed')
})

const canCompleteAudit = computed(() => {
  if (!props.showCompleteAudit || !props.entityId || !props.completeAuditUrl) return false
  if (props.readonly || props.auditCompleted) return false
  return processesReady.value
})
const form = reactive({
  audit_level: '',
  auditor_id: null as string | null,
  auditor_name: '',
  signed_at: '',
  opinion: '',
  signature_file_url: ''
})

async function load() {
  if (!props.entityId) {
    rows.value = []
    return
  }
  loading.value = true
  try {
    const { data } = await http.get('/system/biz-manual-audit', {
      params: { entity_type: props.entityType, entity_id: props.entityId }
    })
    rows.value = (data.code === 0 ? data.data : []) || []
  } catch {
    rows.value = []
  } finally {
    loading.value = false
  }
}

function resetForm() {
  form.audit_level = ''
  form.auditor_id = null
  form.auditor_name = ''
  form.signed_at = ''
  form.opinion = ''
  form.signature_file_url = ''
}

function openAdd() {
  resetForm()
  adding.value = true
}

function cancelAdd() {
  adding.value = false
  resetForm()
}

async function resolveAuditorName(userId: string | null | undefined): Promise<string> {
  if (!userId) return ''
  const meta = refSelectConfig.sys_user
  if (!meta) return ''
  try {
    const { data } = await http.get(meta.url, { params: { limit: 500 } })
    const raw = data.data?.records ?? data.data ?? []
    const list = Array.isArray(raw) ? raw : []
    const vk = meta.valueKey || 'id'
    const hit = list.find((r: Record<string, unknown>) => String(r[vk]) === String(userId))
    if (!hit) return ''
    return formatRefRowLabel(hit, meta, true)
  } catch {
    return ''
  }
}

watch(
  () => form.auditor_id,
  async (id) => {
    form.auditor_name = id ? await resolveAuditorName(id) : ''
  }
)

async function save() {
  if (!props.entityId) return
  if (!form.audit_level.trim()) {
    ElMessage.warning('请填写审批级别')
    return
  }
  if (!form.auditor_id) {
    ElMessage.warning('请从用户列表选择审核人')
    return
  }
  if (!form.auditor_name) {
    form.auditor_name = await resolveAuditorName(form.auditor_id)
  }
  if (!form.auditor_name) {
    ElMessage.warning('无法解析审核人姓名，请重新选择')
    return
  }
  saving.value = true
  try {
    const { data } = await http.post('/system/biz-manual-audit', {
      entity_type: props.entityType,
      entity_id: props.entityId,
      biz_no: props.bizNo,
      audit_level: form.audit_level.trim(),
      auditor_id: form.auditor_id,
      auditor_name: form.auditor_name.trim(),
      signed_at: form.signed_at || null,
      opinion: form.opinion,
      signature_file_url: form.signature_file_url || null,
      confirm_status: 'draft'
    })
    if (data.code === 0) {
      ElMessage.success('已添加')
      cancelAdd()
      await load()
      emit('changed')
    } else {
      ElMessage.error(data.message || '保存失败')
    }
  } finally {
    saving.value = false
  }
}

async function confirmRow(row: Row) {
  if (!row.id) return
  await ElMessageBox.confirm('确认后不可修改删除，是否继续？', '确认进程', { type: 'warning' })
  const { data } = await http.post(`/system/biz-manual-audit/${row.id}/confirm`, {})
  if (data.code === 0) {
    ElMessage.success('已确认')
    await load()
    emit('changed')
  } else {
    ElMessage.error(data.message || '确认失败')
  }
}

async function remove(row: Row) {
  if (!row.id) return
  await ElMessageBox.confirm('确认删除该草稿进程？', '提示', { type: 'warning' })
  const { data } = await http.delete(`/system/biz-manual-audit/${row.id}`)
  if (data.code === 0) {
    ElMessage.success('已删除')
    await load()
    emit('changed')
  } else {
    ElMessage.error(data.message || '删除失败')
  }
}

async function completeAudit() {
  if (!canCompleteAudit.value || !props.completeAuditUrl) return
  try {
    await ElMessageBox.confirm(
      '确认审核完成？将写入审核完成时间，单据审批状态变为「已通过」，之后不可再增删审核进程。',
      '审核完成',
      { type: 'warning' }
    )
  } catch {
    return
  }
  completing.value = true
  try {
    const { data } = await http.post(props.completeAuditUrl, { client: 'web' })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '审核完成失败')
      return
    }
    ElMessage.success('已审核完成')
    emit('completed')
    emit('changed')
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '审核完成失败')
  } finally {
    completing.value = false
  }
}

watch(
  () => [props.entityType, props.entityId],
  () => {
    cancelAdd()
    load()
  },
  { immediate: true }
)
</script>

<style scoped>
.biz-manual-audit__toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}
.hint {
  margin-bottom: 8px;
}
.add-form {
  margin-bottom: 12px;
  padding: 12px;
  border: 1px solid var(--el-border-color-lighter);
  background: var(--el-fill-color-blank, #fff);
}
.add-form__title {
  margin-bottom: 8px;
  font-weight: 600;
  font-size: 14px;
}
.field-tip {
  margin-top: 4px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.4;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
