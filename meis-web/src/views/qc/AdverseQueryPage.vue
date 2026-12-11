<template>
  <div class="adverse-query-page">
    <SystemPageCard
      title="不良事件查询"
      :loading="loading"
      show-pager
      v-model:page="page"
      v-model:size="size"
      :total="total"
      @page-change="load"
    >
      <template #filterBar>
        <PageFilterBar
          v-model:keyword="keyword"
          placeholder="事件编号 / 设备名称 / 设备编码"
          @search="onSearch"
          @reset="onReset"
        >
          <template #filters>
            <el-input
              v-model="deviceCode"
              placeholder="设备编码"
              clearable
              class="filter-item"
              @clear="onSearch"
              @keyup.enter="onSearch"
            />
            <el-select
              v-model="status"
              placeholder="处理状态"
              clearable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in statusOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-select
              v-model="severityLevel"
              placeholder="严重等级"
              clearable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in severityOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-select
              v-model="eventType"
              placeholder="事件类型"
              clearable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in eventTypeOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
          </template>
        </PageFilterBar>
      </template>

      <template #tableBarActions>
        <el-button type="primary" :icon="Download" @click="exportCsv">导出</el-button>
      </template>

      <el-table
        ref="tableRef"
        v-loading="loading"
        :data="rows"
        border
        stripe
        class="system-table"
        row-key="id"
        :height="tableHeight"
        @row-dblclick="openDetail"
        @selection-change="onSelectionChange"
      >
        <el-table-column
          type="selection"
          width="48"
          fixed="left"
          align="center"
          header-align="center"
          class-name="col-selection"
          label-class-name="col-selection"
          reserve-selection
        />
        <el-table-column
          type="index"
          label="序号"
          width="64"
          fixed="left"
          align="center"
          header-align="center"
          class-name="col-row-index"
          label-class-name="col-row-index"
          :index="indexMethod"
        />
        <el-table-column prop="event_no" label="事件编号" min-width="140" show-overflow-tooltip header-align="center" />
        <el-table-column prop="device_code" label="设备编码" min-width="120" align="center" header-align="center" />
        <el-table-column prop="device_name" label="设备名称" min-width="160" show-overflow-tooltip header-align="center" />
        <el-table-column prop="dept_name" label="科室" min-width="120" show-overflow-tooltip header-align="center" />
        <el-table-column prop="event_type" label="事件类型" width="110" align="center" header-align="center">
          <template #default="{ row }">{{ dictLabel('adverse_event_type', row.event_type) }}</template>
        </el-table-column>
        <el-table-column prop="severity_level" label="严重等级" width="100" align="center" header-align="center">
          <template #default="{ row }">{{ dictLabel('adverse_severity', row.severity_level) }}</template>
        </el-table-column>
        <el-table-column prop="status" label="处理状态" width="100" align="center" header-align="center">
          <template #default="{ row }">{{ dictLabel('adverse_status', row.status) }}</template>
        </el-table-column>
        <el-table-column prop="reporter_name" label="上报人" width="100" align="center" header-align="center" />
        <el-table-column prop="report_time" label="上报时间" min-width="160" align="center" header-align="center" />
      </el-table>
    </SystemPageCard>

    <AppModal v-model="visible" title="不良事件详情" size="xl">
      <template v-if="event">
        <GroupedFormFields :table="'adverse_event'" :model="event" :fields="readonlyFields" />
      </template>
      <template #footer>
        <el-button @click="visible = false">关闭</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import type { TableInstance } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import AppModal from '@/components/AppModal.vue'
import GroupedFormFields from '@/components/form/GroupedFormFields.vue'
import { getSchema } from '@/config/pageSchemas'
import { useDict } from '@/composables/useDict'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import { useCrossPageSelection } from '@/composables/useCrossPageSelection'
import { promptListActionScope, assertScopeSelection } from '@/composables/useListActionScope'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const { loadDict } = useDict()
const tableHeight = useSystemTableHeight()
const tableRef = ref<TableInstance>()
const loading = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const size = ref(10)
const total = ref(0)
const keyword = ref('')
const deviceCode = ref('')
const status = ref<string[]>([])
const severityLevel = ref<string[]>([])
const eventType = ref<string[]>([])
const visible = ref(false)
const event = ref<Record<string, unknown> | null>(null)
const statusOptions = ref<{ value: string; label: string }[]>([])
const severityOptions = ref<{ value: string; label: string }[]>([])
const eventTypeOptions = ref<{ value: string; label: string }[]>([])
const readonlyFields = getSchema('adverse_event').map((f) => ({ ...f, readonly: true }))

const { selectedCount, syncFromTable, selectedIds, clearAll } = useCrossPageSelection()

function indexMethod(index: number) {
  return (page.value - 1) * size.value + index + 1
}

function dictLabel(dictType: string, value: unknown) {
  return resolveCodedLabel({ dictType, value }) || (value == null || value === '' ? '-' : String(value))
}

function csvJoin(arr: string[]) {
  return arr.filter(Boolean).join(',')
}

function onSelectionChange(selection: Record<string, unknown>[]) {
  syncFromTable(selection)
}

function buildParams(overrides?: { page?: number; size?: number }) {
  const params: Record<string, string | number> = {
    page: overrides?.page ?? page.value,
    size: overrides?.size ?? size.value
  }
  if (keyword.value.trim()) params.keyword = keyword.value.trim()
  if (deviceCode.value.trim()) params.deviceCode = deviceCode.value.trim()
  const st = csvJoin(status.value)
  const sev = csvJoin(severityLevel.value)
  const typ = csvJoin(eventType.value)
  if (st) params.status = st
  if (sev) params.severityLevel = sev
  if (typ) params.eventType = typ
  return params
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/qc/adverse/page', { params: buildParams() })
    rows.value = data.data?.records ?? []
    total.value = data.data?.total ?? 0
  } finally {
    loading.value = false
  }
}

function onSearch() {
  page.value = 1
  clearAll(tableRef.value)
  load()
}

function onReset() {
  keyword.value = ''
  deviceCode.value = ''
  status.value = []
  severityLevel.value = []
  eventType.value = []
  onSearch()
}

async function openDetail(row: Record<string, unknown>) {
  const { data } = await http.get(`/qc/adverse/${row.id}`)
  event.value = data.data ?? row
  visible.value = true
}

function csvCell(v: unknown) {
  const s = v == null ? '' : String(v)
  return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s
}

async function exportCsv() {
  const scope = await promptListActionScope(selectedCount.value, '导出')
  if (!scope || !assertScopeSelection(scope, selectedCount.value)) return
  try {
    const { data } = await http.get('/qc/adverse/page', { params: buildParams({ page: 1, size: 5000 }) })
    let exportRows = (data.data?.records ?? []) as Record<string, unknown>[]
    if (scope === 'selected') {
      const idSet = new Set(selectedIds())
      exportRows = exportRows.filter((r) => idSet.has(String(r.id)))
    }
    if (!exportRows.length) {
      ElMessage.warning('暂无数据可导出')
      return
    }
    const header = [
      '事件编号',
      '设备编码',
      '设备名称',
      '科室',
      '事件类型',
      '严重等级',
      '处理状态',
      '上报人',
      '上报时间'
    ]
    const lines = [header.join(',')]
    for (const r of exportRows) {
      lines.push(
        [
          csvCell(r.event_no),
          csvCell(r.device_code),
          csvCell(r.device_name),
          csvCell(r.dept_name),
          csvCell(dictLabel('adverse_event_type', r.event_type)),
          csvCell(dictLabel('adverse_severity', r.severity_level)),
          csvCell(dictLabel('adverse_status', r.status)),
          csvCell(r.reporter_name),
          csvCell(r.report_time)
        ].join(',')
      )
    }
    const blob = new Blob(['\ufeff' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = 'adverse_query_export.csv'
    a.click()
    URL.revokeObjectURL(url)
  } catch {
    ElMessage.error('导出失败')
  }
}

onMounted(async () => {
  statusOptions.value = (await loadDict('adverse_status')) ?? []
  severityOptions.value = (await loadDict('adverse_severity')) ?? []
  eventTypeOptions.value = (await loadDict('adverse_event_type')) ?? []
  await load()
})
</script>

<style scoped>
.adverse-query-page {
  height: 100%;
  min-height: 0;
}
.filter-item {
  width: 160px;
}
.filter-multi {
  width: 180px;
}
</style>
