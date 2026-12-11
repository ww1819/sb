<template>
  <div class="inventory-page">
    <CrudPage
      ref="crudRef"
      :config="config"
      detail-mode
      delete-url="/asset/inventory"
      :can-edit="canModify"
      :can-delete="canModify"
      :operation-column-width="360"
      @detail="openDetail"
      @view="openDetail"
      @add="createNew"
      @deleted="onDeleted"
    >
      <template #table-bar-after-add>
        <el-button type="success" :icon="CircleCheck" @click="reviewSelected">审核</el-button>
      </template>
      <template #row-actions="{ row }">
        <el-button
          v-if="canModify(row) && row.id"
          link
          type="success"
          @click="approveRow(row)"
        >
          审核
        </el-button>
        <el-button
          v-if="row.id && isApproved(row) && row.status === 'planning'"
          link
          type="primary"
          @click="startRow(row)"
        >
          开始盘点
        </el-button>
        <el-button
          v-if="row.id && row.status === 'in_progress'"
          link
          type="warning"
          @click="completeRow(row)"
        >
          完成盘点
        </el-button>
        <el-button
          v-if="row.id"
          link
          type="primary"
          @click="openReprint(row)"
        >
          补打条码
        </el-button>
      </template>
    </CrudPage>

    <AppModal v-model="visible" :title="modalTitle" size="xl">
      <template v-if="master">
        <GroupedFormFields :table="config.table" :model="master" :fields="formFields" />
        <el-card header="盘点明细" class="detail-card">
          <el-table :data="items" border max-height="360">
            <el-table-column
              v-for="f in itemFields"
              :key="f.prop"
              :prop="f.prop"
              :label="f.label"
              :min-width="f.width ?? 120"
            >
              <template #default="{ row }">
                <el-switch
                  v-if="f.prop === 'need_reprint_label' && row.id && editable"
                  :model-value="!!row.need_reprint_label"
                  @change="(v: string | number | boolean) => onNeedReprintChange(row, !!v)"
                />
                <FieldRenderer
                  v-else-if="editable && !f.readonly && (f.linkTable || f.dictType || f.type === 'boolean')"
                  v-model="row[f.prop]"
                  :field="f"
                />
                <el-input
                  v-else-if="editable && !f.readonly && f.type === 'textarea'"
                  v-model="row[f.prop]"
                  type="textarea"
                  :rows="2"
                />
                <span v-else>{{ formatCell(row[f.prop]) }}</span>
              </template>
            </el-table-column>
            <el-table-column v-if="editable" label="操作" width="80" fixed="right">
              <template #default="{ $index }">
                <el-button link type="danger" @click="items.splice($index, 1)">删</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-button v-if="editable" class="add-btn" type="primary" plain @click="pickerVisible = true">
            从台账选择设备
          </el-button>
        </el-card>
      </template>
      <template #footer>
        <el-button @click="visible = false">关闭</el-button>
        <el-button v-if="editable" type="primary" @click="saveMaster">保存</el-button>
      </template>
    </AppModal>

    <AppModal v-model="reprintVisible" title="补打条码" size="lg">
      <el-table
        ref="reprintTableRef"
        :data="reprintItems"
        border
        max-height="420"
        row-key="id"
        @selection-change="onReprintSelectionChange"
      >
        <el-table-column type="selection" width="48" reserve-selection />
        <el-table-column prop="device_code" label="设备编码" min-width="120" />
        <el-table-column prop="device_name" label="设备名称" min-width="140" />
        <el-table-column prop="label_print_count" label="已打次数" width="90" />
      </el-table>
      <template #footer>
        <el-button @click="reprintVisible = false">关闭</el-button>
        <el-button type="primary" :disabled="!reprintSelected.length" @click="doReprint">
          打印所选（{{ reprintSelected.length }}）
        </el-button>
      </template>
    </AppModal>

    <DeviceLedgerPicker
      v-model="pickerVisible"
      :dept-id="deptId"
      :campus-id="campusId"
      :check-id="checkId"
      :exclude-ids="excludeDeviceIds"
      @confirm="onDevicesPicked"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { useRoute } from 'vue-router'
import { CircleCheck } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type TableInstance } from 'element-plus'
import http from '@/api/http'
import CrudPage from '@/components/CrudPage.vue'
import AppModal from '@/components/AppModal.vue'
import GroupedFormFields from '@/components/form/GroupedFormFields.vue'
import FieldRenderer from '@/components/FieldRenderer.vue'
import DeviceLedgerPicker from '@/components/asset/DeviceLedgerPicker.vue'
import { getPageConfig } from '@/config/pageRegistry'
import { getDetailFields, getSchema } from '@/config/pageSchemas'
import { printInventoryReprintLabels } from '@/utils/printAssetLabel'
import { deviceLedgerSnapshot } from '@/utils/deviceLedgerSnapshot'

const route = useRoute()
const path = computed(() => '/' + String(route.params.module) + '/' + String(route.params.page))
const config = computed(() => getPageConfig(path.value)!)
const crudRef = ref<InstanceType<typeof CrudPage> | null>(null)
const visible = ref(false)
const pickerVisible = ref(false)
const master = ref<Record<string, unknown> | null>(null)
const items = ref<Record<string, unknown>[]>([])
const itemFields = getDetailFields('inventory_check_item')
const formFields = computed(() => {
  const fields = getSchema('inventory_check')
  if (editable.value) return fields
  return fields.map((f) => ({ ...f, readonly: true }))
})

const reprintVisible = ref(false)
const reprintCheckId = ref('')
const reprintItems = ref<Record<string, unknown>[]>([])
const reprintSelected = ref<Record<string, unknown>[]>([])
const reprintTableRef = ref<TableInstance | null>(null)

const modalTitle = computed(() => {
  if (!master.value?.id) return '资产盘点 新增'
  return isApproved(master.value) ? '资产盘点 查看' : '资产盘点 编辑'
})
const editable = computed(() => master.value != null && canModify(master.value))
const deptId = computed(() => (master.value?.dept_id ? String(master.value.dept_id) : ''))
const campusId = computed(() => (master.value?.campus_id ? String(master.value.campus_id) : ''))
const checkId = computed(() => (master.value?.id ? String(master.value.id) : ''))
const excludeDeviceIds = computed(() =>
  items.value.map((item) => String(item.device_id ?? '')).filter((id) => id && id !== 'undefined')
)

function formatCell(v: unknown) {
  if (v === true) return '是'
  if (v === false) return '否'
  return v ?? '-'
}

function isApproved(row: Record<string, unknown>) {
  return row.audit_status === 'approved'
}

function canModify(row: Record<string, unknown>) {
  return !isApproved(row)
}

function createNew() {
  const defaultType = config.value.listParams?.check_type
  master.value = {
    check_type: defaultType != null && defaultType !== '' ? String(defaultType) : 'annual',
    status: 'planning',
    audit_status: 'pending',
    check_year: new Date().getFullYear()
  }
  items.value = []
  visible.value = true
}

async function openDetail(row: Record<string, unknown>) {
  const { data } = await http.get(`/asset/inventory/${row.id}`)
  master.value = data.data
  items.value = (data.data?.items as Record<string, unknown>[]) ?? []
  visible.value = true
}

function onDeleted(row: Record<string, unknown>) {
  if (master.value?.id && String(master.value.id) === String(row.id)) {
    visible.value = false
    master.value = null
    items.value = []
  }
}

function onDevicesPicked(devices: Record<string, unknown>[]) {
  const existing = new Set(excludeDeviceIds.value)
  for (const device of devices) {
    const id = String(device.id ?? '')
    if (!id || existing.has(id)) continue
    existing.add(id)
    items.value.push({
      ...deviceLedgerSnapshot(device),
      expected_location: device.location_detail ?? '',
      actual_location: '',
      is_found: false,
      is_matched: false,
      need_reprint_label: false,
      label_printed: false,
      label_print_count: 0,
      condition_status: '',
      remark: ''
    })
  }
}

async function saveMaster() {
  if (!master.value || !editable.value) return
  if (!master.value.dept_id) {
    ElMessage.warning('请先选择科室')
    return
  }
  const { data } = await http.post('/asset/inventory', { ...master.value, items: items.value })
  master.value = data.data
  items.value = (data.data?.items as Record<string, unknown>[]) ?? []
  visible.value = false
  ElMessage.success('保存成功')
  crudRef.value?.load()
}

async function approveRow(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认审核该盘点单？审核后不可再修改或删除。', '审核', { type: 'warning' })
    await http.post(`/asset/inventory/${row.id}/approve`)
    ElMessage.success('审核成功')
    crudRef.value?.load()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      ElMessage.error('审核失败')
    }
  }
}

async function reviewSelected() {
  const rows = (crudRef.value?.getSelectedRows?.() ?? []).filter((r) => r?.id)
  if (!rows.length) {
    ElMessage.warning('请先勾选要审核的盘点单')
    return
  }
  const pending = rows.filter((r) => !isApproved(r))
  if (!pending.length) {
    ElMessage.warning('所选盘点单均已审核')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认审核选中的 ${pending.length} 张盘点单？审核后不可再修改或删除。`,
      '审核',
      { type: 'warning' }
    )
  } catch {
    return
  }
  let ok = 0
  for (const row of pending) {
    try {
      await http.post(`/asset/inventory/${row.id}/approve`)
      ok++
    } catch {
      ElMessage.error(`审核失败：${row.check_no ?? row.id}`)
      break
    }
  }
  if (ok > 0) {
    ElMessage.success(`已审核 ${ok} 张盘点单`)
    crudRef.value?.load()
  }
}

async function startRow(row: Record<string, unknown>) {
  await http.post(`/asset/inventory/${row.id}/start`)
  ElMessage.success('盘点已开始')
  crudRef.value?.load()
}

async function completeRow(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认完成该盘点任务？', '完成盘点', { type: 'warning' })
    await http.post(`/asset/inventory/${row.id}/complete`)
    ElMessage.success('盘点已完成')
    crudRef.value?.load()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      ElMessage.error('操作失败')
    }
  }
}

async function onNeedReprintChange(row: Record<string, unknown>, value: boolean) {
  if (!editable.value) return
  if (!master.value?.id || !row.id) {
    row.need_reprint_label = value
    return
  }
  try {
    await http.patch(`/asset/inventory/${master.value.id}/items/${row.id}`, {
      need_reprint_label: value
    })
    row.need_reprint_label = value
  } catch {
    ElMessage.error('更新补打标志失败')
  }
}

async function openReprint(row: Record<string, unknown>) {
  reprintCheckId.value = String(row.id)
  reprintSelected.value = []
  const { data } = await http.get(`/asset/inventory/${row.id}/reprint-items`)
  reprintItems.value = (data.data as Record<string, unknown>[]) ?? []
  reprintVisible.value = true
  await nextTick()
  reprintTableRef.value?.clearSelection()
  if (!reprintItems.value.length) {
    ElMessage.info('当前没有标记为需补打的明细')
  }
}

function onReprintSelectionChange(rows: Record<string, unknown>[]) {
  reprintSelected.value = rows
}

async function doReprint() {
  if (!reprintCheckId.value || !reprintSelected.value.length) return
  try {
    await printInventoryReprintLabels(reprintCheckId.value, reprintSelected.value)
    ElMessage.success('已打开打印预览，并记录打印流水')
    const { data } = await http.get(`/asset/inventory/${reprintCheckId.value}/reprint-items`)
    reprintItems.value = (data.data as Record<string, unknown>[]) ?? []
    reprintSelected.value = []
    await nextTick()
    reprintTableRef.value?.clearSelection()
  } catch (e) {
    const msg = e instanceof Error ? e.message : '打印失败'
    ElMessage.error(msg)
  }
}
</script>

<style scoped>
.detail-card {
  margin-top: 16px;
}
.add-btn {
  margin-top: 12px;
}
</style>
