<template>
  <div class="stock-query-page">
    <SystemPageCard
      title="库存查询"
      :loading="loading"
      show-pager
      v-model:page="page"
      v-model:size="size"
      :total="total"
      @page-change="load"
    >
      <template #beforeFilter>
        <el-radio-group v-model="queryMode" class="asset-query-mode-tabs">
          <el-radio-button value="detail">明细表</el-radio-button>
          <el-radio-button value="warehouse">仓库汇总表</el-radio-button>
          <el-radio-button value="category">分类汇总表</el-radio-button>
        </el-radio-group>
      </template>

      <template #filterBar>
        <PageFilterBar hide-keyword @search="onSearch" @reset="onReset">
          <template #filters>
            <el-select
              v-model="filters.warehouseId"
              placeholder="仓库"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option
                v-for="o in warehouses"
                :key="o.id"
                :label="o.warehouse_name"
                :value="o.id"
              />
            </el-select>
            <el-select
              v-model="filters.supplierId"
              placeholder="供应商"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option
                v-for="o in suppliers"
                :key="o.id"
                :label="o.supplier_name"
                :value="o.id"
              />
            </el-select>
            <el-select
              v-model="filters.manufacturerId"
              placeholder="生产厂家"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option
                v-for="o in manufacturers"
                :key="o.id"
                :label="o.manufacturer_name"
                :value="o.id"
              />
            </el-select>
            <el-select
              v-model="filters.assetCategoryId"
              placeholder="资产分类"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option
                v-for="o in assetCategories"
                :key="o.id"
                :label="o.category_name"
                :value="o.id"
              />
            </el-select>
          </template>
          <template #ownRow>
            <span class="filter-own-label">启用日期:</span>
            <el-date-picker
              v-model="filters.enableDateFrom"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="起"
              clearable
              class="filter-date"
              style="width: 138px"
              @change="onSearch"
            />
            <span class="filter-own-label">止:</span>
            <el-date-picker
              v-model="filters.enableDateTo"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="止"
              clearable
              class="filter-date"
              style="width: 138px"
              @change="onSearch"
            />
            <el-input
              v-model="filters.deviceName"
              placeholder="资产名称"
              clearable
              class="filter-item"
              @keyup.enter="onSearch"
              @clear="onSearch"
            />
            <el-input
              v-model="filters.specification"
              placeholder="规格/型号"
              clearable
              class="filter-item"
              @keyup.enter="onSearch"
              @clear="onSearch"
            />
          </template>
        </PageFilterBar>
      </template>

      <template #tableBarActions>
        <el-button type="primary" :icon="Download" @click="exportCsv">导出</el-button>
      </template>

      <template #footerSummary>
        <span class="value-summary-item"
          >合计总数量: <em class="value-summary-num">{{ valueSummary.totalCount }}</em>，</span
        >
        <span class="value-summary-item"
          >总金额: <em class="value-summary-num">{{ valueSummary.totalAmount }}</em>，</span
        >
        <span class="value-summary-item"
          >当前页数量: <em class="value-summary-num">{{ valueSummary.pageCount }}</em>，</span
        >
        <span class="value-summary-item"
          >当前页金额: <em class="value-summary-num">{{ valueSummary.pageAmount }}</em></span
        >
      </template>

      <el-table
        v-if="queryMode === 'detail'"
        ref="detailTableRef"
        v-loading="loading"
        :data="rows"
        border
        stripe
        class="system-table"
        :height="tableHeight"
        row-key="id"
        @selection-change="onSelectionChange"
        @row-dblclick="openDetail"
      >
        <el-table-column
          type="selection"
          width="48"
          align="center"
          class-name="col-selection"
          reserve-selection
        />
        <el-table-column
          type="index"
          label="序号"
          width="88"
          align="center"
          class-name="col-row-index"
          label-class-name="col-row-index"
          :index="rowIndexMethod"
        />
        <el-table-column prop="device_code" label="资产编码" min-width="120" show-overflow-tooltip sortable="custom" />
        <el-table-column prop="device_name" label="资产名称" min-width="160" show-overflow-tooltip sortable="custom" />
        <el-table-column prop="brand" label="品牌" min-width="100" show-overflow-tooltip />
        <el-table-column prop="specification" label="规格" min-width="100" show-overflow-tooltip sortable="custom" />
        <el-table-column prop="model" label="型号" min-width="100" show-overflow-tooltip />
        <el-table-column prop="warehouse_name" label="仓库" min-width="120" show-overflow-tooltip />
        <el-table-column prop="stock_quantity" label="库存数量" width="100" align="right" />
        <el-table-column prop="original_value" label="原值" width="110" align="right" />
        <el-table-column prop="net_value" label="当前净值" width="110" align="right" />
        <el-table-column prop="enable_date" label="启用日期" width="110" />
        <el-table-column prop="device_status" label="状态" width="100">
          <template #default="{ row }">
            <TableCellValue :field="{ prop: 'device_status', dictType: 'device_status' }" :value="row.device_status" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="88" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">查看</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <PageEmpty description="暂无库存数据" />
        </template>
      </el-table>

      <el-table
        v-else-if="queryMode === 'warehouse'"
        ref="warehouseTableRef"
        v-loading="loading"
        :data="rows"
        border
        stripe
        class="system-table"
        :height="tableHeight"
        row-key="id"
        @selection-change="onSelectionChange"
      >
        <el-table-column
          type="selection"
          width="48"
          align="center"
          class-name="col-selection"
          reserve-selection
        />
        <el-table-column
          type="index"
          label="序号"
          width="88"
          align="center"
          class-name="col-row-index"
          label-class-name="col-row-index"
          :index="rowIndexMethod"
        />
        <el-table-column prop="warehouse_code" label="仓库编码" width="120" show-overflow-tooltip />
        <el-table-column prop="warehouse_name" label="仓库" min-width="160" show-overflow-tooltip />
        <el-table-column prop="device_count" label="库存台数" width="110" align="right" />
        <el-table-column prop="total_assets" label="原值合计" width="140" align="right" />
        <el-table-column prop="total_net_value" label="净值合计" width="140" align="right" />
        <template #empty>
          <PageEmpty description="暂无仓库汇总数据" />
        </template>
      </el-table>

      <el-table
        v-else
        ref="categoryTableRef"
        v-loading="loading"
        :data="rows"
        border
        stripe
        class="system-table"
        :height="tableHeight"
        row-key="id"
        @selection-change="onSelectionChange"
      >
        <el-table-column
          type="selection"
          width="48"
          align="center"
          class-name="col-selection"
          reserve-selection
        />
        <el-table-column
          type="index"
          label="序号"
          width="88"
          align="center"
          class-name="col-row-index"
          label-class-name="col-row-index"
          :index="rowIndexMethod"
        />
        <el-table-column prop="category_code" label="分类编码" width="120" show-overflow-tooltip />
        <el-table-column prop="category_name" label="资产分类" min-width="160" show-overflow-tooltip />
        <el-table-column prop="device_count" label="库存台数" width="110" align="right" />
        <el-table-column prop="total_assets" label="原值合计" width="140" align="right" />
        <el-table-column prop="total_net_value" label="净值合计" width="140" align="right" />
        <template #empty>
          <PageEmpty description="暂无分类汇总数据" />
        </template>
      </el-table>
    </SystemPageCard>

    <el-drawer
      v-model="detailVisible"
      title="设备档案详情"
      size="86%"
      destroy-on-close
      class="stock-query-detail-drawer"
    >
      <DeviceLedgerForm
        v-if="detailDevice"
        :model="detailDevice"
        mode="view"
      />
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import type { TableInstance } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import TableCellValue from '@/components/table/TableCellValue.vue'
import DeviceLedgerForm from '@/components/asset/DeviceLedgerForm.vue'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import { useCrossPageSelection } from '@/composables/useCrossPageSelection'
import { promptListActionScope, assertScopeSelection } from '@/composables/useListActionScope'
import { useDict } from '@/composables/useDict'

type QueryMode = 'detail' | 'warehouse' | 'category'

type FilterState = {
  warehouseId: string[]
  supplierId: string[]
  manufacturerId: string[]
  assetCategoryId: string[]
  enableDateFrom: string
  enableDateTo: string
  deviceName: string
  specification: string
}

type ModeCache = {
  filters: FilterState
  page: number
  size: number
  rows: Record<string, unknown>[]
  total: number
  aggregates: Record<string, unknown>
  selectedIds: string[]
  loaded: boolean
}

function emptyFilters(): FilterState {
  return {
    warehouseId: [],
    supplierId: [],
    manufacturerId: [],
    assetCategoryId: [],
    enableDateFrom: '',
    enableDateTo: '',
    deviceName: '',
    specification: ''
  }
}

function cloneFilters(src: FilterState): FilterState {
  return {
    warehouseId: [...src.warehouseId],
    supplierId: [...src.supplierId],
    manufacturerId: [...src.manufacturerId],
    assetCategoryId: [...src.assetCategoryId],
    enableDateFrom: src.enableDateFrom,
    enableDateTo: src.enableDateTo,
    deviceName: src.deviceName,
    specification: src.specification
  }
}

function emptyModeCache(): ModeCache {
  return {
    filters: emptyFilters(),
    page: 1,
    size: 10,
    rows: [],
    total: 0,
    aggregates: {},
    selectedIds: [],
    loaded: false
  }
}

const { loadDict } = useDict()
const loading = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const queryMode = ref<QueryMode>('detail')
const aggregates = ref<Record<string, unknown>>({})
const tableHeight = useSystemTableHeight()
const modeCaches: Record<QueryMode, ModeCache> = {
  detail: emptyModeCache(),
  warehouse: emptyModeCache(),
  category: emptyModeCache()
}

function fmtAmt(n: number) {
  return n.toLocaleString('zh-CN', { minimumFractionDigits: 1, maximumFractionDigits: 2 })
}

const valueSummary = computed(() => {
  if (queryMode.value !== 'detail') {
    const pageCount = rows.value.reduce((acc, row) => {
      const v = Number(row.device_count)
      return acc + (Number.isFinite(v) ? v : 0)
    }, 0)
    const pageAmount = rows.value.reduce((acc, row) => {
      const v = Number(row.total_assets)
      return acc + (Number.isFinite(v) ? v : 0)
    }, 0)
    const totalCountRaw = aggregates.value.device_count
    const totalCount = totalCountRaw != null && totalCountRaw !== '' ? Number(totalCountRaw) : NaN
    const totalRaw = aggregates.value.sum_original_value
    const totalAmount = totalRaw != null && totalRaw !== '' ? Number(totalRaw) : NaN
    return {
      totalCount: Number.isFinite(totalCount) ? totalCount.toLocaleString('zh-CN') : '0',
      totalAmount: Number.isFinite(totalAmount) ? fmtAmt(totalAmount) : '—',
      pageCount: pageCount.toLocaleString('zh-CN'),
      pageAmount: fmtAmt(pageAmount)
    }
  }
  const pageAmount = rows.value.reduce((acc, row) => {
    const v = Number(row.original_value)
    return acc + (Number.isFinite(v) ? v : 0)
  }, 0)
  const totalRaw = aggregates.value.sum_original_value
  const totalAmount = totalRaw != null && totalRaw !== '' ? Number(totalRaw) : NaN
  return {
    totalCount: total.value.toLocaleString('zh-CN'),
    totalAmount: Number.isFinite(totalAmount) ? fmtAmt(totalAmount) : '—',
    pageCount: rows.value.length.toLocaleString('zh-CN'),
    pageAmount: fmtAmt(pageAmount)
  }
})

const detailTableRef = ref<TableInstance>()
const warehouseTableRef = ref<TableInstance>()
const categoryTableRef = ref<TableInstance>()
const {
  selectedCount,
  syncFromTable,
  selectedIds,
  setSelectedIds,
  clearAll,
  applyToCurrentPage
} = useCrossPageSelection()

function activeTableRef() {
  if (queryMode.value === 'warehouse') return warehouseTableRef.value
  if (queryMode.value === 'category') return categoryTableRef.value
  return detailTableRef.value
}

function clearSelection() {
  clearAll(activeTableRef())
}

const filters = reactive(emptyFilters())

function snapshotMode(mode: QueryMode) {
  modeCaches[mode] = {
    filters: cloneFilters(filters),
    page: page.value,
    size: size.value,
    rows: rows.value,
    total: total.value,
    aggregates: { ...aggregates.value },
    selectedIds: selectedIds(),
    loaded: modeCaches[mode].loaded || rows.value.length > 0 || total.value > 0
  }
}

async function restoreMode(mode: QueryMode) {
  const cache = modeCaches[mode]
  Object.assign(filters, cloneFilters(cache.filters))
  page.value = cache.page
  size.value = cache.size
  rows.value = cache.rows
  total.value = cache.total
  aggregates.value = { ...cache.aggregates }
  clearAll(detailTableRef.value)
  clearAll(warehouseTableRef.value)
  clearAll(categoryTableRef.value)
  setSelectedIds(cache.selectedIds)
  await nextTick()
  applyToCurrentPage(activeTableRef(), rows.value)
}

/** 明细/汇总各自缓存条件与结果；切换只恢复，不重查（对齐 AST-UI-28） */
watch(queryMode, async (next, prev) => {
  if (!prev || prev === next) return
  snapshotMode(prev)
  await restoreMode(next)
})

const warehouses = ref<any[]>([])
const suppliers = ref<any[]>([])
const manufacturers = ref<any[]>([])
const assetCategories = ref<any[]>([])
const deviceStatusOptions = ref<{ label: string; value: string }[]>([])

const detailVisible = ref(false)
const detailDevice = ref<Record<string, unknown> | null>(null)

function csv(ids: string[]) {
  return ids.filter(Boolean).join(',')
}

function listUrl() {
  if (queryMode.value === 'warehouse') return '/asset/device/warehouse-summary/page'
  if (queryMode.value === 'category') return '/asset/device/category-summary/page'
  return '/asset/device/page'
}

async function loadLookups() {
  const [whRes, supplierRes, mfrRes, acRes] = await Promise.all([
    http.get('/system/warehouses'),
    http.get('/system/supplier/list', { params: { limit: 500 } }),
    http.get('/system/manufacturer/list', { params: { limit: 500 } }),
    http.get('/system/asset_category/list')
  ])
  if (whRes.data.code === 0) warehouses.value = whRes.data.data ?? []
  if (supplierRes.data.code === 0) {
    const raw = supplierRes.data.data
    suppliers.value = Array.isArray(raw) ? raw : raw?.records ?? raw?.items ?? raw?.list ?? []
  }
  if (mfrRes.data.code === 0) {
    const raw = mfrRes.data.data
    manufacturers.value = Array.isArray(raw) ? raw : raw?.records ?? raw?.items ?? raw?.list ?? []
  }
  if (acRes.data.code === 0) assetCategories.value = acRes.data.data ?? []
  deviceStatusOptions.value = await loadDict('device_status')
}

function buildParams(overrides?: { page?: number; size?: number }) {
  const params: Record<string, string | number | boolean> = {
    page: overrides?.page ?? page.value,
    size: overrides?.size ?? size.value,
    stock_scope: 'warehouse'
  }
  const warehouse = csv(filters.warehouseId)
  const supplier = csv(filters.supplierId)
  const manufacturer = csv(filters.manufacturerId)
  const ac = csv(filters.assetCategoryId)
  if (warehouse) params.warehouse_id = warehouse
  if (supplier) params.supplier_id = supplier
  if (manufacturer) params.manufacturer_id = manufacturer
  if (ac) params.asset_category_id = ac
  if (filters.enableDateFrom) params.enable_dateFrom = filters.enableDateFrom
  if (filters.enableDateTo) params.enable_dateTo = filters.enableDateTo
  if (filters.deviceName.trim()) params.device_name = filters.deviceName.trim()
  if (filters.specification.trim()) params.specification = filters.specification.trim()
  return params
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get(listUrl(), { params: buildParams() })
    if (data.code === 0) {
      rows.value = data.data?.records ?? data.data?.items ?? data.data?.list ?? []
      total.value = data.data?.total ?? 0
      aggregates.value = data.data?.aggregates ?? {}
      modeCaches[queryMode.value].loaded = true
      snapshotMode(queryMode.value)
      await nextTick()
      applyToCurrentPage(activeTableRef(), rows.value)
    }
  } finally {
    loading.value = false
  }
}

function onSearch() {
  page.value = 1
  load()
}

function onReset() {
  Object.assign(filters, emptyFilters())
  clearSelection()
  onSearch()
}

function onSelectionChange(selection: Record<string, unknown>[]) {
  syncFromTable(selection, rows.value)
}

function rowIndexMethod(index: number) {
  return (page.value - 1) * size.value + index + 1
}

async function openDetail(row: Record<string, unknown>) {
  try {
    const { data } = await http.get(`/asset/device/${row.id}/detail`)
    if (data.code === 0 && data.data) {
      detailDevice.value = data.data
      detailVisible.value = true
    } else {
      ElMessage.warning(data.message || '未找到设备详情')
    }
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载设备详情失败')
  }
}

const DETAIL_EXPORT_COLUMNS: { key: string; label: string }[] = [
  { key: 'device_code', label: '资产编码' },
  { key: 'device_name', label: '资产名称' },
  { key: 'brand', label: '品牌' },
  { key: 'specification', label: '规格' },
  { key: 'model', label: '型号' },
  { key: 'warehouse_name', label: '仓库' },
  { key: 'stock_quantity', label: '库存数量' },
  { key: 'original_value', label: '原值' },
  { key: 'net_value', label: '当前净值' },
  { key: 'enable_date', label: '启用日期' },
  { key: 'device_status', label: '状态' }
]

const WAREHOUSE_EXPORT_COLUMNS: { key: string; label: string }[] = [
  { key: 'warehouse_code', label: '仓库编码' },
  { key: 'warehouse_name', label: '仓库' },
  { key: 'device_count', label: '库存台数' },
  { key: 'total_assets', label: '原值合计' },
  { key: 'total_net_value', label: '净值合计' }
]

const CATEGORY_EXPORT_COLUMNS: { key: string; label: string }[] = [
  { key: 'category_code', label: '分类编码' },
  { key: 'category_name', label: '资产分类' },
  { key: 'device_count', label: '库存台数' },
  { key: 'total_assets', label: '原值合计' },
  { key: 'total_net_value', label: '净值合计' }
]

function exportColumns() {
  if (queryMode.value === 'warehouse') return WAREHOUSE_EXPORT_COLUMNS
  if (queryMode.value === 'category') return CATEGORY_EXPORT_COLUMNS
  return DETAIL_EXPORT_COLUMNS
}

function cellText(row: Record<string, unknown>, key: string) {
  const raw = row[key]
  if (key === 'device_status') {
    const hit = deviceStatusOptions.value.find((o) => o.value === String(raw ?? ''))
    return hit?.label ?? (raw == null || raw === '' ? '' : String(raw))
  }
  return raw == null ? '' : String(raw)
}

async function resolveExportRows(actionLabel: string): Promise<Record<string, unknown>[] | null> {
  const scope = await promptListActionScope(selectedCount.value, actionLabel)
  if (!scope) return null
  if (!assertScopeSelection(scope, selectedCount.value)) return null
  if (scope === 'selected') {
    const idSet = new Set(selectedIds())
    const selected = rows.value.filter((r) => idSet.has(String(r.id)))
    if (selected.length === selectedCount.value) return selected
    const all = await fetchAllRows()
    return all.filter((r) => idSet.has(String(r.id)))
  }
  return fetchAllRows()
}

async function fetchAllRows() {
  const totalN = total.value || 0
  const fetchSize = Math.min(Math.max(totalN, 1), 5000)
  if (totalN > 5000) {
    ElMessage.warning(`查询结果共 ${totalN} 条，本次仅导出前 5000 条`)
  }
  const { data } = await http.get(listUrl(), {
    params: buildParams({ page: 1, size: fetchSize })
  })
  if (data.code !== 0) {
    ElMessage.error(data.message || '加载导出数据失败')
    return []
  }
  return (data.data?.records ?? data.data?.items ?? data.data?.list ?? []) as Record<string, unknown>[]
}

async function exportCsv() {
  const exportRows = await resolveExportRows('导出')
  if (!exportRows) return
  if (!exportRows.length) {
    ElMessage.warning('暂无数据可导出')
    return
  }
  const cols = exportColumns()
  const lines = [cols.map((c) => c.label).join(',')]
  for (const r of exportRows) {
    lines.push(cols.map((c) => `"${cellText(r, c.key).replace(/"/g, '""')}"`).join(','))
  }
  const blob = new Blob(['\uFEFF' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  const name =
    queryMode.value === 'warehouse'
      ? 'stock_warehouse_summary_export.csv'
      : queryMode.value === 'category'
        ? 'stock_category_summary_export.csv'
        : 'stock_query_export.csv'
  a.download = name
  a.click()
  URL.revokeObjectURL(a.href)
}

onMounted(async () => {
  await loadLookups()
  await load()
})
</script>

<style scoped>
.stock-query-page {
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

:deep(.filter-fields) {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 12px;
}

.filter-item {
  width: 168px;
  flex: 0 0 auto;
}

.filter-item.filter-multi {
  width: 200px;
  min-width: 168px;
}

:deep(.filter-date.el-date-editor),
:deep(.filter-date) {
  --el-date-editor-width: 138px;
  width: 138px !important;
  max-width: 138px !important;
  flex: 0 0 138px !important;
}

.filter-own-label {
  color: var(--el-text-color-regular);
  font-size: 14px;
  white-space: nowrap;
  line-height: 32px;
}

:deep(.filter-search-btns) {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex: 0 0 auto;
}

:deep(.filter-search-btns .el-button + .el-button) {
  margin-left: 0;
}

:deep(.col-selection .cell) {
  display: flex;
  justify-content: center;
  align-items: center;
  padding-left: 0 !important;
  padding-right: 0 !important;
}

.asset-query-mode-tabs :deep(.el-radio-button__inner) {
  height: 36px;
  padding: 0 18px;
  font-size: 14px;
  line-height: 34px;
}

.value-summary-item {
  margin-right: 2px;
}
.value-summary-num {
  font-weight: 700;
  color: var(--el-color-danger);
}
</style>

<style>
.stock-query-detail-drawer .el-drawer__body {
  padding: 12px 16px 24px;
  overflow: auto;
  height: 100%;
}
</style>
