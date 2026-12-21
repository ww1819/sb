<template>
  <div class="scrap-query-page">
    <!-- 明细：沿用工作流查看/变更记录/处置归档 -->
    <div v-show="queryMode === 'detail'" class="scrap-query-pane">
      <WorkflowCrudPage
        :config="config"
        save-url="/asset/scrap"
        business-type="device_scrap"
        hide-add
        force-view-mode
        :approval-on-view="false"
        :can-edit="() => false"
        :can-delete="() => false"
      >
        <template #beforeFilter>
          <el-radio-group v-model="queryMode" class="asset-query-mode-tabs">
            <el-radio-button value="detail">报废明细查询</el-radio-button>
            <el-radio-button value="summary">报废汇总查询</el-radio-button>
          </el-radio-group>
        </template>
        <template #extra-columns>
          <el-table-column label="处置归档" width="88" align="center" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="row.status === 'approved'"
                link
                type="warning"
                @click.stop="openDispose(row)"
              >
                处置归档
              </el-button>
            </template>
          </el-table-column>
        </template>
      </WorkflowCrudPage>
    </div>

    <!-- 汇总：按使用科室聚合 -->
    <SystemPageCard
      v-show="queryMode === 'summary'"
      title="报废查询"
      :loading="summaryLoading"
      show-pager
      v-model:page="summaryPage"
      v-model:size="summarySize"
      :total="summaryTotal"
      @page-change="loadSummary"
    >
      <template #beforeFilter>
        <el-radio-group v-model="queryMode" class="asset-query-mode-tabs">
          <el-radio-button value="detail">报废明细查询</el-radio-button>
          <el-radio-button value="summary">报废汇总查询</el-radio-button>
        </el-radio-group>
      </template>

      <template #filterBar>
        <PageFilterBar hide-keyword @search="onSummarySearch" @reset="onSummaryReset">
          <template #filters>
            <el-select
              v-model="summaryFilters.status"
              placeholder="状态"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              style="width: 200px"
              @change="onSummarySearch"
            >
              <el-option v-for="o in statusOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-select
              v-model="summaryFilters.scrapType"
              placeholder="报废类型"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              style="width: 200px"
              @change="onSummarySearch"
            >
              <el-option v-for="o in scrapTypeOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
          </template>
        </PageFilterBar>
      </template>

      <template #tableBarActions>
        <el-button type="primary" :icon="Download" @click="exportSummary">导出</el-button>
      </template>

      <el-table
        ref="summaryTableRef"
        :data="summaryRows"
        border
        stripe
        class="system-table"
        :height="tableHeight"
        row-key="id"
        @selection-change="onSummarySelectionChange"
      >
        <el-table-column
          type="selection"
          width="48"
          align="center"
          header-align="center"
          class-name="col-selection"
          reserve-selection
        />
        <el-table-column
          type="index"
          label="序号"
          width="72"
          align="center"
          header-align="center"
          class-name="col-row-index"
          label-class-name="col-row-index"
          :index="summaryIndexMethod"
        />
        <el-table-column prop="dept_code" label="科室编码" width="110" align="center" header-align="center" />
        <el-table-column prop="dept_name" label="申请科室" min-width="160" show-overflow-tooltip header-align="center" />
        <el-table-column prop="scrap_count" label="报废台数" width="110" align="center" header-align="center" />
        <el-table-column
          prop="total_original_value"
          label="金额合计"
          width="140"
          align="center"
          header-align="center"
        />
        <template #empty>
          <PageEmpty description="暂无报废汇总数据" />
        </template>
      </el-table>
    </SystemPageCard>

    <AppModal v-model="disposeVisible" title="报废处置归档" size="md">
      <el-form label-width="100px" size="small">
        <el-form-item label="处置方式" required>
          <el-select v-model="disposeForm.disposal_method" placeholder="请选择" style="width: 100%">
            <el-option v-for="o in disposalOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="处置去向">
          <el-input v-model="disposeForm.disposal_destination" placeholder="单位/渠道说明" />
        </el-form-item>
        <el-form-item label="证明附件URL">
          <el-input v-model="disposeForm.disposal_proof_url" placeholder="可选" />
        </el-form-item>
        <el-form-item label="处置日期">
          <el-date-picker
            v-model="disposeForm.disposal_date"
            type="date"
            value-format="YYYY-MM-DD"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="disposeVisible = false">取消</el-button>
        <el-button type="primary" @click="confirmDispose">确认归档</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import type { TableInstance } from 'element-plus'
import http from '@/api/http'
import WorkflowCrudPage from '@/components/WorkflowCrudPage.vue'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import AppModal from '@/components/AppModal.vue'
import { getPageConfig } from '@/config/pageRegistry'
import { useDict } from '@/composables/useDict'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import { useCrossPageSelection } from '@/composables/useCrossPageSelection'
import { promptListActionScope, assertScopeSelection } from '@/composables/useListActionScope'

type QueryMode = 'detail' | 'summary'

const config = computed(() => getPageConfig('/warehouse/scrap-query')!)
const { loadDict } = useDict()
const tableHeight = useSystemTableHeight()

const queryMode = ref<QueryMode>('detail')
const disposalOptions = ref<{ value: string; label: string }[]>([])
const statusOptions = ref<{ value: string; label: string }[]>([])
const scrapTypeOptions = ref<{ value: string; label: string }[]>([])
const disposeVisible = ref(false)
const disposeId = ref('')
const reloadFn = ref<(() => void) | undefined>()
const disposeForm = reactive({
  disposal_method: '',
  disposal_destination: '',
  disposal_proof_url: '',
  disposal_date: '' as string
})

const summaryLoading = ref(false)
const summaryRows = ref<Record<string, unknown>[]>([])
const summaryTotal = ref(0)
const summaryPage = ref(1)
const summarySize = ref(10)
const summaryTableRef = ref<TableInstance>()
const summaryFilters = reactive({
  status: [] as string[],
  scrapType: [] as string[]
})

type SummaryCache = {
  filters: { status: string[]; scrapType: string[] }
  page: number
  size: number
  rows: Record<string, unknown>[]
  total: number
  selectedIds: string[]
  loaded: boolean
}

const summaryCache: SummaryCache = {
  filters: { status: [], scrapType: [] },
  page: 1,
  size: 10,
  rows: [],
  total: 0,
  selectedIds: [],
  loaded: false
}

const {
  selectedCount: summarySelectedCount,
  syncFromTable: syncSummarySelection,
  selectedIds: summarySelectedIds,
  clearAll: clearSummarySelection,
  setSelectedIds: setSummarySelectedIds
} = useCrossPageSelection()

function openDispose(form: Record<string, unknown>, reload?: () => void) {
  disposeId.value = String(form.id)
  disposeForm.disposal_method = String(form.disposal_method ?? '')
  disposeForm.disposal_destination = String(form.disposal_destination ?? '')
  disposeForm.disposal_proof_url = String(form.disposal_proof_url ?? '')
  disposeForm.disposal_date = String(form.disposal_date ?? '').slice(0, 10)
  reloadFn.value = reload
  disposeVisible.value = true
}

async function confirmDispose() {
  if (!disposeForm.disposal_method) {
    ElMessage.warning('请选择处置方式')
    return
  }
  await http.post(`/asset/scrap/${disposeId.value}/dispose`, { ...disposeForm })
  ElMessage.success('已处置归档')
  disposeVisible.value = false
  reloadFn.value?.()
}

function summaryIndexMethod(index: number) {
  return (summaryPage.value - 1) * summarySize.value + index + 1
}

function onSummarySelectionChange(rows: Record<string, unknown>[]) {
  syncSummarySelection(rows)
}

function csv(ids: string[]) {
  return ids.filter(Boolean).join(',')
}

function buildSummaryParams() {
  const params: Record<string, string | number> = {
    page: summaryPage.value,
    size: summarySize.value
  }
  const st = csv(summaryFilters.status)
  const ty = csv(summaryFilters.scrapType)
  if (st) params.status = st
  if (ty) params.scrap_type = ty
  return params
}

function snapshotSummary() {
  summaryCache.filters = {
    status: [...summaryFilters.status],
    scrapType: [...summaryFilters.scrapType]
  }
  summaryCache.page = summaryPage.value
  summaryCache.size = summarySize.value
  summaryCache.rows = [...summaryRows.value]
  summaryCache.total = summaryTotal.value
  summaryCache.selectedIds = summarySelectedIds()
  summaryCache.loaded = true
}

async function restoreSummary() {
  summaryFilters.status = [...summaryCache.filters.status]
  summaryFilters.scrapType = [...summaryCache.filters.scrapType]
  summaryPage.value = summaryCache.page
  summarySize.value = summaryCache.size
  summaryRows.value = [...summaryCache.rows]
  summaryTotal.value = summaryCache.total
  clearSummarySelection(summaryTableRef.value)
  setSummarySelectedIds(summaryCache.selectedIds)
  await nextTick()
  // reserve-selection 由勾选缓存驱动
}

async function loadSummary() {
  summaryLoading.value = true
  try {
    const { data } = await http.get('/asset/scrap/dept-summary/page', { params: buildSummaryParams() })
    if (data.code === 0) {
      summaryRows.value = data.data?.records ?? []
      summaryTotal.value = data.data?.total ?? 0
      snapshotSummary()
    }
  } finally {
    summaryLoading.value = false
  }
}

function onSummarySearch() {
  summaryPage.value = 1
  clearSummarySelection(summaryTableRef.value)
  loadSummary()
}

function onSummaryReset() {
  summaryFilters.status = []
  summaryFilters.scrapType = []
  summaryPage.value = 1
  clearSummarySelection(summaryTableRef.value)
  loadSummary()
}

async function exportSummary() {
  const scope = await promptListActionScope(summarySelectedCount.value, '导出')
  if (!scope || !assertScopeSelection(scope, summarySelectedCount.value)) return
  try {
    let rows: Record<string, unknown>[] = []
    if (scope === 'selected') {
      const idSet = new Set(summarySelectedIds())
      rows = summaryRows.value.filter((r) => idSet.has(String(r.id)))
      // 跨页勾选：再拉一页全量后过滤
      if (summarySelectedCount.value > rows.length) {
        const { data } = await http.get('/asset/scrap/dept-summary/page', {
          params: { ...buildSummaryParams(), page: 1, size: 5000 }
        })
        const all = (data.data?.records ?? []) as Record<string, unknown>[]
        rows = all.filter((r) => idSet.has(String(r.id)))
      }
    } else {
      const { data } = await http.get('/asset/scrap/dept-summary/page', {
        params: { ...buildSummaryParams(), page: 1, size: 5000 }
      })
      rows = data.data?.records ?? []
    }
    const header = ['科室编码', '申请科室', '报废台数', '金额合计']
    const lines = [header.join(',')]
    for (const r of rows) {
      lines.push(
        [
          csvCell(r.dept_code),
          csvCell(r.dept_name),
          csvCell(r.scrap_count),
          csvCell(r.total_original_value)
        ].join(',')
      )
    }
    const blob = new Blob(['\ufeff' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = 'scrap_dept_summary_export.csv'
    a.click()
    URL.revokeObjectURL(url)
  } catch {
    ElMessage.error('导出失败')
  }
}

function csvCell(v: unknown) {
  const s = v == null ? '' : String(v)
  return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s
}

watch(queryMode, async (next, prev) => {
  if (!prev || prev === next) return
  if (prev === 'summary') snapshotSummary()
  if (next === 'summary') {
    if (summaryCache.loaded) await restoreSummary()
    else await loadSummary()
  }
})

onMounted(async () => {
  disposalOptions.value = (await loadDict('disposal_method')) ?? []
  statusOptions.value = (await loadDict('scrap_status')) ?? []
  scrapTypeOptions.value = (await loadDict('scrap_type')) ?? []
})
</script>

<style scoped>
.scrap-query-page {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.scrap-query-pane {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.asset-query-mode-tabs :deep(.el-radio-button__inner) {
  height: 36px;
  padding: 0 18px;
  font-size: 14px;
  line-height: 34px;
}
</style>
