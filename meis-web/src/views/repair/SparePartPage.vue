<template>
  <CrudPage ref="crudRef" :config="config" :operation-column-width="280">
    <template #row-actions="{ row }">
      <el-button v-permission="'add'" link type="primary" @click.stop="onCopy(row)">复制</el-button>
      <el-button link type="primary" @click.stop="openTxns(row)">流水</el-button>
    </template>
  </CrudPage>

  <FormDrawer v-model="copyVisible" title="复制配件（请重填编码）" size="lg" @save="saveCopy">
    <el-form label-width="120px">
      <GroupedFormFields table="spare_part" :model="copyForm" :fields="formFields" />
    </el-form>
  </FormDrawer>

  <AppModal v-model="txnVisible" :title="txnTitle" size="xl">
    <el-table v-loading="txnLoading" :data="txnRows" border stripe max-height="420" class="system-table">
      <el-table-column prop="created_at" label="时间" min-width="160" />
      <el-table-column prop="txn_type" label="类型" width="90">
        <template #default="{ row }">{{ txnTypeLabel(row.txn_type) }}</template>
      </el-table-column>
      <el-table-column prop="quantity" label="数量" width="80" />
      <el-table-column prop="ref_no" label="出库/单号" min-width="150" show-overflow-tooltip />
      <el-table-column prop="wo_no" label="工单号" min-width="130" show-overflow-tooltip />
      <el-table-column prop="device_code" label="设备编码" min-width="110" show-overflow-tooltip />
      <el-table-column prop="device_name" label="设备名称" min-width="120" show-overflow-tooltip />
      <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
      <template #empty>
        <PageEmpty description="暂无出入库流水" :image-size="72" />
      </template>
    </el-table>
  </AppModal>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import CrudPage from '@/components/CrudPage.vue'
import FormDrawer from '@/components/FormDrawer.vue'
import GroupedFormFields from '@/components/form/GroupedFormFields.vue'
import AppModal from '@/components/AppModal.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import type { PageConfig } from '@/config/pageRegistry'
import { pageRegistry } from '@/config/pageRegistry'
import { getSchema } from '@/config/pageSchemas'

const config: PageConfig = pageRegistry['/repair/spare-archive']
  ?? { title: '配件档案管理', apiBase: '/repair', table: 'spare_part', pinyinCode: true }

const crudRef = ref<InstanceType<typeof CrudPage> | null>(null)
const copyVisible = ref(false)
const copyForm = reactive<Record<string, unknown>>({})
const formFields = computed(() =>
  getSchema('spare_part').map((f) =>
    f.prop === 'pinyin_code' || f.prop === 'stock_quantity' ? { ...f, readonly: true } : f
  )
)

const STRIP_ON_COPY = new Set([
  'id',
  'part_code',
  'stock_quantity',
  'created_at',
  'updated_at',
  'created_by',
  'updated_by',
  'deleted_at',
  'deleted_by',
  'is_deleted'
])

async function onCopy(row: Record<string, unknown>) {
  let src = row
  if (row.id) {
    try {
      const { data } = await http.get(`/repair/spare_part/${row.id}`)
      if (data.data) src = data.data
    } catch {
      /* 详情失败则用列表行 */
    }
  }
  Object.keys(copyForm).forEach((k) => delete copyForm[k])
  for (const [k, v] of Object.entries(src)) {
    if (STRIP_ON_COPY.has(k)) continue
    copyForm[k] = v
  }
  copyForm.part_code = ''
  copyForm.stock_quantity = 0
  copyVisible.value = true
  ElMessage.info('已带出档案字段，请重新填写配件编码后保存')
}

async function saveCopy() {
  if (!String(copyForm.part_code ?? '').trim()) {
    ElMessage.warning('请填写配件编码')
    return
  }
  if (!String(copyForm.part_name ?? '').trim()) {
    ElMessage.warning('请填写配件名称')
    return
  }
  const payload: Record<string, unknown> = { ...copyForm }
  for (const [k, v] of Object.entries(payload)) {
    if ((k === 'id' || k.endsWith('_id') || k.endsWith('_by')) && (v === undefined || v === '')) {
      payload[k] = null
    }
  }
  delete payload.id
  delete payload.stock_quantity
  const { data } = await http.post('/repair/spare_part', payload)
  if (data.code !== 0 && data.code !== 200) {
    ElMessage.error(data.message || '保存失败')
    return
  }
  copyVisible.value = false
  ElMessage.success('复制成功')
  crudRef.value?.load()
}

const txnVisible = ref(false)
const txnLoading = ref(false)
const txnRows = ref<Record<string, unknown>[]>([])
const txnTitle = ref('配件流水')

function txnTypeLabel(v: unknown) {
  if (v === 'in') return '入库'
  if (v === 'out') return '出库'
  return v == null || v === '' ? '—' : String(v)
}

async function openTxns(row: Record<string, unknown>) {
  if (!row.id) return
  txnTitle.value = `配件流水 · ${row.part_code ?? ''} ${row.part_name ?? ''}`.trim()
  txnVisible.value = true
  txnLoading.value = true
  txnRows.value = []
  try {
    const { data } = await http.get('/repair/spare/transactions', {
      params: { sparePartId: row.id }
    })
    txnRows.value = (data.data ?? data) as Record<string, unknown>[]
  } catch {
    ElMessage.error('加载流水失败')
  } finally {
    txnLoading.value = false
  }
}
</script>
