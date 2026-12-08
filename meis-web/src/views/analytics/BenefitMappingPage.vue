<template>
  <div class="benefit-mapping-page">
    <SystemPageCard
      title="效益分析对照"
      :loading="loading"
      show-pager
      v-model:page="page"
      v-model:size="size"
      :total="total"
      @page-change="load"
    >
      <template #filterBar>
        <PageFilterBar v-model:keyword="keyword" placeholder="设备 / HIS / 收费编码" @search="onSearch" @reset="onReset">
          <template #filters>
            <el-checkbox v-model="includeHistory" @change="onSearch">含历史区间</el-checkbox>
            <el-checkbox v-model="activeOnly" @change="onSearch">仅启用</el-checkbox>
          </template>
          <template #actions>
            <el-button type="primary" @click="openCreate">新增对照</el-button>
          </template>
        </PageFilterBar>
      </template>

      <el-table v-loading="loading" :data="rows" stripe border class="system-table" row-key="id" @row-dblclick="openEdit">
        <el-table-column prop="device_code" label="设备编码" min-width="120" />
        <el-table-column prop="device_name" label="设备名称" min-width="140" show-overflow-tooltip />
        <el-table-column prop="charge_code" label="收费编码" min-width="110" />
        <el-table-column prop="charge_name" label="收费名称" min-width="130" show-overflow-tooltip />
        <el-table-column prop="his_item_code" label="HIS编码" min-width="110" />
        <el-table-column prop="unit_price" label="单价" width="90" />
        <el-table-column prop="revenue_ratio" label="收益比例%" width="100" />
        <el-table-column label="生效区间" min-width="180">
          <template #default="{ row }">
            {{ formatRange(row) }}
          </template>
        </el-table-column>
        <el-table-column prop="is_active" label="启用" width="70">
          <template #default="{ row }">{{ row.is_active === false ? '否' : '是' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="openTimeline(row)">时间线</el-button>
            <el-button link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </SystemPageCard>

    <AppModal v-model="formVisible" :title="form.id ? '编辑对照' : '新增对照'" size="lg">
      <el-form label-width="120px">
        <el-form-item label="关联设备" required>
          <RefSelect v-model="form.device_id" link-table="medical_device" placeholder="选择设备" />
        </el-form-item>
        <el-form-item label="收费编码">
          <el-input v-model="form.charge_code" clearable />
        </el-form-item>
        <el-form-item label="收费名称">
          <el-input v-model="form.charge_name" clearable />
        </el-form-item>
        <el-form-item label="HIS项目编码">
          <el-input v-model="form.his_item_code" clearable />
        </el-form-item>
        <el-form-item label="HIS项目名称">
          <el-input v-model="form.his_item_name" clearable />
        </el-form-item>
        <el-form-item label="PACS模态">
          <el-input v-model="form.pacs_modality" clearable />
        </el-form-item>
        <el-form-item label="单价">
          <el-input-number v-model="form.unit_price" :min="0" :precision="2" class="w-full" />
        </el-form-item>
        <el-form-item label="收益比例%" required>
          <el-input-number v-model="form.revenue_ratio" :min="0" :max="1000" :precision="2" class="w-full" />
        </el-form-item>
        <el-form-item label="生效起始日" required>
          <el-date-picker v-model="form.effective_from" type="date" value-format="YYYY-MM-DD" class="w-full" />
        </el-form-item>
        <el-form-item v-if="!form.id" label="生效结束日">
          <el-date-picker v-model="form.effective_to" type="date" value-format="YYYY-MM-DD" class="w-full" clearable />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.is_active" />
        </el-form-item>
        <el-form-item label="备注/原因">
          <el-input v-model="form.change_reason" type="textarea" :rows="2" placeholder="修正或变更时必填原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
      </template>
    </AppModal>

    <AppModal v-model="timelineVisible" title="对照时间线" size="xl">
      <el-table :data="timelineRows" border size="small" max-height="420">
        <el-table-column prop="charge_code" label="收费编码" min-width="110" />
        <el-table-column prop="charge_name" label="收费名称" min-width="120" />
        <el-table-column prop="revenue_ratio" label="比例%" width="90" />
        <el-table-column label="区间" min-width="180">
          <template #default="{ row }">{{ formatRange(row) }}</template>
        </el-table-column>
        <el-table-column prop="change_reason" label="原因" min-width="140" show-overflow-tooltip />
        <el-table-column prop="is_active" label="启用" width="70">
          <template #default="{ row }">{{ row.is_active === false ? '否' : '是' }}</template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="timelineVisible = false">关闭</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import AppModal from '@/components/AppModal.vue'
import RefSelect from '@/components/form/RefSelect.vue'

const loading = ref(false)
const saving = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const keyword = ref('')
const includeHistory = ref(false)
const activeOnly = ref(false)

const formVisible = ref(false)
const form = reactive<Record<string, any>>({})
const baseline = reactive<Record<string, any>>({})

const timelineVisible = ref(false)
const timelineRows = ref<Record<string, unknown>[]>([])

function formatRange(row: Record<string, unknown>) {
  const from = row.effective_from ? String(row.effective_from).slice(0, 10) : '—'
  const to = row.effective_to ? String(row.effective_to).slice(0, 10) : '当前'
  return `${from} ~ ${to}`
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/analytics/mapping/page', {
      params: {
        page: page.value,
        size: size.value,
        keyword: keyword.value || undefined,
        includeHistory: includeHistory.value || undefined,
        activeOnly: activeOnly.value || undefined
      }
    })
    rows.value = data.data?.records ?? []
    total.value = data.data?.total ?? 0
  } finally {
    loading.value = false
  }
}

function onSearch() {
  page.value = 1
  load()
}
function onReset() {
  keyword.value = ''
  includeHistory.value = false
  activeOnly.value = false
  onSearch()
}

function resetForm() {
  Object.keys(form).forEach((k) => delete form[k])
  Object.keys(baseline).forEach((k) => delete baseline[k])
  form.is_active = true
  form.revenue_ratio = 100
  form.unit_price = 0
  form.effective_from = new Date().toISOString().slice(0, 10)
}

function openCreate() {
  resetForm()
  formVisible.value = true
}

function openEdit(row: Record<string, unknown>) {
  resetForm()
  Object.assign(form, {
    id: row.id,
    device_id: row.device_id,
    device_code: row.device_code,
    device_name: row.device_name,
    charge_code: row.charge_code,
    charge_name: row.charge_name,
    his_item_code: row.his_item_code,
    his_item_name: row.his_item_name,
    pacs_modality: row.pacs_modality,
    unit_price: Number(row.unit_price ?? 0),
    revenue_ratio: Number(row.revenue_ratio ?? 100),
    effective_from: row.effective_from ? String(row.effective_from).slice(0, 10) : undefined,
    effective_to: row.effective_to ? String(row.effective_to).slice(0, 10) : undefined,
    is_active: row.is_active !== false,
    change_reason: row.change_reason,
    remark: row.remark
  })
  Object.assign(baseline, { ...form })
  formVisible.value = true
}

function criticalChanged() {
  if (!form.id) return false
  const keys = ['revenue_ratio', 'charge_code', 'charge_name', 'his_item_code', 'his_item_name']
  return keys.some((k) => String(form[k] ?? '') !== String(baseline[k] ?? ''))
}

async function resolveChangeMode(): Promise<string | null> {
  if (!form.id) return 'create'
  if (!criticalChanged()) return 'correct'
  try {
    await ElMessageBox.confirm(
      '请选择变更性质：「变更」将闭合当前区间并新开一段；「比例修正」仅修正本段，不新开区间。',
      '对照变更性质',
      {
        distinguishCancelAndClose: true,
        confirmButtonText: '变更（新开区间）',
        cancelButtonText: '比例修正（不新开）',
        type: 'warning'
      }
    )
    return 'change'
  } catch (action) {
    if (action === 'cancel') return 'correct'
    return null
  }
}

async function onSave() {
  if (!form.device_id) {
    ElMessage.warning('请选择设备')
    return
  }
  if (!form.effective_from && !form.id) {
    ElMessage.warning('请填写生效起始日')
    return
  }
  const changeMode = await resolveChangeMode()
  if (!changeMode) return
  if ((changeMode === 'change' || (changeMode === 'correct' && criticalChanged())) && !String(form.change_reason ?? '').trim()) {
    ElMessage.warning('请填写修正/变更原因')
    return
  }
  saving.value = true
  try {
    const payload = { ...form, changeMode }
    const { data } = await http.post('/analytics/mapping', payload)
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '保存失败')
      return
    }
    ElMessage.success(changeMode === 'change' ? '已变更并新开区间' : '已保存')
    formVisible.value = false
    load()
  } finally {
    saving.value = false
  }
}

async function openTimeline(row: Record<string, unknown>) {
  if (!row.device_id) return
  const { data } = await http.get(`/analytics/mapping/timeline/${row.device_id}`)
  timelineRows.value = (data.data ?? []) as Record<string, unknown>[]
  timelineVisible.value = true
}

async function onDelete(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认删除该对照？', '提示', { type: 'warning' })
  } catch {
    return
  }
  const { data } = await http.delete(`/analytics/mapping/${row.id}`)
  if (data.code !== 0 && data.code !== 200) {
    ElMessage.error(data.message || '删除失败')
    return
  }
  ElMessage.success('已删除')
  load()
}

onMounted(load)
</script>

<style scoped>
.w-full { width: 100%; }
</style>
