<template>
  <div class="asset-query-page">
    <SystemPageCard
      title="资产综合查询"
      :loading="loading"
      show-pager
      v-model:page="page"
      v-model:size="size"
      :total="total"
      @page-change="load"
    >
      <template #beforeFilter>
        <el-radio-group v-model="queryMode" class="asset-query-mode-tabs">
          <el-radio-button value="detail">资产明细查询</el-radio-button>
          <el-radio-button value="dept">科室汇总查询</el-radio-button>
        </el-radio-group>
      </template>

      <template #filterBar>
        <!-- 上行：供应商→院区→科室→财务分类→资产分类；下行：日期查询→设备状态… -->
        <PageFilterBar hide-keyword @search="onSearch" @reset="onReset">
          <template #filters>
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
                :label="o.supplier_code ? `${o.supplier_code} ${o.supplier_name}` : o.supplier_name"
                :value="o.id"
              />
            </el-select>
            <el-select
              v-model="filters.campusId"
              placeholder="院区"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in campuses" :key="o.id" :label="o.campus_name" :value="o.id" />
            </el-select>
            <el-select
              v-model="filters.deptId"
              placeholder="使用科室"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in departments" :key="o.id" :label="o.dept_name" :value="o.id" />
            </el-select>
            <el-select
              v-model="filters.financeCategoryId"
              placeholder="财务分类"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in financeCategories" :key="o.id" :label="o.finance_name" :value="o.id" />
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
              <el-option v-for="o in assetCategories" :key="o.id" :label="o.category_name" :value="o.id" />
            </el-select>
          </template>
          <template #ownRow>
            <span class="filter-own-label">日期:</span>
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
            <el-select
              v-model="filters.deviceStatus"
              placeholder="设备状态"
              clearable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in deviceStatusOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-select v-model="filters.riskLevel" placeholder="风险等级" clearable class="filter-item" @change="onSearch">
              <el-option v-for="o in riskLevelOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-select v-model="filters.flagFilter" placeholder="质控标记" clearable class="filter-item" @change="onSearch">
              <el-option label="计量设备" value="metrology" />
              <el-option label="保养设备" value="maintain" />
              <el-option label="巡检设备" value="inspection" />
              <el-option label="生命支持" value="life" />
              <el-option label="应急设备" value="emergency" />
            </el-select>
          </template>
        </PageFilterBar>
      </template>

      <template #tableBarActions>
        <el-button type="primary" :icon="Download" @click="exportCsv">导出</el-button>
        <el-button type="success" :icon="Printer" @click="onPrint">打印</el-button>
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
        <el-table-column prop="device_code" label="资产编码" min-width="120" show-overflow-tooltip />
        <el-table-column prop="device_name" label="资产名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="brand" label="品牌" min-width="100" show-overflow-tooltip />
        <el-table-column prop="model" label="型号" min-width="100" show-overflow-tooltip />
        <el-table-column prop="unit_name" label="单位" width="80" show-overflow-tooltip />
        <el-table-column prop="enable_date" label="启用日期" width="110" />
        <el-table-column prop="manufacturer_name" label="生产厂家" min-width="140" show-overflow-tooltip />
        <el-table-column prop="supplier_name" label="供应商" min-width="140" show-overflow-tooltip />
        <el-table-column prop="registration_no" label="注册证号" min-width="140" show-overflow-tooltip />
        <el-table-column prop="dept_name" label="使用科室" min-width="120" show-overflow-tooltip />
        <el-table-column prop="campus_name" label="院区" min-width="100" show-overflow-tooltip />
        <el-table-column prop="category_name" label="68码分类" min-width="140" show-overflow-tooltip />
        <el-table-column prop="asset_category_name" label="资产分类" min-width="120" show-overflow-tooltip />
        <el-table-column prop="device_status" label="状态" width="100">
          <template #default="{ row }">
            <TableCellValue :field="{ prop: 'device_status', dictType: 'device_status' }" :value="row.device_status" />
          </template>
        </el-table-column>
        <el-table-column prop="original_value" label="原值" width="100" align="right" />
        <template #empty>
          <PageEmpty description="暂无匹配设备" />
        </template>
      </el-table>

      <el-table
        v-if="queryMode === 'dept'"
        ref="deptTableRef"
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
        <el-table-column prop="dept_code" label="科室编码" width="110" show-overflow-tooltip />
        <el-table-column prop="dept_name" label="使用科室" min-width="160" show-overflow-tooltip />
        <el-table-column prop="device_count" label="设备台数" width="110" align="right" />
        <el-table-column prop="total_assets" label="总资产" width="140" align="right" />
        <template #empty>
          <PageEmpty description="暂无科室汇总数据" />
        </template>
      </el-table>
    </SystemPageCard>

    <el-drawer
      v-model="detailVisible"
      title="设备档案详情"
      size="86%"
      destroy-on-close
      class="asset-query-detail-drawer"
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
import { Download, Printer } from '@element-plus/icons-vue'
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

type QueryMode = 'detail' | 'dept'

type FilterState = {
  supplierId: string[]
  campusId: string[]
  deptId: string[]
  financeCategoryId: string[]
  assetCategoryId: string[]
  enableDateFrom: string
  enableDateTo: string
  deviceStatus: string[]
  riskLevel: string
  flagFilter: string
}

type ModeCache = {
  keyword: string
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
    supplierId: [],
    campusId: [],
    deptId: [],
    financeCategoryId: [],
    assetCategoryId: [],
    enableDateFrom: '',
    enableDateTo: '',
    deviceStatus: [],
    riskLevel: '',
    flagFilter: ''
  }
}

function cloneFilters(src: FilterState): FilterState {
  return {
    supplierId: [...src.supplierId],
    campusId: [...src.campusId],
    deptId: [...src.deptId],
    financeCategoryId: [...src.financeCategoryId],
    assetCategoryId: [...src.assetCategoryId],
    enableDateFrom: src.enableDateFrom,
    enableDateTo: src.enableDateTo,
    deviceStatus: [...src.deviceStatus],
    riskLevel: src.riskLevel,
    flagFilter: src.flagFilter
  }
}

function emptyModeCache(): ModeCache {
  return {
    keyword: '',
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
const keyword = ref('')
const queryMode = ref<QueryMode>('detail')
const aggregates = ref<Record<string, unknown>>({})
const tableHeight = useSystemTableHeight()
const modeCaches: Record<QueryMode, ModeCache> = {
  detail: emptyModeCache(),
  dept: emptyModeCache()
}

function fmtAmt(n: number) {
  return n.toLocaleString('zh-CN', { minimumFractionDigits: 1, maximumFractionDigits: 2 })
}

const valueSummary = computed(() => {
  if (queryMode.value === 'dept') {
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
const deptTableRef = ref<TableInstance>()
const {
  selectedCount,
  syncFromTable,
  selectedIds,
  setSelectedIds,
  clearAll,
  applyToCurrentPage
} = useCrossPageSelection()

function activeTableRef() {
  return queryMode.value === 'dept' ? deptTableRef.value : detailTableRef.value
}

function clearSelection() {
  clearAll(activeTableRef())
}

const filters = reactive(emptyFilters())

function snapshotMode(mode: QueryMode) {
  modeCaches[mode] = {
    keyword: keyword.value,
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
  keyword.value = cache.keyword
  Object.assign(filters, cloneFilters(cache.filters))
  page.value = cache.page
  size.value = cache.size
  rows.value = cache.rows
  total.value = cache.total
  aggregates.value = { ...cache.aggregates }
  clearAll(detailTableRef.value)
  clearAll(deptTableRef.value)
  setSelectedIds(cache.selectedIds)
  await nextTick()
  applyToCurrentPage(activeTableRef(), rows.value)
}

/** 明细/汇总各自缓存条件与结果；切换只恢复，不重查（AST-UI-28） */
watch(queryMode, async (next, prev) => {
  if (!prev || prev === next) return
  snapshotMode(prev)
  await restoreMode(next)
})

const campuses = ref<any[]>([])
const departments = ref<any[]>([])
const suppliers = ref<any[]>([])
const assetCategories = ref<any[]>([])
const financeCategories = ref<any[]>([])
const deviceStatusOptions = ref<{ label: string; value: string }[]>([])
const riskLevelOptions = ref<{ label: string; value: string }[]>([])

const detailVisible = ref(false)
const detailDevice = ref<Record<string, unknown> | null>(null)

function csv(ids: string[]) {
  return ids.filter(Boolean).join(',')
}

function listUrl() {
  return queryMode.value === 'dept'
    ? '/asset/medical_device/query/dept-summary/page'
    : '/asset/medical_device/query/page'
}

async function loadLookups() {
  const [campusRes, deptRes, supplierRes, acRes, fcRes] = await Promise.all([
    http.get('/system/campuses'),
    http.get('/system/departments'),
    http.get('/system/supplier/list', { params: { limit: 500 } }),
    http.get('/system/asset_category/list'),
    http.get('/system/finance_category/list')
  ])
  if (campusRes.data.code === 0) campuses.value = campusRes.data.data ?? []
  if (deptRes.data.code === 0) departments.value = deptRes.data.data ?? []
  if (supplierRes.data.code === 0) {
    const raw = supplierRes.data.data
    suppliers.value = Array.isArray(raw) ? raw : raw?.records ?? raw?.items ?? raw?.list ?? []
  }
  if (acRes.data.code === 0) assetCategories.value = acRes.data.data ?? []
  if (fcRes.data.code === 0) financeCategories.value = fcRes.data.data ?? []
  deviceStatusOptions.value = await loadDict('device_status')
  riskLevelOptions.value = await loadDict('risk_level')
}

function buildParams(overrides?: { page?: number; size?: number }) {
  const params: Record<string, string | number | boolean> = {
    page: overrides?.page ?? page.value,
    size: overrides?.size ?? size.value
  }
  const supplier = csv(filters.supplierId)
  const campus = csv(filters.campusId)
  const dept = csv(filters.deptId)
  const ac = csv(filters.assetCategoryId)
  const fc = csv(filters.financeCategoryId)
  const st = csv(filters.deviceStatus)
  if (supplier) params.supplierId = supplier
  if (campus) params.campusId = campus
  if (dept) params.deptId = dept
  if (ac) params.assetCategoryId = ac
  if (fc) params.financeCategoryId = fc
  if (st) params.deviceStatus = st
  if (filters.enableDateFrom) params.enable_dateFrom = filters.enableDateFrom
  if (filters.enableDateTo) params.enable_dateTo = filters.enableDateTo
  if (filters.riskLevel) params.riskLevel = filters.riskLevel
  if (filters.flagFilter === 'metrology') params.isMetrology = true
  if (filters.flagFilter === 'maintain') params.isMaintainDevice = true
  if (filters.flagFilter === 'inspection') params.isInspectionDevice = true
  if (filters.flagFilter === 'life') params.isLifeSupport = true
  if (filters.flagFilter === 'emergency') params.isEmergency = true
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
  keyword.value = ''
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
  { key: 'model', label: '型号' },
  { key: 'unit_name', label: '单位' },
  { key: 'enable_date', label: '启用日期' },
  { key: 'manufacturer_name', label: '生产厂家' },
  { key: 'supplier_name', label: '供应商' },
  { key: 'registration_no', label: '注册证号' },
  { key: 'dept_name', label: '使用科室' },
  { key: 'campus_name', label: '院区' },
  { key: 'category_name', label: '68码分类' },
  { key: 'asset_category_name', label: '资产分类' },
  { key: 'device_status', label: '状态' },
  { key: 'original_value', label: '原值' }
]

const DEPT_EXPORT_COLUMNS: { key: string; label: string }[] = [
  { key: 'dept_code', label: '科室编码' },
  { key: 'dept_name', label: '使用科室' },
  { key: 'device_count', label: '设备台数' },
  { key: 'total_assets', label: '总资产' }
]

function exportColumns() {
  return queryMode.value === 'dept' ? DEPT_EXPORT_COLUMNS : DETAIL_EXPORT_COLUMNS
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
    // 跨页已选但未在当前页：再拉全量后过滤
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
    ElMessage.warning(`查询结果共 ${totalN} 条，本次仅导出/打印前 5000 条`)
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
  a.download = queryMode.value === 'dept' ? 'asset_dept_summary_export.csv' : 'asset_query_export.csv'
  a.click()
  URL.revokeObjectURL(a.href)
}

async function onPrint() {
  const printRows = await resolveExportRows('打印')
  if (!printRows) return
  if (!printRows.length) {
    ElMessage.warning('暂无数据可打印')
    return
  }
  const cols = exportColumns()
  const thead = cols.map((c) => `<th>${c.label}</th>`).join('')
  const tbody = printRows
    .map((r) => `<tr>${cols.map((c) => `<td>${escapeHtml(cellText(r, c.key))}</td>`).join('')}</tr>`)
    .join('')
  const title = queryMode.value === 'dept' ? '资产综合查询 · 科室汇总' : '资产综合查询 · 资产明细'
  const html = `<!DOCTYPE html><html><head><meta charset="UTF-8" /><title>${title}</title>
<style>
  body{font-family:sans-serif;font-size:12px;margin:16px}
  h2{margin:0 0 12px}
  table{border-collapse:collapse;width:100%}
  th,td{border:1px solid #333;padding:4px 6px;text-align:left}
  th{background:#f5f5f5}
</style></head><body>
<h2>${title}</h2>
<table><thead><tr>${thead}</tr></thead><tbody>${tbody}</tbody></table>
</body></html>`
  const win = window.open('', '_blank')
  if (!win) {
    ElMessage.warning('无法打开打印窗口，请检查浏览器弹窗拦截')
    return
  }
  win.document.write(html)
  win.document.close()
  win.focus()
  win.print()
}

function escapeHtml(s: string) {
  return s
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

onMounted(async () => {
  await loadLookups()
  await load()
})
</script>

<style scoped>
/* 与资产登记等列表筛选同款：固定宽度横向排布，禁止一项占满一行 */
:deep(.filter-fields) {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 12px;
}

:deep(.filter-keyword) {
  width: 280px;
  flex: 0 0 auto;
}

.filter-item {
  width: 168px;
  flex: 0 0 auto;
}

.filter-item.filter-multi {
  width: 200px;
  min-width: 168px;
}

/* EP 默认 --el-date-editor-width:220px，须覆盖变量 + 固定宽 */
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

/* 模式切换：无外框容器；加高便于点击 */
.asset-query-mode-tabs :deep(.el-radio-button__inner) {
  height: 36px;
  padding: 0 18px;
  font-size: 14px;
  line-height: 34px;
}
</style>

<style>
/* 抽屉内容区给侧栏导航留高，避免裁切滚动条 */
.asset-query-detail-drawer .el-drawer__body {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding-top: 8px;
}
.asset-query-detail-drawer .device-ledger-form {
  flex: 1;
  min-height: 0;
}
</style>
