<template>
  <div class="inventory-page">
    <CrudPage
      ref="crudRef"
      :config="config"
      detail-mode
      enable-view
      delete-url="/asset/inventory"
      :can-edit="canModify"
      :can-delete="canModify"
      :operation-column-width="400"
      @detail="openEdit"
      @view="openView"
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

    <AppModal v-model="visible" :title="modalTitle" size="xl" dialog-class="inventory-check-modal">
      <div v-if="master" class="inventory-check-form master-detail">
        <GroupedFormFields
          :table="config.table"
          :model="master"
          :fields="formFields"
          :group-columns="config.formGroupColumns"
          :group-titles="config.formGroupTitles"
          :group-rows="inventoryFormRows"
          flow
        />
        <div ref="wrapRef" class="detail-table-wrap meis-table-wrap">
          <el-table
            :data="items"
            border
            class="detail-table system-table"
            style="width: 100%"
            :height="tablePixelHeight"
          >
            <el-table-column
              v-if="editable"
              type="selection"
              width="48"
              align="center"
              fixed="left"
              class-name="col-selection"
              label-class-name="col-selection"
            />
            <el-table-column
              label="序号"
              width="56"
              align="center"
              fixed="left"
              class-name="col-row-index"
              label-class-name="col-row-index"
            >
              <template #default="{ $index }">{{ $index + 1 }}</template>
            </el-table-column>
            <el-table-column
              v-for="f in itemFields"
              :key="f.prop"
              :prop="f.prop"
              :label="f.label"
              :min-width="f.width ?? 120"
              show-overflow-tooltip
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
                  :rows="1"
                />
                <el-input
                  v-else-if="editable && !f.readonly"
                  v-model="row[f.prop]"
                />
                <span v-else>{{ formatCell(row[f.prop]) }}</span>
              </template>
            </el-table-column>
            <el-table-column v-if="editable" label="操作" width="88" align="center" fixed="right">
              <template #default="{ $index }">
                <el-button link type="danger" @click="removeItem($index)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
      <template #footer>
        <el-button
          v-if="editable"
          type="primary"
          plain
          :icon="Plus"
          @click="pickerVisible = true"
        >
          添加明细
        </el-button>
        <el-button :icon="CircleClose" @click="visible = false">
          {{ editable ? '取消' : '关闭' }}
        </el-button>
        <el-button v-if="editable" type="primary" :icon="Select" @click="saveMaster">保存</el-button>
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
        <el-button :icon="CircleClose" @click="reprintVisible = false">关闭</el-button>
        <el-button type="primary" :icon="Printer" :disabled="!reprintSelected.length" @click="doReprint">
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
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { CircleCheck, CircleClose, Plus, Printer, Select } from '@element-plus/icons-vue'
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
  const fields = getSchema('inventory_check').filter((f) => {
    if (f.form === false) return false
    if (f.readonly && f.form !== true) return false
    return true
  })
  if (editable.value) return fields
  return fields.map((f) => ({ ...f, readonly: true }))
})

/** 审核人/审核日期并入第二行；第三行：数量 + 途径 + 备注 */
const inventoryFormRows = {
  basic: [
    ['check_no', 'check_name', 'warehouse_id', 'check_type', 'campus_id', 'dept_id'],
    [
      'check_year',
      'start_date',
      'end_date',
      'checker_id',
      'supervisor_id',
      'created_by_name',
      'created_at',
      'approved_by_name',
      'approved_at'
    ],
    ['total_count', 'checked_count', 'mismatch_count', 'create_channel', 'confirm_channel', 'remark']
  ]
} as const

const reprintVisible = ref(false)
const reprintCheckId = ref('')
const reprintItems = ref<Record<string, unknown>[]>([])
const reprintSelected = ref<Record<string, unknown>[]>([])
const reprintTableRef = ref<TableInstance | null>(null)
const wrapRef = ref<HTMLElement | null>(null)
const tablePixelHeight = ref(360)
let resizeObserver: ResizeObserver | null = null

const editorMode = ref<'edit' | 'view'>('edit')
const modalTitle = computed(() => {
  if (!master.value?.id) return '资产盘点 新增'
  if (editorMode.value === 'view' || isApproved(master.value)) return '资产盘点 查看'
  return '资产盘点 编辑'
})
const editable = computed(
  () => master.value != null && editorMode.value !== 'view' && canModify(master.value)
)
const deptId = computed(() => (master.value?.dept_id ? String(master.value.dept_id) : ''))
const campusId = computed(() => (master.value?.campus_id ? String(master.value.campus_id) : ''))
const checkId = computed(() => (master.value?.id ? String(master.value.id) : ''))
const excludeDeviceIds = computed(() =>
  items.value.map((item) => String(item.device_id ?? '')).filter((id) => id && id !== 'undefined')
)

function syncTableHeight() {
  const el = wrapRef.value
  if (!el) return
  const h = Math.floor(el.getBoundingClientRect().height)
  tablePixelHeight.value = h > 120 ? h : 360
}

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
  editorMode.value = 'edit'
  master.value = {
    check_type: defaultType != null && defaultType !== '' ? String(defaultType) : 'annual',
    status: 'planning',
    audit_status: 'pending',
    check_year: new Date().getFullYear()
  }
  items.value = []
  visible.value = true
  nextTick(syncTableHeight)
}

async function openDetail(row: Record<string, unknown>, mode: 'edit' | 'view' = 'edit') {
  editorMode.value = mode
  const { data } = await http.get(`/asset/inventory/${row.id}`)
  master.value = data.data
  items.value = (data.data?.items as Record<string, unknown>[]) ?? []
  visible.value = true
  nextTick(syncTableHeight)
}

function openEdit(row: Record<string, unknown>) {
  return openDetail(row, 'edit')
}

function openView(row: Record<string, unknown>) {
  return openDetail(row, 'view')
}

async function removeItem(index: number) {
  try {
    await ElMessageBox.confirm('确认删除该明细？', '删除明细', { type: 'warning' })
  } catch {
    return
  }
  items.value.splice(index, 1)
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
  nextTick(syncTableHeight)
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

onMounted(() => {
  window.addEventListener('resize', syncTableHeight)
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  window.removeEventListener('resize', syncTableHeight)
})

watch(visible, (v) => {
  if (!v) {
    resizeObserver?.disconnect()
    resizeObserver = null
    return
  }
  nextTick(() => {
    syncTableHeight()
    if (wrapRef.value && typeof ResizeObserver !== 'undefined') {
      resizeObserver?.disconnect()
      resizeObserver = new ResizeObserver(() => syncTableHeight())
      resizeObserver.observe(wrapRef.value)
    }
  })
})
</script>

<style scoped>
.inventory-check-form {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  width: 100%;
}
.detail-table-wrap {
  flex: 1 1 auto;
  width: 100%;
  max-width: 100%;
  min-width: 0;
  min-height: 180px;
  margin-bottom: 0;
  border-radius: 0;
  border-left: none;
  border-right: none;
  overflow: hidden;
}
.detail-table-wrap :deep(.el-table th.el-table__cell),
.detail-table-wrap :deep(.el-table td.el-table__cell) {
  padding: 8px 6px !important;
  height: 44px !important;
  box-sizing: border-box !important;
}
.detail-table-wrap :deep(.el-table__row) {
  height: 44px !important;
}
.detail-table-wrap :deep(.el-table th.el-table__cell) {
  background-color: var(--meis-report-header-bg, #d6ebf8) !important;
  color: #303133 !important;
  font-weight: 700;
}
.detail-table-wrap :deep(.el-table th.el-table__cell .cell),
.detail-table-wrap :deep(.el-table td.el-table__cell .cell) {
  line-height: 24px;
  min-height: 24px;
  color: #303133;
  white-space: nowrap !important;
  overflow: hidden;
  text-overflow: ellipsis;
}
.detail-table-wrap :deep(.el-table th.el-table__cell .cell) {
  font-weight: 700;
}
</style>
