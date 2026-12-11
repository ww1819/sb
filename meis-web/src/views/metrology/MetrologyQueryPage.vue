<template>
  <div class="metrology-query-page">
    <SystemPageCard
      title="计量记录查询"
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
          placeholder="设备名称 / 执行单号 / 证书编号"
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
              v-model="resultStatus"
              placeholder="检定结果"
              clearable
              class="filter-item"
              @change="onSearch"
            >
              <el-option label="合格" value="pass" />
              <el-option label="不合格" value="fail" />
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
        <el-table-column prop="execution_no" label="执行单号" min-width="130" show-overflow-tooltip header-align="center" />
        <el-table-column prop="device_code" label="设备编码" min-width="120" align="center" header-align="center" />
        <el-table-column prop="device_name" label="设备名称" min-width="160" show-overflow-tooltip header-align="center" />
        <el-table-column prop="org_name" label="检定机构" min-width="140" show-overflow-tooltip header-align="center" />
        <el-table-column prop="certificate_no" label="证书编号" min-width="120" show-overflow-tooltip header-align="center" />
        <el-table-column prop="cost" label="费用" width="90" align="center" header-align="center" />
        <el-table-column prop="overall_result" label="结果" width="90" align="center" header-align="center">
          <template #default="{ row }">{{ resultLabel(row.overall_result) }}</template>
        </el-table-column>
        <el-table-column prop="completed_at" label="完成时间" min-width="160" align="center" header-align="center" />
      </el-table>
    </SystemPageCard>

    <AppModal v-model="visible" title="计量记录详情" size="lg">
      <template v-if="detail">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="执行单号">{{ detail.execution_no }}</el-descriptions-item>
          <el-descriptions-item label="设备">{{ detail.device_code }} {{ detail.device_name }}</el-descriptions-item>
          <el-descriptions-item label="检定机构">{{ detail.org_name }}</el-descriptions-item>
          <el-descriptions-item label="证书编号">{{ detail.certificate_no }}</el-descriptions-item>
          <el-descriptions-item label="费用">{{ detail.cost }}</el-descriptions-item>
          <el-descriptions-item label="结果">{{ resultLabel(detail.overall_result) }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="results" border size="small" class="result-table">
          <el-table-column prop="item_name" label="检定项目" />
          <el-table-column prop="item_content" label="检定内容" show-overflow-tooltip />
          <el-table-column prop="result_status" label="结果" width="80" align="center">
            <template #default="{ row }">{{ resultLabel(row.result_status) }}</template>
          </el-table-column>
          <el-table-column prop="result_value" label="实测值" width="120" />
        </el-table>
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
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import { useCrossPageSelection } from '@/composables/useCrossPageSelection'
import { promptListActionScope, assertScopeSelection } from '@/composables/useListActionScope'

const tableHeight = useSystemTableHeight()
const tableRef = ref<TableInstance>()
const loading = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const size = ref(10)
const total = ref(0)
const keyword = ref('')
const deviceCode = ref('')
const resultStatus = ref('')
const visible = ref(false)
const detail = ref<Record<string, unknown> | null>(null)
const results = ref<Record<string, unknown>[]>([])

const { selectedCount, syncFromTable, selectedIds, clearAll } = useCrossPageSelection()

function indexMethod(index: number) {
  return (page.value - 1) * size.value + index + 1
}

function resultLabel(v: unknown) {
  const s = String(v ?? '')
  if (s === 'pass' || s === '合格') return '合格'
  if (s === 'fail' || s === '不合格') return '不合格'
  return s || '-'
}

function onSelectionChange(selection: Record<string, unknown>[]) {
  syncFromTable(selection)
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/metrology/query/page', {
      params: {
        page: page.value,
        size: size.value,
        keyword: keyword.value || undefined,
        deviceCode: deviceCode.value || undefined,
        resultStatus: resultStatus.value || undefined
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
  clearAll(tableRef.value)
  load()
}

function onReset() {
  keyword.value = ''
  deviceCode.value = ''
  resultStatus.value = ''
  onSearch()
}

async function openDetail(row: Record<string, unknown>) {
  const { data } = await http.get(`/metrology/query/${row.id}`)
  detail.value = data.data ?? row
  results.value = (data.data?.results as Record<string, unknown>[]) ?? []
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
    let exportRows: Record<string, unknown>[] = []
    if (scope === 'selected') {
      const idSet = new Set(selectedIds())
      const { data } = await http.get('/metrology/query/page', {
        params: {
          page: 1,
          size: 5000,
          keyword: keyword.value || undefined,
          deviceCode: deviceCode.value || undefined,
          resultStatus: resultStatus.value || undefined
        }
      })
      const all = (data.data?.records ?? []) as Record<string, unknown>[]
      exportRows = all.filter((r) => idSet.has(String(r.id)))
    } else {
      const { data } = await http.get('/metrology/query/page', {
        params: {
          page: 1,
          size: 5000,
          keyword: keyword.value || undefined,
          deviceCode: deviceCode.value || undefined,
          resultStatus: resultStatus.value || undefined
        }
      })
      exportRows = data.data?.records ?? []
    }
    if (!exportRows.length) {
      ElMessage.warning('暂无数据可导出')
      return
    }
    const header = ['执行单号', '设备编码', '设备名称', '检定机构', '证书编号', '费用', '结果', '完成时间']
    const lines = [header.join(',')]
    for (const r of exportRows) {
      lines.push(
        [
          csvCell(r.execution_no),
          csvCell(r.device_code),
          csvCell(r.device_name),
          csvCell(r.org_name),
          csvCell(r.certificate_no),
          csvCell(r.cost),
          csvCell(resultLabel(r.overall_result)),
          csvCell(r.completed_at)
        ].join(',')
      )
    }
    const blob = new Blob(['\ufeff' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = 'metrology_query_export.csv'
    a.click()
    URL.revokeObjectURL(url)
  } catch {
    ElMessage.error('导出失败')
  }
}

onMounted(load)
</script>

<style scoped>
.metrology-query-page {
  height: 100%;
  min-height: 0;
}
.result-table {
  margin-top: 16px;
}
.filter-item {
  width: 160px;
}
</style>
