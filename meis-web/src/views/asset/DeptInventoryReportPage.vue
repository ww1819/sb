<template>
  <div class="inventory-report-page">
    <SystemPageCard
      title="设备盘点报表"
      :loading="loading"
      show-pager
      v-model:page="page"
      v-model:size="size"
      :total="filteredTotal"
    >
      <template #beforeFilter>
        <el-radio-group v-model="queryMode" class="asset-query-mode-tabs">
          <el-radio-button value="detail">盘点明细查询</el-radio-button>
          <el-radio-button value="summary">盘点汇总查询</el-radio-button>
        </el-radio-group>
      </template>

      <template #filterBar>
        <PageFilterBar hide-keyword @search="onSearch" @reset="onReset">
          <template #filters>
            <el-input-number
              v-model="filters.checkYear"
              :controls="false"
              placeholder="年度"
              class="year-input"
              @change="onSearch"
            />
            <div class="dept-filter">
              <RefSelect
                v-model="filters.deptId"
                link-table="department"
                placeholder="科室"
                @update:model-value="onSearch"
              />
            </div>
            <el-select
              v-model="filters.checkType"
              clearable
              placeholder="盘点类型"
              style="width: 140px"
              @change="onSearch"
            >
              <el-option v-for="o in checkTypeOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-select
              v-model="filters.status"
              clearable
              placeholder="状态"
              style="width: 120px"
              @change="onSearch"
            >
              <el-option label="计划中" value="planning" />
              <el-option label="盘点中" value="in_progress" />
              <el-option label="已完成" value="completed" />
            </el-select>
          </template>
        </PageFilterBar>
      </template>

      <template #tableBarActions>
        <el-button type="primary" :icon="Download" @click="exportCsv">导出</el-button>
      </template>

      <el-table
        v-show="queryMode === 'detail'"
        ref="detailTableRef"
        :data="pagedRows"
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
          header-align="center"
          class-name="col-selection"
        />
        <el-table-column
          type="index"
          label="序号"
          width="64"
          align="center"
          header-align="center"
          class-name="col-row-index"
          label-class-name="col-row-index"
          :index="indexMethod"
        />
        <el-table-column prop="check_no" label="盘点单号" min-width="120" show-overflow-tooltip header-align="center" />
        <el-table-column prop="check_name" label="盘点名称" min-width="140" show-overflow-tooltip header-align="center" />
        <el-table-column prop="check_year" label="年度" width="80" align="center" header-align="center" />
        <el-table-column prop="check_type" label="类型" width="100" align="center" header-align="center">
          <template #default="{ row }">{{ typeLabel(row.check_type) }}</template>
        </el-table-column>
        <el-table-column prop="dept_name" label="科室" min-width="120" show-overflow-tooltip header-align="center" />
        <el-table-column prop="total_count" label="应盘" width="80" align="center" header-align="center" />
        <el-table-column prop="checked_count" label="已盘" width="80" align="center" header-align="center" />
        <el-table-column prop="matched_count" label="相符" width="80" align="center" header-align="center" />
        <el-table-column prop="mismatch_count" label="不符" width="80" align="center" header-align="center" />
        <el-table-column prop="missing_count" label="盘亏" width="80" align="center" header-align="center" />
        <el-table-column prop="status" label="状态" width="100" align="center" header-align="center">
          <template #default="{ row }">{{ statusLabel(row.status) }}</template>
        </el-table-column>
        <el-table-column prop="audit_status" label="审核" width="90" align="center" header-align="center">
          <template #default="{ row }">{{ auditLabel(row.audit_status) }}</template>
        </el-table-column>
        <el-table-column prop="actual_end_at" label="完成时间" min-width="160" header-align="center" />
        <template #empty>
          <PageEmpty description="暂无盘点明细数据" />
        </template>
      </el-table>

      <el-table
        v-show="queryMode === 'summary'"
        ref="summaryTableRef"
        :data="pagedRows"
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
          header-align="center"
          class-name="col-selection"
        />
        <el-table-column
          type="index"
          label="序号"
          width="64"
          align="center"
          header-align="center"
          class-name="col-row-index"
          label-class-name="col-row-index"
          :index="indexMethod"
        />
        <el-table-column prop="dept_code" label="科室编码" width="110" align="center" header-align="center" />
        <el-table-column prop="dept_name" label="科室" min-width="160" show-overflow-tooltip header-align="center" />
        <el-table-column prop="check_count" label="盘点单数" width="100" align="center" header-align="center" />
        <el-table-column prop="total_count" label="应盘合计" width="100" align="center" header-align="center" />
        <el-table-column prop="checked_count" label="已盘合计" width="100" align="center" header-align="center" />
        <el-table-column prop="matched_count" label="相符合计" width="100" align="center" header-align="center" />
        <el-table-column prop="mismatch_count" label="不符合计" width="100" align="center" header-align="center" />
        <el-table-column prop="missing_count" label="盘亏合计" width="100" align="center" header-align="center" />
        <template #empty>
          <PageEmpty description="暂无盘点汇总数据" />
        </template>
      </el-table>
    </SystemPageCard>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { Download } from '@element-plus/icons-vue'
import type { TableInstance } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import RefSelect from '@/components/form/RefSelect.vue'
import { useDict } from '@/composables/useDict'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'

type QueryMode = 'detail' | 'summary'

type FilterState = {
  checkYear: number | undefined
  deptId: string | undefined
  checkType: string | undefined
  status: string | undefined
}

type ModeCache = {
  filters: FilterState
  page: number
  size: number
  rows: Record<string, unknown>[]
  loaded: boolean
}

const { loadDict } = useDict()
const tableHeight = useSystemTableHeight()
const loading = ref(false)
const queryMode = ref<QueryMode>('detail')
const page = ref(1)
const size = ref(10)
const rows = ref<Record<string, unknown>[]>([])
const checkTypeOptions = ref<{ value: string; label: string }[]>([])
const detailTableRef = ref<TableInstance>()
const summaryTableRef = ref<TableInstance>()

const filters = reactive<FilterState>({
  checkYear: new Date().getFullYear(),
  deptId: undefined,
  checkType: 'dept',
  status: undefined
})

function emptyFilters(): FilterState {
  return {
    checkYear: new Date().getFullYear(),
    deptId: undefined,
    checkType: 'dept',
    status: undefined
  }
}

const modeCaches: Record<QueryMode, ModeCache> = {
  detail: { filters: emptyFilters(), page: 1, size: 10, rows: [], loaded: false },
  summary: { filters: emptyFilters(), page: 1, size: 10, rows: [], loaded: false }
}

const statusMap: Record<string, string> = {
  planning: '计划中',
  in_progress: '盘点中',
  completed: '已完成'
}
const auditMap: Record<string, string> = {
  pending: '待审核',
  approved: '已审核',
  rejected: '已驳回'
}

const filteredTotal = computed(() => rows.value.length)
const pagedRows = computed(() => {
  const start = (page.value - 1) * size.value
  return rows.value.slice(start, start + size.value)
})

function indexMethod(index: number) {
  return (page.value - 1) * size.value + index + 1
}

function typeLabel(v: unknown) {
  const hit = checkTypeOptions.value.find((o) => o.value === String(v ?? ''))
  return hit?.label ?? (v == null || v === '' ? '-' : String(v))
}
function statusLabel(v: unknown) {
  return statusMap[String(v ?? '')] ?? (v == null ? '-' : String(v))
}
function auditLabel(v: unknown) {
  return auditMap[String(v ?? '')] ?? (v == null ? '-' : String(v))
}

function listUrl() {
  return queryMode.value === 'summary'
    ? '/asset/inventory/report/dept-summary'
    : '/asset/inventory/report'
}

function buildParams() {
  return {
    checkYear: filters.checkYear,
    deptId: filters.deptId || undefined,
    checkType: filters.checkType || undefined,
    status: filters.status || undefined
  }
}

function snapshotMode(mode: QueryMode) {
  const cache = modeCaches[mode]
  cache.filters = { ...filters }
  cache.page = page.value
  cache.size = size.value
  cache.rows = [...rows.value]
  cache.loaded = true
}

async function restoreMode(mode: QueryMode) {
  const cache = modeCaches[mode]
  Object.assign(filters, cache.filters)
  page.value = cache.page
  size.value = cache.size
  rows.value = [...cache.rows]
  await nextTick()
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get(listUrl(), { params: buildParams() })
    if (data.code === 0) {
      rows.value = (data.data ?? []) as Record<string, unknown>[]
      modeCaches[queryMode.value].loaded = true
      snapshotMode(queryMode.value)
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
  page.value = 1
  load()
}

function onSelectionChange(_rows: Record<string, unknown>[]) {
  // 预留跨页勾选；当前导出按全部查询结果
}

function exportCsv() {
  if (queryMode.value === 'summary') {
    const headers = [
      '科室编码',
      '科室',
      '盘点单数',
      '应盘合计',
      '已盘合计',
      '相符合计',
      '不符合计',
      '盘亏合计'
    ]
    const lines = [headers.join(',')]
    for (const r of rows.value) {
      lines.push(
        [
          r.dept_code,
          r.dept_name,
          r.check_count,
          r.total_count,
          r.checked_count,
          r.matched_count,
          r.mismatch_count,
          r.missing_count
        ]
          .map((v) => `"${String(v ?? '').replace(/"/g, '""')}"`)
          .join(',')
      )
    }
    downloadBlob(lines, `盘点汇总_${filters.checkYear ?? 'all'}.csv`)
    return
  }
  const headers = [
    '盘点单号',
    '盘点名称',
    '年度',
    '类型',
    '科室',
    '应盘',
    '已盘',
    '相符',
    '不符',
    '盘亏',
    '状态',
    '审核'
  ]
  const lines = [headers.join(',')]
  for (const r of rows.value) {
    lines.push(
      [
        r.check_no,
        r.check_name,
        r.check_year,
        typeLabel(r.check_type),
        r.dept_name,
        r.total_count,
        r.checked_count,
        r.matched_count,
        r.mismatch_count,
        r.missing_count,
        statusLabel(r.status),
        auditLabel(r.audit_status)
      ]
        .map((v) => `"${String(v ?? '').replace(/"/g, '""')}"`)
        .join(',')
    )
  }
  downloadBlob(lines, `盘点明细_${filters.checkYear ?? 'all'}.csv`)
}

function downloadBlob(lines: string[], filename: string) {
  const blob = new Blob(['\uFEFF' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = filename
  a.click()
  URL.revokeObjectURL(a.href)
}

watch(queryMode, async (next, prev) => {
  if (!prev || prev === next) return
  snapshotMode(prev)
  if (modeCaches[next].loaded) await restoreMode(next)
  else {
    Object.assign(filters, emptyFilters())
    page.value = 1
    await load()
  }
})

onMounted(async () => {
  checkTypeOptions.value = (await loadDict('check_type')) ?? []
  await load()
})
</script>

<style scoped>
.inventory-report-page {
  height: 100%;
  min-height: 0;
}
.year-input {
  width: 110px;
}
.dept-filter {
  width: 200px;
  flex: 0 0 200px;
}
.asset-query-mode-tabs :deep(.el-radio-button__inner) {
  height: 36px;
  padding: 0 18px;
  font-size: 14px;
  line-height: 34px;
}
</style>
