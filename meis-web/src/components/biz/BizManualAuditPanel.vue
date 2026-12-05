<template>
  <div class="biz-manual-audit">
    <div class="biz-manual-audit__toolbar">
      <el-button type="primary" size="small" :disabled="readonly || !entityId" @click="openAdd">
        添加审核进程
      </el-button>
      <el-button size="small" :disabled="!entityId" @click="load">刷新</el-button>
    </div>
    <el-table :data="rows" size="small" border stripe v-loading="loading" empty-text="暂无审核进程">
      <el-table-column type="index" width="50" label="#" />
      <el-table-column prop="audit_level" label="审批级别" min-width="100" />
      <el-table-column prop="auditor_name" label="审核人" width="100" />
      <el-table-column prop="signed_at" label="签字时间" width="160" />
      <el-table-column prop="opinion" label="意见" min-width="120" show-overflow-tooltip />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          {{ row.confirm_status === 'confirmed' ? '已确认' : '草稿' }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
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

    <el-dialog v-model="dlg" title="添加审核进程" width="480px" destroy-on-close>
      <el-form label-width="96px">
        <el-form-item label="审批级别" required>
          <el-input v-model="form.audit_level" placeholder="如：科室主任 / 设备科长" />
        </el-form-item>
        <el-form-item label="审核人" required>
          <el-input v-model="form.auditor_name" />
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
      </el-form>
      <template #footer>
        <el-button @click="dlg = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import FileUploadField from '@/components/form/FileUploadField.vue'

const props = defineProps<{
  entityType: string
  entityId?: string
  bizNo?: string
  readonly?: boolean
}>()

type Row = Record<string, unknown> & { id?: string; confirm_status?: string }

const rows = ref<Row[]>([])
const loading = ref(false)
const saving = ref(false)
const dlg = ref(false)
const form = reactive({
  audit_level: '',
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

function openAdd() {
  form.audit_level = ''
  form.auditor_name = ''
  form.signed_at = ''
  form.opinion = ''
  form.signature_file_url = ''
  dlg.value = true
}

async function save() {
  if (!props.entityId) return
  if (!form.audit_level.trim() || !form.auditor_name.trim()) {
    ElMessage.warning('请填写审批级别与审核人')
    return
  }
  saving.value = true
  try {
    const { data } = await http.post('/system/biz-manual-audit', {
      entity_type: props.entityType,
      entity_id: props.entityId,
      biz_no: props.bizNo,
      audit_level: form.audit_level.trim(),
      auditor_name: form.auditor_name.trim(),
      signed_at: form.signed_at || null,
      opinion: form.opinion,
      signature_file_url: form.signature_file_url || null,
      confirm_status: 'draft'
    })
    if (data.code === 0) {
      ElMessage.success('已添加')
      dlg.value = false
      await load()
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
  } else {
    ElMessage.error(data.message || '删除失败')
  }
}

watch(
  () => [props.entityType, props.entityId],
  () => load(),
  { immediate: true }
)
</script>

<style scoped>
.biz-manual-audit__toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
