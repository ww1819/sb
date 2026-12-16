<template>
  <AppModal v-model="visible" :title="multiple ? '选择目标设备（可多选）' : '选择设备'" size="xl" @close="onClose">
    <div class="device-picker">
      <div class="meis-query-box device-picker-query">
        <div class="meis-query-body">
          <div class="device-picker-row">
            <el-input
              v-model="filters.deviceName"
              clearable
              placeholder="名称/简码"
              class="filter-item filter-text"
              @keyup.enter="onSearch"
            />
            <el-input
              v-model="filters.specification"
              clearable
              placeholder="规格"
              class="filter-item filter-text"
              @keyup.enter="onSearch"
            />
            <el-input
              v-model="filters.model"
              clearable
              placeholder="型号"
              class="filter-item filter-text"
              @keyup.enter="onSearch"
            />
            <el-input
              v-model="filters.serialNumber"
              clearable
              placeholder="序列号"
              class="filter-item filter-text"
              @keyup.enter="onSearch"
            />
            <el-input
              v-model="filters.powerTagCode"
              clearable
              placeholder="电流标签"
              class="filter-item filter-text"
              @keyup.enter="onSearch"
            />
            <el-select
              v-model="filters.deviceStatus"
              clearable
              placeholder="设备状态"
              class="filter-item"
            >
              <el-option v-for="o in statusOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <div class="filter-search-btns">
              <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
              <el-button :icon="RefreshLeft" @click="onReset">重置</el-button>
            </div>
          </div>
          <div class="device-picker-row">
            <span class="filter-own-label">日期:</span>
            <el-date-picker
              v-model="filters.enableDateFrom"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder=" "
              clearable
              class="filter-item filter-date"
            />
            <span class="filter-own-label">止:</span>
            <el-date-picker
              v-model="filters.enableDateTo"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder=" "
              clearable
              class="filter-item filter-date"
            />
          </div>
        </div>
      </div>

      <div class="detail-table-wrap meis-table-wrap device-picker-table">
        <el-table
          ref="tableRef"
          v-loading="loading"
          class="detail-table system-table"
          :data="rows"
          row-key="id"
          highlight-current-row
          height="100%"
          @row-click="onRowClick"
          @row-dblclick="onDblClick"
          @selection-change="onSelectionChange"
          @sort-change="onSortChange"
        >
          <el-table-column
            v-if="multiple"
            type="selection"
            width="48"
            align="center"
            reserve-selection
            fixed="left"
            class-name="col-selection"
            label-class-name="col-selection"
          />
          <el-table-column v-else width="48" align="center" fixed="left">
            <template #default="{ row }">
              <el-radio :model-value="selectedId" :value="String(row.id)" @change="selectRow(row)" />
            </template>
          </el-table-column>
          <el-table-column
            label="序号"
            width="56"
            align="center"
            fixed="left"
            class-name="col-row-index"
            label-class-name="col-row-index"
          >
            <template #default="{ $index }">{{ (page - 1) * pageSize + $index + 1 }}</template>
          </el-table-column>
          <DeviceLedgerTableColumns
            code-fixed="left"
            :sortable-props="['device_name', 'brand', 'specification']"
          />
        </el-table>
        <div class="meis-table-footer device-picker-pager">
          <el-pagination
            :current-page="page"
            :page-size="pageSize"
            :total="total"
            layout="total, prev, pager, next"
            background
            @current-change="onPageChange"
          />
        </div>
      </div>
    </div>

    <template #footer>
      <el-button :icon="CircleClose" @click="visible = false">取消</el-button>
      <el-button
        v-if="multiple"
        type="primary"
        :icon="Select"
        :disabled="!selectedMany.length"
        @click="confirmMany"
      >
        确认（{{ selectedMany.length }}）
      </el-button>
      <el-button
        v-else
        type="primary"
        :icon="Select"
        :disabled="!selected"
        @click="confirmRow(selected!)"
      >
        确认
      </el-button>
    </template>
  </AppModal>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { CircleClose, RefreshLeft, Search, Select } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import DeviceLedgerTableColumns from '@/components/table/DeviceLedgerTableColumns.vue'
import { useDict } from '@/composables/useDict'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    multiple?: boolean
    /** 本单/本行已选台账，列表中排除（PLT-PUR-DEV-LINK / 采购申请） */
    excludeIds?: string[]
  }>(),
  { multiple: false, excludeIds: () => [] }
)
const emit = defineEmits<{
  'update:modelValue': [v: boolean]
  confirm: [device: Record<string, unknown>]
  confirmMany: [devices: Record<string, unknown>[]]
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const loading = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const pageSize = 10
const total = ref(0)
const selected = ref<Record<string, unknown> | null>(null)
const selectedMany = ref<Record<string, unknown>[]>([])
const tableRef = ref()
const selectedId = computed(() => (selected.value?.id ? String(selected.value.id) : ''))
const statusOptions = ref<{ label: string; value: string }[]>([])
const { loadDict } = useDict()

const filters = reactive({
  deviceName: '',
  specification: '',
  model: '',
  serialNumber: '',
  powerTagCode: '',
  deviceStatus: '',
  enableDateFrom: '',
  enableDateTo: ''
})
const sortField = ref<string | null>(null)
const sortOrder = ref<'asc' | 'desc' | null>(null)

async function load() {
  loading.value = true
  try {
    const params: Record<string, string | number | boolean> = {
      page: page.value,
      size: pageSize,
      hide_returned: true
    }
    if (filters.deviceName.trim()) params.device_name = filters.deviceName.trim()
    if (filters.specification.trim()) params.specification = filters.specification.trim()
    if (filters.model.trim()) params.model = filters.model.trim()
    if (filters.serialNumber.trim()) params.serial_number = filters.serialNumber.trim()
    if (filters.powerTagCode.trim()) params.power_tag_code = filters.powerTagCode.trim()
    if (filters.deviceStatus) params.device_status = filters.deviceStatus
    if (filters.enableDateFrom) params.enable_dateFrom = filters.enableDateFrom
    if (filters.enableDateTo) params.enable_dateTo = filters.enableDateTo
    if (sortField.value && sortOrder.value) {
      params.sortBy = sortField.value
      params.sortOrder = sortOrder.value
    }
    const ban = (props.excludeIds ?? []).map(String).filter(Boolean)
    if (ban.length) params.excludeIds = ban.join(',')
    const { data } = await http.get('/asset/device/page', { params })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '加载设备列表失败')
      rows.value = []
      total.value = 0
      return
    }
    rows.value = (data.data?.records ?? []) as Record<string, unknown>[]
    total.value = Number(data.data?.total ?? 0)
  } finally {
    loading.value = false
  }
}

function onSearch() {
  page.value = 1
  load()
}

function onPageChange(next: number) {
  page.value = next
  load()
}

function onSortChange(payload: { prop: string; order: string | null }) {
  const { prop, order } = payload
  if (!prop || !order) {
    sortField.value = null
    sortOrder.value = null
  } else {
    sortField.value = prop
    sortOrder.value = order === 'ascending' ? 'asc' : 'desc'
  }
  page.value = 1
  load()
}

function onReset() {
  filters.deviceName = ''
  filters.specification = ''
  filters.model = ''
  filters.serialNumber = ''
  filters.powerTagCode = ''
  filters.deviceStatus = ''
  filters.enableDateFrom = ''
  filters.enableDateTo = ''
  sortField.value = null
  sortOrder.value = null
  tableRef.value?.clearSort?.()
  page.value = 1
  load()
}

function selectRow(row: Record<string, unknown>) {
  selected.value = row
}

function onRowClick(row: Record<string, unknown>) {
  if (props.multiple) return
  selectRow(row)
}

function onDblClick(row: Record<string, unknown>) {
  if (props.multiple) return
  confirmRow(row)
}

function onSelectionChange(list: Record<string, unknown>[]) {
  selectedMany.value = list
}

function confirmRow(row: Record<string, unknown>) {
  emit('confirm', row)
  visible.value = false
}

function confirmMany() {
  emit('confirmMany', selectedMany.value)
  // 兼容只监听 confirm 的调用方：多选时也发第一条
  if (selectedMany.value[0]) emit('confirm', selectedMany.value[0])
  visible.value = false
}

function onClose() {
  selected.value = null
  selectedMany.value = []
  tableRef.value?.clearSelection?.()
}

watch(
  () => props.modelValue,
  (open) => {
    if (!open) return
    selected.value = null
    selectedMany.value = []
    page.value = 1
    load()
  }
)

onMounted(async () => {
  const opts = await loadDict('device_status')
  statusOptions.value = opts.map((o: { label: string; value: string }) => ({
    label: o.label,
    value: o.value
  }))
})
</script>

<style scoped>
.device-picker {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  height: 100%;
  /* 上/下各留 3px：顶边框不被裁切；明细贴满后底与弹窗底栏仅留 3px */
  padding-top: 3px;
  padding-bottom: 3px;
  box-sizing: border-box;
}
.device-picker-query {
  margin: 0 3px 3px;
  flex-shrink: 0;
  border: 1px solid var(--meis-report-border, #b7d4ea);
  background: #fff;
  box-sizing: border-box;
}
.device-picker-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-start;
  gap: 10px 12px;
}
.device-picker-row + .device-picker-row {
  margin-top: 10px;
}
.device-picker-query :deep(.filter-item) {
  width: 160px;
}
.device-picker-query :deep(.filter-text) {
  width: 160px;
}
.device-picker-query :deep(.filter-date.el-date-editor),
.device-picker-query :deep(.filter-date) {
  --el-date-editor-width: 150px;
  width: 150px !important;
  max-width: 150px !important;
}
.filter-own-label {
  color: var(--el-text-color-regular);
  font-size: 14px;
  white-space: nowrap;
  line-height: 32px;
}
.filter-search-btns {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.filter-search-btns :deep(.el-button + .el-button) {
  margin-left: 0;
}
.device-picker-table {
  width: 100%;
  margin-bottom: 0;
  border-radius: 0;
  border-left: none;
  border-right: none;
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.device-picker-table :deep(.el-table) {
  flex: 1 1 auto;
}
.device-picker-pager {
  justify-content: flex-end;
  flex-shrink: 0;
}
</style>
