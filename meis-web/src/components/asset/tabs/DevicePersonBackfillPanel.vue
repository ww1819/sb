<template>
  <div class="person-backfill">
    <el-alert
      v-if="!deviceId"
      type="warning"
      :closable="false"
      show-icon
      title="请先保存设备后再补录责任人历史"
      class="person-backfill__alert"
    />
    <template v-else>
      <div class="person-backfill__toolbar">
        <el-button type="primary" @click="openCreate">新增补录</el-button>
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <span class="person-backfill__hint">保存为待确认；确认后生效且不可改删。默认不改写当前台账责任人。</span>
      </div>
      <el-table v-loading="loading" :data="rows" border stripe class="system-table">
        <el-table-column prop="person_role" label="角色" width="120">
          <template #default="{ row }">
            <StatusTag :value="row.person_role" dict-type="device_person_role" />
          </template>
        </el-table-column>
        <el-table-column prop="user_name" label="人员" min-width="120" show-overflow-tooltip />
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
        <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <template v-if="row.confirm_status === 'draft'">
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link type="success" @click="onConfirm(row)">确认</el-button>
              <el-button link type="danger" @click="onDelete(row)">删除</el-button>
            </template>
            <span v-else class="person-backfill__locked">已生效</span>
          </template>
        </el-table-column>
        <template #empty>
          <PageEmpty description="暂无补录记录（含待确认）" :image-size="72" />
        </template>
      </el-table>
    </template>

    <AppModal v-model="formVisible" :title="form.id ? '编辑补录责任人' : '新增补录责任人'" size="md">
      <el-form label-width="110px">
        <el-form-item label="角色" required>
          <el-select v-model="form.person_role" placeholder="选择角色" style="width: 100%">
            <el-option label="临床责任人" value="clinical_owner" />
            <el-option label="资产管理员" value="asset_manager" />
            <el-option label="领用人" value="receiver" />
          </el-select>
        </el-form-item>
        <el-form-item label="人员">
          <RefSelect v-model="form.user_id" link-table="sys_user" placeholder="选择人员" />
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
import RefSelect from '@/components/form/RefSelect.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import StatusTag from '@/components/table/StatusTag.vue'
import { formatDisplayDateTime } from '@/utils/datetime'

const props = defineProps<{
  deviceId?: string
}>()

const loading = ref(false)
const saving = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const formVisible = ref(false)
const form = reactive<Record<string, unknown>>({
  id: '',
  person_role: 'clinical_owner',
  user_id: '',
  user_name: '',
  effective_from: '',
  effective_to: '',
  remark: ''
})

async function load() {
  if (!props.deviceId) return
  loading.value = true
  try {
    const { data } = await http.get(`/asset/person-period/by-device/${props.deviceId}`, {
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
  form.person_role = 'clinical_owner'
  form.user_id = ''
  form.user_name = ''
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
  form.person_role = String(row.person_role ?? 'clinical_owner')
  form.user_id = row.user_id ? String(row.user_id) : ''
  form.user_name = String(row.user_name ?? '')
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
  if (!form.person_role) {
    ElMessage.warning('请选择角色')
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
      person_role: form.person_role,
      user_id: form.user_id || null,
      user_name: form.user_name || null,
      effective_from: form.effective_from,
      effective_to: form.effective_to,
      remark: form.remark,
      change_reason: 'manual_backfill',
      source_mode: 'manual_backfill'
    }
    if (form.id) {
      await http.put(`/asset/person-period/${form.id}`, body)
    } else {
      await http.post('/asset/person-period/backfill', body)
    }
    ElMessage.success('已保存草稿')
    formVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function onConfirm(row: Record<string, unknown>) {
  await ElMessageBox.confirm('确认后责任人历史生效且不可修改删除，是否继续？', '确认生效', {
    type: 'warning'
  })
  await http.post(`/asset/person-period/${row.id}/confirm`)
  ElMessage.success('已确认生效')
  await load()
}

async function onDelete(row: Record<string, unknown>) {
  await ElMessageBox.confirm('确定删除该待确认草稿？', '删除', { type: 'warning' })
  await http.delete(`/asset/person-period/${row.id}`)
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
watch(() => props.deviceId, load)
</script>

<style scoped>
.person-backfill__toolbar {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.person-backfill__hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.person-backfill__alert {
  margin-bottom: 12px;
}
.person-backfill__locked {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
