<template>
  <div class="status-backfill">
    <el-alert
      v-if="!deviceId"
      type="warning"
      :closable="false"
      show-icon
      title="请先保存设备后再补录设备状态历史"
      class="status-backfill__alert"
    />
    <template v-else>
      <div class="status-backfill__toolbar">
        <el-button type="primary" @click="openCreate">新增补录</el-button>
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <span class="status-backfill__hint">保存为待确认；确认后生效且不可改删。默认不改写当前台账设备状态。</span>
      </div>
      <el-table v-loading="loading" :data="rows" border stripe class="system-table">
        <el-table-column label="设备状态" min-width="140">
          <template #default="{ row }">
            <StatusTag :value="row.device_status" dict-type="device_status" />
          </template>
        </el-table-column>
        <el-table-column prop="effective_from" label="开始" width="170">
          <template #default="{ row }">{{ formatDisplayDateTime(row.effective_from) }}</template>
        </el-table-column>
        <el-table-column prop="effective_to" label="结束" width="170">
          <template #default="{ row }">{{ formatDisplayDateTime(row.effective_to) }}</template>
        </el-table-column>
        <el-table-column prop="confirm_status" label="确认状态" width="100">
          <template #default="{ row }">
            <StatusTag :value="row.confirm_status" dict-type="confirm_status" />
          </template>
        </el-table-column>
        <el-table-column prop="source_mode" label="生成方式" width="110">
          <template #default="{ row }">
            <StatusTag :value="row.source_mode" dict-type="source_mode" />
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <template v-if="row.confirm_status === 'draft'">
              <el-button link type="primary" @click="openEdit(row)">修改</el-button>
              <el-button link type="success" @click="onConfirm(row)">确认</el-button>
              <el-button link type="danger" @click="onDelete(row)">删除</el-button>
            </template>
            <span v-else class="status-backfill__locked">已生效</span>
          </template>
        </el-table-column>
        <template #empty>
          <PageEmpty description="暂无补录记录（含待确认）" :image-size="72" />
        </template>
      </el-table>
    </template>

    <AppModal v-model="formVisible" :title="form.id ? '编辑补录设备状态' : '新增补录设备状态'" size="md">
      <el-form label-width="110px">
        <el-form-item label="设备状态" required>
          <el-select v-model="form.device_status" placeholder="选择设备状态" style="width: 100%">
            <el-option v-for="o in statusOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="开始时间" required>
          <el-date-picker
            v-model="form.effective_from"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="结束时间" required>
          <el-date-picker
            v-model="form.effective_to"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存草稿</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import StatusTag from '@/components/table/StatusTag.vue'
import { useDict } from '@/composables/useDict'
import { formatDisplayDateTime } from '@/utils/datetime'

const props = defineProps<{
  deviceId?: string
}>()

const { loadDict } = useDict()
const loading = ref(false)
const saving = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const statusOptions = ref<{ label: string; value: string }[]>([])
const formVisible = ref(false)
const form = reactive<Record<string, unknown>>({
  id: '',
  device_status: '',
  effective_from: '',
  effective_to: '',
  remark: ''
})

async function load() {
  if (!props.deviceId) return
  loading.value = true
  try {
    const { data } = await http.get(`/asset/ownership-period/status/by-device/${props.deviceId}`, {
      params: { include_draft: true }
    })
    rows.value = (data.data ?? []).filter(
      (r: Record<string, unknown>) =>
        r.confirm_status === 'draft' || r.change_reason === 'manual_backfill' || r.source_mode === 'manual_backfill'
    )
  } finally {
    loading.value = false
  }
}

function resetForm() {
  form.id = ''
  form.device_status = ''
  form.effective_from = ''
  form.effective_to = ''
  form.remark = ''
}

function openCreate() {
  resetForm()
  formVisible.value = true
}

function openEdit(row: Record<string, unknown>) {
  form.id = String(row.id ?? '')
  form.device_status = row.device_status ? String(row.device_status) : ''
  form.effective_from = toPicker(row.effective_from)
  form.effective_to = toPicker(row.effective_to)
  form.remark = String(row.remark ?? '')
  formVisible.value = true
}

function toPicker(v: unknown) {
  if (!v) return ''
  const s = String(v)
  if (s.includes('T')) return s.slice(0, 19)
  return s.replace(' ', 'T').slice(0, 19)
}

async function save() {
  if (!props.deviceId) return
  if (!form.device_status) {
    ElMessage.warning('请选择设备状态')
    return
  }
  if (!form.effective_from || !form.effective_to) {
    ElMessage.warning('请填写起止时间')
    return
  }
  saving.value = true
  try {
    const body: Record<string, unknown> = {
      device_id: props.deviceId,
      device_status: form.device_status,
      effective_from: form.effective_from,
      effective_to: form.effective_to,
      remark: form.remark,
      change_reason: 'manual_backfill',
      source_mode: 'manual_backfill',
      client: 'web'
    }
    if (form.id) {
      await http.put(`/asset/ownership-period/status/${form.id}`, body)
    } else {
      await http.post('/asset/ownership-period/status/backfill', body)
    }
    ElMessage.success('已保存草稿')
    formVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function onConfirm(row: Record<string, unknown>) {
  await ElMessageBox.confirm('确认后设备状态历史生效且不可修改删除，是否继续？', '确认生效', {
    type: 'warning'
  })
  await http.post(`/asset/ownership-period/status/${row.id}/confirm`, { client: 'web' })
  ElMessage.success('已确认生效')
  await load()
}

async function onDelete(row: Record<string, unknown>) {
  await ElMessageBox.confirm('确定删除该待确认草稿？', '删除', { type: 'warning' })
  await http.delete(`/asset/ownership-period/status/${row.id}`, { params: { client: 'web' } })
  ElMessage.success('已删除')
  await load()
}

onMounted(async () => {
  statusOptions.value = await loadDict('device_status')
  await load()
})
watch(() => props.deviceId, load)
</script>

<style scoped>
.status-backfill__toolbar {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.status-backfill__hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.status-backfill__alert {
  margin-bottom: 12px;
}
.status-backfill__locked {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
