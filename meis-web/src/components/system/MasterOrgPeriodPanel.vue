<template>
  <div class="org-period">
    <div v-if="editable" class="org-period__toolbar">
      <el-button type="primary" @click="openCreate">新增补录</el-button>
      <el-button :icon="Refresh" @click="load">刷新</el-button>
      <span class="org-period__hint">保存为待确认；确认后生效且不可改删。默认不改写当前值。</span>
    </div>
    <el-table v-loading="loading" :data="displayRows" border stripe size="small" max-height="360">
      <el-table-column :label="targetLabel" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ targetText(row) }}</template>
      </el-table-column>
      <el-table-column label="开始" min-width="150">
        <template #default="{ row }">{{ formatDisplayDateTime(row.effective_from) }}</template>
      </el-table-column>
      <el-table-column label="结束" min-width="150">
        <template #default="{ row }">{{ row.effective_to ? formatDisplayDateTime(row.effective_to) : '当前' }}</template>
      </el-table-column>
      <el-table-column label="确认状态" width="100">
        <template #default="{ row }">
          <StatusTag :value="row.confirm_status" dict-type="confirm_status" />
        </template>
      </el-table-column>
      <el-table-column label="生成方式" width="110">
        <template #default="{ row }">
          <StatusTag :value="row.source_mode" dict-type="source_mode" />
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
      <el-table-column v-if="editable" label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <template v-if="row.confirm_status === 'draft'">
            <el-button link type="primary" @click="openEdit(row)">修改</el-button>
            <el-button link type="success" @click="onConfirm(row)">确认</el-button>
            <el-button link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
          <span v-else class="org-period__locked">已生效</span>
        </template>
      </el-table-column>
      <template #empty>
        <PageEmpty description="暂无记录" :image-size="72" />
      </template>
    </el-table>

    <AppModal v-model="formVisible" :title="form.id ? `编辑补录${targetLabel}` : `新增补录${targetLabel}`" size="md">
      <el-form label-width="110px">
        <el-form-item :label="targetLabel">
          <RefSelect v-model="form.target_id" :link-table="linkTable" :placeholder="`选择${targetLabel}（可清空）`" />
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
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import RefSelect from '@/components/form/RefSelect.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import StatusTag from '@/components/table/StatusTag.vue'
import { formatDisplayDateTime } from '@/utils/datetime'

const props = defineProps<{
  ownerId?: string
  editable?: boolean
  includeDraft?: boolean
  targetLabel: string
  targetIdProp: string
  targetNameProp: string
  targetCodeProp?: string
  linkTable: string
  listUrl: string
  backfillUrl: string
  itemUrlPrefix: string
}>()

const loading = ref(false)
const saving = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const formVisible = ref(false)
const form = reactive<Record<string, unknown>>({
  id: '',
  target_id: '',
  effective_from: '',
  effective_to: '',
  remark: ''
})

const displayRows = computed(() => {
  if (props.includeDraft) {
    return rows.value.filter(
      (r) => r.confirm_status === 'draft' || r.change_reason === 'manual_backfill' || r.source_mode === 'manual_backfill'
    )
  }
  return rows.value.filter((r) => r.confirm_status === 'confirmed')
})

function targetText(row: Record<string, unknown>) {
  const code = props.targetCodeProp ? String(row[props.targetCodeProp] ?? '').trim() : ''
  const name = String(row[props.targetNameProp] ?? '').trim()
  if (code && name) return `${code} ${name}`
  return name || code || '—'
}

async function load() {
  if (!props.ownerId) return
  loading.value = true
  try {
    const { data } = await http.get(props.listUrl, {
      params: { include_draft: props.includeDraft || props.editable }
    })
    rows.value = data.data ?? []
  } finally {
    loading.value = false
  }
}

function resetForm() {
  form.id = ''
  form.target_id = ''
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
  form.target_id = row[props.targetIdProp] ? String(row[props.targetIdProp]) : ''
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
  if (!props.ownerId) return
  if (!form.effective_from || !form.effective_to) {
    ElMessage.warning('请填写起止时间')
    return
  }
  saving.value = true
  try {
    const body: Record<string, unknown> = {
      [props.targetIdProp]: form.target_id || null,
      effective_from: form.effective_from,
      effective_to: form.effective_to,
      remark: form.remark,
      change_reason: 'manual_backfill',
      source_mode: 'manual_backfill',
      client: 'web'
    }
    if (form.id) {
      await http.put(`${props.itemUrlPrefix}/${form.id}`, body)
    } else {
      await http.post(props.backfillUrl, body)
    }
    ElMessage.success('已保存草稿')
    formVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function onConfirm(row: Record<string, unknown>) {
  await ElMessageBox.confirm('确认后该区间生效且不可修改或删除，是否继续？', '确认补录', { type: 'warning' })
  await http.post(`${props.itemUrlPrefix}/${row.id}/confirm`, { client: 'web' })
  ElMessage.success('已确认生效')
  await load()
}

async function onDelete(row: Record<string, unknown>) {
  await ElMessageBox.confirm('确认删除该待确认补录？', '删除补录', { type: 'warning' })
  await http.delete(`${props.itemUrlPrefix}/${row.id}`, { params: { client: 'web' } })
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
watch(() => [props.ownerId, props.listUrl], load)

defineExpose({ load })
</script>

<style scoped>
.org-period__toolbar {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.org-period__hint,
.org-period__locked {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
