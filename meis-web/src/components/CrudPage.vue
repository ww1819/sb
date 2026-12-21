<template>
  <SystemPageCard
    :title="config.title"
    :loading="loading"
    show-pager
    v-model:page="page"
    v-model:size="size"
    :total="total"
    @page-change="load"
  >
    <template v-if="valueSummary" #footerSummary>
      <span class="value-summary-item"
        >总数量: <em class="value-summary-num">{{ valueSummary.totalCount }}</em>，</span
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
    <template v-if="$slots.beforeFilter" #beforeFilter>
      <slot name="beforeFilter" />
    </template>
    <template #filterBar>
      <PageFilterBar
        v-model:keyword="keyword"
        placeholder="关键词搜索"
        :hide-keyword="hideKeywordSearch"
        :show-search-buttons="showFilterSearchButtons"
        @search="onSearch"
        @reset="onReset"
      >
        <template v-if="ownRowFilters.length" #ownRow>
          <template v-for="f in ownRowFilters" :key="f.key">
            <span
              v-if="f.type === 'date' || f.type === 'datetime'"
              class="filter-own-label"
            >{{ f.label }}:</span>
            <CrudListFilterField
              :filter="ownRowField(f)"
              v-model="filterValues[f.key]"
              :options="filterOptions[f.key] ?? []"
              @change="onSearch"
            />
          </template>
        </template>
        <template v-if="moreSearchFields.length && selectedMoreSearchKeys.length" #moreFields>
          <MoreSearchPanel
            mode="fields"
            :fields="moreSearchFields"
            v-model="moreSearchValues"
            v-model:labels="moreSearchLabels"
            v-model:selected="selectedMoreSearchKeys"
            @search="onSearch"
          />
        </template>
        <template v-if="prependFilters.length" #prepend>
          <CrudListFilterField
            v-for="f in prependFilters"
            :key="f.key"
            :filter="f"
            v-model="filterValues[f.key]"
            :options="filterOptions[f.key] ?? []"
            :start-placeholder="rangeStartPlaceholder(f)"
            :end-placeholder="rangeEndPlaceholder(f)"
            @change="onSearch"
          />
        </template>
        <template v-if="normalFilters.length" #filters>
          <CrudListFilterField
            v-for="f in normalFilters"
            :key="f.key"
            :filter="f"
            v-model="filterValues[f.key]"
            :options="filterOptions[f.key] ?? []"
            :start-placeholder="rangeStartPlaceholder(f)"
            :end-placeholder="rangeEndPlaceholder(f)"
            @change="onSearch"
          />
        </template>
        <template v-if="!useActionsRowToolbar" #trailing>
          <slot name="toolbar-extra" />
        </template>
        <template v-if="showActionsFilterRow" #actions>
          <template v-if="useActionsRowToolbar">
            <CrudListFilterField
              v-for="f in actionBarFilters"
              :key="f.key"
              :filter="f"
              v-model="filterValues[f.key]"
              :options="filterOptions[f.key] ?? []"
              :start-placeholder="rangeStartPlaceholder(f)"
              :end-placeholder="rangeEndPlaceholder(f)"
              @change="onSearch"
            />
            <slot name="toolbar-after-add" />
            <slot name="toolbar-extra" />
            <slot name="actions-after" />
          </template>
          <template v-else>
            <CrudListFilterField
              v-for="f in actionBarFilters"
              :key="f.key"
              :filter="f"
              v-model="filterValues[f.key]"
              :options="filterOptions[f.key] ?? []"
              :start-placeholder="rangeStartPlaceholder(f)"
              :end-placeholder="rangeEndPlaceholder(f)"
              @change="onSearch"
            />
            <el-button
              v-if="!showFilterSearchButtons"
              type="primary"
              :icon="Search"
              @click="onSearch"
            >
              查询
            </el-button>
            <el-button v-if="!showFilterSearchButtons" :icon="RefreshLeft" @click="onReset">
              重置
            </el-button>
            <slot name="toolbar-after-add" />
            <slot name="actions-after" />
          </template>
        </template>
      </PageFilterBar>
    </template>

    <!-- 中置操作条：新增 →…→ 导出 → 打印等 → 更多检索 -->
    <template #tableBarActions>
      <el-button
        v-if="!addHidden"
        v-permission="'add'"
        type="primary"
        :icon="Plus"
        @click="onAdd"
      >
        新增
      </el-button>
      <slot name="table-bar-after-add" />
      <el-button
        v-if="showPinyinCode"
        type="warning"
        :icon="MagicStick"
        @click="openPinyinDialog"
      >
        生成简码
      </el-button>
      <slot name="table-bar-after-pinyin" />
      <el-button type="primary" :icon="Download" @click="exportCsv">导出</el-button>
      <el-button v-if="showImport" @click="importVisible = true">导入</el-button>
      <slot name="table-bar-actions" />
      <MoreSearchPanel
        v-if="moreSearchFields.length"
        mode="picker"
        class="meis-mid-more-search"
        :fields="moreSearchFields"
        v-model="moreSearchValues"
        v-model:labels="moreSearchLabels"
        v-model:selected="selectedMoreSearchKeys"
        @search="onSearch"
      />
    </template>

    <el-table
      ref="tableRef"
      v-loading="loading"
      :data="rows"
      row-key="id"
      border
      stripe
      class="system-table"
      :height="tableHeight"
      :row-class-name="tableRowClassName"
      @row-dblclick="onRowDblClick"
      @selection-change="onSelectionChange"
    >
      <el-table-column
        v-if="hasSelectionColumn"
        type="selection"
        width="48"
        align="center"
        header-align="center"
        fixed="left"
        reserve-selection
        class-name="col-selection"
      />
      <el-table-column
        v-if="showRowIndex"
        label="序号"
        width="72"
        min-width="72"
        :fixed="rowIndexFixed ? 'left' : undefined"
        align="center"
        header-align="center"
        class-name="col-row-index"
        label-class-name="col-row-index"
      >
        <template #default="{ $index }">{{ rowSerial($index) }}</template>
      </el-table-column>
      <el-table-column
        v-for="f in listFields"
        :key="f.prop"
        :prop="f.prop"
        :label="f.label"
        header-align="center"
        :align="f.wrap ? 'left' : f.align ?? columnAlign(f.prop, f.type)"
        :min-width="dateTimeColWidth(f)"
        :width="dateTimeFixedWidth(f)"
        :fixed="f.fixed"
        :class-name="listColClass(f)"
        :label-class-name="listColClass(f)"
        :show-overflow-tooltip="!f.wrap && !isDateTimeField(f)"
      >
        <template v-if="isSortable(f.prop)" #header>
          <TableColumnSortHeader
            :label="f.label"
            :field="f.prop"
            :sort-field="sortField"
            :sort-order="sortOrder"
            @sort="(field, order) => setSort(field, order)"
          />
        </template>
        <template #default="{ row }">
          <TableFileCell
            v-if="f.type === 'file'"
            :value="row[f.prop]"
            :prop="f.prop"
            :row-id="row.id != null ? String(row.id) : ''"
            :save-base="config.saveUrl"
            @updated="(url) => onFileFieldUpdated(row, f.prop, url)"
          />
          <el-button
            v-else-if="isCodeViewLink(f.prop) && viewEnabled && canViewRow(row)"
            link
            type="primary"
            class="code-view-link"
            @click="onView(row)"
          >
            {{ displayCode(row, f.prop) }}
          </el-button>
          <TableCellValue
            v-else
            :field="f"
            :value="row[f.prop]"
            :label-hint="linkNameHint(f, row)"
          />
        </template>
      </el-table-column>
      <slot name="extra-columns" />
      <el-table-column
        v-if="!hideOperationColumn"
        label="操作"
        header-align="center"
        align="center"
        :width="operationWidth"
        fixed="right"
        class-name="col-operations"
      >
        <template #default="{ row }">
          <div class="table-actions">
            <slot name="row-actions-before" :row="row" />
            <el-button
              v-if="viewEnabled && canViewRow(row)"
              link
              type="primary"
              @click="onView(row)"
            >
              查看
            </el-button>
            <el-button
              v-if="canEditRow(row)"
              link
              type="primary"
              @click="onEdit(row)"
            >
              修改
            </el-button>
            <el-button
              v-else-if="detailMode && !viewEnabled"
              link
              type="primary"
              @click="onView(row)"
            >
              查看
            </el-button>
            <el-button v-if="canDeleteRow(row)" link type="danger" @click="remove(row)">删除</el-button>
            <el-button
              v-if="changeLogEnabled && row?.id"
              link
              type="primary"
              @click="openChangeLogForRow(row)"
            >
              变更记录
            </el-button>
            <slot name="row-actions" :row="row" />
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <PageEmpty description="暂无数据" />
      </template>
    </el-table>

    <FormDrawer
      v-if="!detailMode"
      v-model="formVisible"
      :title="formTitle"
      :size="config.formDrawerSize || 'lg'"
      :placement="formPlacement"
      :show-save="formMode !== 'view'"
      @save="save"
    >
      <template #header-actions>
        <slot name="form-header-actions" :form="form" :mode="formMode" />
      </template>
      <template v-if="formMode === 'view' && form.id && changeLogEnabled" #footer-before>
        <el-button @click="openChangeLog">变更记录</el-button>
      </template>
      <slot name="form" :form="form" :fields="formFields" :mode="formMode">
        <el-form label-width="120px" :disabled="formMode === 'view'">
          <GroupedFormFields
            :table="config.table"
            :model="form"
            :fields="formFields"
            :group-columns="config.formGroupColumns"
          />
        </el-form>
      </slot>
    </FormDrawer>

    <EntityChangeHistoryDrawer
      v-model="changeLogVisible"
      :entity-type="config.table"
      :entity-id="changeLogEntityId"
    />

    <ImportDialog
      v-if="showImport"
      v-model="importVisible"
      :title="`${config.title}导入`"
      :import-url="importUrl"
      :template-url="importTemplateUrl"
      :template-filename="`${config.table}_import_template.xlsx`"
      @success="onImportSuccess"
    />
  </SystemPageCard>
</template>

<script setup lang="ts">
import { computed, nextTick, onActivated, onMounted, provide, reactive, ref, useSlots, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Download, MagicStick, Plus, RefreshLeft, Search } from '@element-plus/icons-vue'
import http from '@/api/http'
import { downloadApiFile } from '@/utils/fileDownload'
import CrudListFilterField from './CrudListFilterField.vue'
import FormDrawer from './FormDrawer.vue'
import FieldRenderer from './FieldRenderer.vue'
import SystemPageCard from './system/SystemPageCard.vue'
import PageFilterBar from './system/PageFilterBar.vue'
import MoreSearchPanel from './system/MoreSearchPanel.vue'
import TableCellValue from './table/TableCellValue.vue'
import TableFileCell from './table/TableFileCell.vue'
import TableColumnSortHeader from './table/TableColumnSortHeader.vue'
import PageEmpty from './table/PageEmpty.vue'
import type { PageConfig } from '@/config/pageRegistry'
import { getListFields, getSchema, collectLinkTables } from '@/config/pageSchemas'
import { withPinnedListAuditFields } from '@/config/businessSchemas'
import GroupedFormFields from './form/GroupedFormFields.vue'
import ImportDialog from './ImportDialog.vue'
import EntityChangeHistoryDrawer from './EntityChangeHistoryDrawer.vue'
import { columnAlign } from '@/utils/tableCell'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import { useDict } from '@/composables/useDict'
import { useCrossPageSelection } from '@/composables/useCrossPageSelection'
import { promptListActionScope, assertScopeSelection } from '@/composables/useListActionScope'
import { applyHistoryRecordMode } from '@/utils/recordMode'
import { executePinyinGenerate, promptPinyinScope } from '@/composables/usePinyinGenerate'
import { preloadRefLabelMaps } from '@/composables/useRefLabelMap'

const props = defineProps<{
  config: PageConfig
  detailMode?: boolean
  hideAdd?: boolean
  deleteUrl?: string
  /** 启用「查看」操作（查看 → 修改 → 删除 → 变更记录） */
  enableView?: boolean
  canEdit?: (row: Record<string, unknown>) => boolean
  canDelete?: (row: Record<string, unknown>) => boolean
  canView?: (row: Record<string, unknown>) => boolean
  /** 操作列宽度（含自定义 row-actions 时可加大） */
  operationColumnWidth?: number
  /** 隐藏默认「操作」列（由 extra-columns 自行挂功能列，见附录 U.14） */
  hideOperationColumn?: boolean
  /** 追加到列表查询的参数（如左侧树选中节点） */
  extraQuery?: Record<string, string | number | boolean | undefined | null>
  /** 新增表单默认值 */
  defaultFormValues?: Record<string, unknown>
  beforeSave?: (payload: Record<string, unknown>) => Promise<boolean | void>
}>()
const emit = defineEmits<{
  detail: [row: Record<string, unknown>]
  view: [row: Record<string, unknown>]
  add: []
  deleted: [row: Record<string, unknown>]
  saved: [payload: Record<string, unknown>]
  imported: []
  'selection-change': [count: number]
}>()
const slots = useSlots()
const route = useRoute()
const { loadDict, preloadDictTypes } = useDict()

/** 子表单保存前钩子（如 AST-UI-11 分类自动匹配） */
type BeforeSaveHook = () => void | Promise<void>
const beforeSaveHooks = new Set<BeforeSaveHook>()
provide('crudBeforeSave', {
  register(fn: BeforeSaveHook) {
    beforeSaveHooks.add(fn)
  },
  unregister(fn: BeforeSaveHook) {
    beforeSaveHooks.delete(fn)
  }
})

const loading = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const total = ref(0)
const aggregates = ref<Record<string, unknown>>({})
const page = ref(1)
const size = ref(10)
const keyword = ref('')
const moreSearchValues = ref<Record<string, string>>({})
const moreSearchLabels = ref<Record<string, string>>({})
const selectedMoreSearchKeys = ref<string[]>([])
const filterValues = reactive<Record<string, string | number | string[] | undefined>>({})
const filterOptions = reactive<Record<string, { label: string; value: string }[]>>({})
const formVisible = ref(false)
const importVisible = ref(false)
const form = ref<Record<string, unknown>>({})
const formTitle = ref('新增')
const formMode = ref<'create' | 'edit' | 'view'>('create')
const tableRef = ref()
const changeLogVisible = ref(false)
const changeLogEntityId = ref<string>('')
const sortField = ref<string | null>(null)
const sortOrder = ref<'asc' | 'desc' | null>(null)
const selectedRows = ref<Record<string, unknown>[]>([])
/** 跨页勾选行快照：getSelectedRows 据此覆盖全选后仅当前页的问题 */
const selectedRowCache = ref(new Map<string, Record<string, unknown>>())
const {
  selectedCount,
  syncFromTable,
  selectedIds,
  setSelectedIds,
  applyToCurrentPage,
  clear: clearSelection,
  clearAll
} = useCrossPageSelection()

/** 程序化回显勾选时跳过 selection-change 的增量同步，避免冲掉跨页 id */
const applyingSelection = ref(false)

function pruneSelectedRowCache(ids: string[]) {
  const keep = new Set(ids)
  const next = new Map<string, Record<string, unknown>>()
  for (const [id, row] of selectedRowCache.value) {
    if (keep.has(id)) next.set(id, row)
  }
  selectedRowCache.value = next
}

function rememberSelectedRows(pageSelection: Record<string, unknown>[], pageRows: Record<string, unknown>[]) {
  const pageIds = new Set(
    pageRows.map((r) => r.id).filter((id) => id != null).map((id) => String(id))
  )
  const selectedOnPage = new Set(
    pageSelection.map((r) => r.id).filter((id) => id != null).map((id) => String(id))
  )
  const next = new Map(selectedRowCache.value)
  for (const id of pageIds) {
    if (!selectedOnPage.has(id)) next.delete(id)
  }
  for (const row of pageSelection) {
    const id = row.id
    if (id == null) continue
    next.set(String(id), row)
  }
  selectedRowCache.value = next
}

const tableHeight = useSystemTableHeight()

watch(tableHeight, () => {
  nextTick(() => tableRef.value?.doLayout?.())
})

const viewEnabled = computed(() => props.enableView === true || props.config.enableView === true)
const addHidden = computed(() => props.hideAdd === true || props.config.hideAdd === true)
const hideOperationColumn = computed(() => props.hideOperationColumn === true)
const operationWidth = computed(() => {
  if (props.operationColumnWidth) return props.operationColumnWidth
  const hasRowPrint = !!slots['row-actions']
  const hasBefore = !!slots['row-actions-before']
  // 查看+修改+删除+变更记录 约需 300（同一行不换行）；另有自定义槽再加宽
  if (viewEnabled.value) return hasRowPrint || hasBefore ? 400 : 340
  return hasRowPrint || hasBefore ? 220 : 168
})

const changeLogEnabled = computed(() => props.config.enableChangeLog !== false && viewEnabled.value)
const showRowIndex = computed(() => props.config.showRowIndex === true)
/** 默认固定；显式 `rowIndexFixed: false` 时随表格横滚 */
const rowIndexFixed = computed(() => props.config.rowIndexFixed !== false)
const showRowSelection = computed(() => props.config.showRowSelection === true)
const hasSelectionColumn = computed(() => showRowSelection.value || showPinyinCode.value)
const useActionsRowToolbar = computed(() => props.config.toolbarLayout === 'actions-row')
const formPlacement = computed(() => props.config.formPlacement === 'right' ? 'right' : 'center')

const ownRowFilters = computed(() => props.config.listFilters?.filter((f) => f.ownRow) ?? [])
const prependFilters = computed(
  () => props.config.listFilters?.filter((f) => f.prepend && !f.ownRow) ?? []
)
const actionBarFilters = computed(
  () => props.config.listFilters?.filter((f) => f.actionBar && !f.ownRow) ?? []
)
const normalFilters = computed(
  () => props.config.listFilters?.filter((f) => !f.prepend && !f.actionBar && !f.ownRow) ?? []
)
const moreSearchFields = computed(() => props.config.moreSearchFields ?? [])

/** ownRow：日期外标签已展示占位留空；其余用字段名作占位（无「设备状态:」前缀） */
function ownRowField(f: (typeof ownRowFilters.value)[number]) {
  if (f.type === 'date' || f.type === 'datetime') return { ...f, label: ' ' }
  return f
}
/** 有更多检索或显式 hideKeywordSearch 时隐藏关键词框 */
const hideKeywordSearch = computed(
  () => props.config.hideKeywordSearch === true || moreSearchFields.value.length > 0
)
/** 筛选项已在首行时，查询/重置跟在筛选项后 */
const showFilterSearchButtons = computed(
  () => useActionsRowToolbar.value || (hideKeywordSearch.value && actionBarFilters.value.length === 0)
)
const showActionsFilterRow = computed(
  () =>
    actionBarFilters.value.length > 0 ||
    !!slots['toolbar-after-add'] ||
    !!slots['actions-after'] ||
    (!!slots['toolbar-extra'] && useActionsRowToolbar.value)
)

function rangeStartPlaceholder(f: { label: string; type?: string }) {
  if (f.type === 'daterange' || f.type === 'datetimerange') return `${f.label}起`
  return '起'
}
function rangeEndPlaceholder(f: { label: string; type?: string }) {
  if (f.type === 'daterange' || f.type === 'datetimerange') return `${f.label}止`
  return '止'
}

/** 底栏：总数量/总金额/当前页数量/当前页金额（金额取 listValueSummary[0]） */
const valueSummary = computed(() => {
  const defs = props.config.listValueSummary ?? []
  if (!defs.length) return null
  const amountProp = defs[0]!.prop
  const fmtAmt = (n: number) =>
    n.toLocaleString('zh-CN', { minimumFractionDigits: 1, maximumFractionDigits: 2 })
  const pageAmount = rows.value.reduce((acc, row) => {
    const v = Number(row[amountProp])
    return acc + (Number.isFinite(v) ? v : 0)
  }, 0)
  const totalRaw = aggregates.value[`sum_${amountProp}`]
  const totalAmount = totalRaw != null && totalRaw !== '' ? Number(totalRaw) : NaN
  return {
    totalCount: total.value.toLocaleString('zh-CN'),
    totalAmount: Number.isFinite(totalAmount) ? fmtAmt(totalAmount) : '—',
    pageCount: rows.value.length.toLocaleString('zh-CN'),
    pageAmount: fmtAmt(pageAmount)
  }
})

function initMoreSearchValues() {
  for (const f of moreSearchFields.value) {
    if (!(f.key in moreSearchValues.value)) {
      moreSearchValues.value[f.key] = ''
    }
  }
}
watch(moreSearchFields, initMoreSearchValues, { immediate: true })

function isSortable(prop: string) {
  return props.config.sortableColumns?.includes(prop) ?? false
}

/** 资产编码等：点击即查看 */
function isCodeViewLink(prop: string) {
  return prop === 'device_code' || prop === 'asset_code'
}

function isDateTimeField(f: { type?: string; prop?: string }) {
  if (f.type === 'date' || f.type === 'datetime') return true
  // 无 type 时按 prop 后缀识别定长日期列
  return /(_date|_at|_time)$/i.test(String(f.prop ?? '')) && !/_status$/i.test(String(f.prop ?? ''))
}

function dateTimeFixedWidth(f: { type?: string; prop?: string; width?: number }) {
  if (!isDateTimeField(f)) return undefined
  if (f.type === 'datetime' || /_at$/i.test(String(f.prop ?? ''))) return Math.max(f.width ?? 0, 168)
  return Math.max(f.width ?? 0, 120)
}

function dateTimeColWidth(f: { type?: string; prop?: string; width?: number }) {
  const fixed = dateTimeFixedWidth(f)
  if (fixed != null) return fixed
  return f.width ?? 120
}

function listColClass(f: { type?: string; prop?: string; className?: string }) {
  const parts: string[] = []
  if (f.className) parts.push(f.className)
  if (isDateTimeField(f)) parts.push('col-date-fixed')
  return parts.length ? parts.join(' ') : undefined
}

function displayCode(row: Record<string, unknown>, prop: string) {
  const v = row[prop]
  return v == null || v === '' ? '—' : String(v)
}

function linkNameHint(field: { prop: string; linkTable?: string }, row: Record<string, unknown>) {
  if (!field.linkTable || !field.prop.endsWith('_id')) return undefined
  const name = row[field.prop.slice(0, -3) + '_name']
  if (name == null || String(name).trim() === '') return undefined
  return String(name).trim()
}

function setSort(prop: string, order: 'asc' | 'desc') {
  if (sortField.value === prop && sortOrder.value === order) {
    sortField.value = null
    sortOrder.value = null
  } else {
    sortField.value = prop
    sortOrder.value = order
  }
  page.value = 1
  void load()
}

function rowSerial(index: number) {
  return (page.value - 1) * size.value + index + 1
}

/** 已退货行浅红底，便于一眼辨认（AST-UI-12） */
function tableRowClassName({ row }: { row: Record<string, unknown> }) {
  const status = String(row.device_status ?? '').toLowerCase()
  if (status === 'returned' || status.includes('退货')) return 'row-status-returned'
  return ''
}

const schema = computed(() => getSchema(props.config.table))
const listFields = computed(() => {
  let s = getListFields(props.config.table)
  const cols = props.config.columns
  if (cols?.length) {
    // 显式 columns 时允许引用 list:false 的展示列（如库存数量）
    const map = new Map(getSchema(props.config.table).map((f) => [f.prop, f]))
    s = cols.map((p) => map.get(p)).filter((f): f is NonNullable<typeof f> => !!f)
  }
  s = withPinnedListAuditFields(props.config.table, s)
  if (s.length) return s
  const first = rows.value[0]
  if (!first) return [{ prop: 'id', label: 'id' }]
  return Object.keys(first).filter((k) => !['password_hash'].includes(k)).slice(0, 12).map((k) => ({ prop: k, label: k }))
})
const formFields = computed(() => {
  if (formMode.value === 'view') {
    const all = schema.value.filter((f) => f.form !== false)
    const src = all.length ? all : listFields.value
    return src.map((f) => ({ ...f, readonly: true }))
  }
  // readonly 默认不进新建/编辑；显式 form:true 的只读字段（如派生周期天数）仍展示
  const s = schema.value.filter((f) => {
    if (f.form === false) return false
    if (f.readonly && f.form !== true) return false
    return true
  })
  if (s.length) return s
  return listFields.value
})

const showImport = computed(() => props.config.importable === true)
const showPinyinCode = computed(() => props.config.pinyinCode === true)
const importUrl = computed(() => props.config.importUrl ?? `${props.config.apiBase}/${props.config.table}/import`)
const importTemplateUrl = computed(() => props.config.importTemplateUrl ?? `${props.config.apiBase}/${props.config.table}/import/template`)
const exportUrl = computed(() => props.config.exportUrl ?? `${props.config.apiBase}/${props.config.table}/export`)
const pinyinCodeUrl = computed(() => props.config.pinyinCodeUrl ?? `${props.config.apiBase}/${props.config.table}/generate-pinyin`)

function canEditRow(row: Record<string, unknown>) {
  return props.canEdit ? props.canEdit(row) : true
}

function canDeleteRow(row: Record<string, unknown>) {
  return props.canDelete ? props.canDelete(row) : true
}

function canViewRow(row: Record<string, unknown>) {
  return props.canView ? props.canView(row) : true
}

function onFileFieldUpdated(row: Record<string, unknown>, prop: string, url: string) {
  row[prop] = url
}

async function loadRefLabels() {
  const tables = [props.config.table]
  if (props.config.detailTable) tables.push(props.config.detailTable)
  await preloadRefLabelMaps(collectLinkTables(...tables))
}

async function load() {
  loading.value = true
  try {
    const url = props.config.listPageUrl ?? `${props.config.apiBase}/${props.config.table}/page`
    const params: Record<string, string | number | boolean> = {
      page: page.value,
      size: size.value
    }
    if (!moreSearchFields.value.length && keyword.value) params.keyword = keyword.value
    for (const f of moreSearchFields.value) {
      const v = moreSearchValues.value[f.key]?.trim()
      if (!v) continue
      params[f.key] = v
      if (f.linkTable && f.key.endsWith('_id')) {
        const nameKey = f.key.replace(/_id$/, '_name')
        const label = moreSearchLabels.value[f.key]?.trim()
        if (label) {
          const name = label.replace(/\s*\([^)]*\)\s*$/, '').trim()
          if (name) params[nameKey] = name
        }
      }
    }
    if (props.config.listMode) params.mode = props.config.listMode
    for (const f of props.config.listFilters ?? []) {
      const v = filterValues[f.key]
      if (f.type === 'daterange' || f.type === 'datetimerange') {
        const range = v as string[] | undefined
        if (Array.isArray(range) && range[0]) params[`${f.key}From`] = range[0]
        if (Array.isArray(range) && range[1]) params[`${f.key}To`] = range[1]
        continue
      }
      if (f.type === 'date' || f.type === 'datetime') {
        if (v !== undefined && v !== null && v !== '') params[f.key] = v as string
        continue
      }
      if (f.multiple && Array.isArray(v) && v.length) {
        params[f.key] = v.join(',')
        continue
      }
      if (v !== undefined && v !== null && v !== '') params[f.key] = v as string | number
    }
    for (const [k, v] of Object.entries(props.config.listParams ?? {})) {
      if (v !== undefined && v !== null && v !== '') params[k] = v as string | number | boolean
    }
    for (const [k, v] of Object.entries(props.extraQuery ?? {})) {
      if (v !== undefined && v !== null && v !== '') params[k] = v as string | number | boolean
    }
    if (sortField.value && sortOrder.value) {
      params.sortBy = sortField.value
      params.sortOrder = sortOrder.value
    }
    const { data } = await http.get(url, { params })
    rows.value = data.data?.records ?? []
    total.value = data.data?.total ?? 0
    aggregates.value =
      data.data?.aggregates && typeof data.data.aggregates === 'object'
        ? (data.data.aggregates as Record<string, unknown>)
        : {}
    await nextTick()
    applyingSelection.value = true
    applyToCurrentPage(tableRef.value, rows.value)
    await nextTick()
    applyingSelection.value = false
    // 左右固定列 + 宽表：数据变更后重算布局，避免横滚表头/表体错位
    tableRef.value?.doLayout?.()
  } finally {
    loading.value = false
  }
}

function onSearch() {
  void nextTick().then(() => {
    page.value = 1
    onClearSelection()
    load()
  })
}

function onReset() {
  keyword.value = ''
  selectedMoreSearchKeys.value = []
  moreSearchLabels.value = {}
  for (const f of moreSearchFields.value) {
    moreSearchValues.value[f.key] = ''
  }
  for (const f of props.config.listFilters ?? []) {
    filterValues[f.key] = undefined
  }
  sortField.value = null
  sortOrder.value = null
  page.value = 1
  onClearSelection()
  load()
}

async function openForm(row?: Record<string, unknown>, mode: 'create' | 'edit' | 'view' = 'create') {
  form.value = row ? { ...row } : { ...(props.defaultFormValues ?? {}) }
  formMode.value = mode
  formTitle.value =
    props.config.formTitles?.[mode] ??
    (mode === 'view' ? '查看' : mode === 'edit' ? '修改' : '新增')
  if (row?.id && props.config.loadFormDetail && props.config.saveUrl) {
    try {
      const { data } = await http.get(`${props.config.saveUrl}/${row.id}`)
      if (data?.data && typeof data.data === 'object') {
        form.value = { ...data.data }
      }
    } catch {
      /* 详情拉取失败时仍用列表行打开，避免阻断编辑 */
    }
  }
  formVisible.value = true
}

/** 空串 UUID 外键转为 null（如上级分类清空 = 一级） */
function normalizeSaveBody(src: Record<string, unknown>) {
  const body: Record<string, unknown> = { ...src }
  for (const [k, v] of Object.entries(body)) {
    if (!(k === 'id' || k.endsWith('_id') || k.endsWith('_by'))) continue
    if (v === undefined || v === '') body[k] = null
  }
  return body
}

function isApiOk(data: { code?: number; success?: boolean } | undefined) {
  if (!data) return false
  if (typeof data.code === 'number') return data.code === 0
  if (typeof data.success === 'boolean') return data.success
  return true
}

async function save() {
  if (formMode.value === 'view') return
  try {
    for (const hook of beforeSaveHooks) {
      await hook()
    }
  } catch (e: unknown) {
    const msg = e instanceof Error ? e.message : '保存前处理失败'
    ElMessage.error(msg)
    return
  }
  const missing = formFields.value.filter(
    (f) => f.required && (form.value[f.prop] === undefined || form.value[f.prop] === null || form.value[f.prop] === '')
  )
  if (missing.length) {
    ElMessage.warning(`请填写：${missing.map((f) => f.label).join('、')}`)
    return
  }
  try {
    const payload = applyHistoryRecordMode(normalizeSaveBody(form.value), route)
    if (props.beforeSave) {
      const ok = await props.beforeSave(payload)
      if (ok === false) return
    }
    const id = payload.id
    let data: { code?: number; success?: boolean; message?: string; data?: Record<string, unknown> } | undefined
    if (props.config.saveUrl) {
      data = (await http.post(props.config.saveUrl, payload)).data
    } else if (id) {
      data = (await http.put(`${props.config.apiBase}/${props.config.table}/${id}`, payload)).data
    } else {
      data = (await http.post(`${props.config.apiBase}/${props.config.table}`, payload)).data
    }
    // 后端业务失败常仍返回 HTTP 200 + code!=0，必须校验，否则会出现“成功但库中无数据”
    if (!isApiOk(data)) {
      ElMessage.error(data?.message || '保存失败')
      return
    }
    const savedRow = data?.data && typeof data.data === 'object' ? data.data : null
    if (savedRow) {
      form.value = { ...form.value, ...savedRow }
    }
    if (!id && form.value.id) {
      formMode.value = 'edit'
      formTitle.value = props.config.formTitles?.edit ?? '修改'
    }
    if (!props.config.keepFormOpenAfterSave) {
      formVisible.value = false
    }
    const warns = Array.isArray((data as { warnings?: string[] })?.warnings)
      ? ((data as { warnings?: string[] }).warnings as string[])
      : []
    if (warns.length) {
      ElMessage.warning(warns.join('；'))
    } else {
      ElMessage.success('保存成功')
    }
    emit('saved', { ...form.value })
    load()
  } catch (e: unknown) {
    const err = e as { isBizError?: boolean; message?: string; response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || err?.message || '保存失败')
  }
}

function onImportSuccess() {
  emit('imported')
  load()
}

function onAdd() {
  if (props.detailMode) emit('add')
  else openForm(undefined, 'create')
}

function onEdit(row: Record<string, unknown>) {
  if (props.detailMode) emit('detail', row)
  else openForm(row, 'edit')
}

function onView(row: Record<string, unknown>) {
  emit('view', row)
  if (!props.detailMode) openForm(row, 'view')
}

function openChangeLog() {
  changeLogEntityId.value = String(form.value.id ?? '')
  changeLogVisible.value = true
}

function openChangeLogForRow(row: Record<string, unknown>) {
  changeLogEntityId.value = String(row.id ?? '')
  changeLogVisible.value = true
}

async function remove(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认删除该记录？', '删除', { type: 'warning' })
    const deleteBase = props.deleteUrl || props.config.deleteUrl
    const url = deleteBase
      ? `${deleteBase}/${row.id}`
      : `${props.config.apiBase}/${props.config.table}/${row.id}`
    await http.delete(url)
    emit('deleted', row)
    ElMessage.success('已删除')
    load()
  } catch (e: unknown) {
    if (e !== 'cancel' && e !== 'close') {
      const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
      ElMessage.error(msg || '删除失败')
    }
  }
}

function onSelectionChange(selection: Record<string, unknown>[]) {
  selectedRows.value = selection
  if (applyingSelection.value) return
  syncFromTable(selection, rows.value)
  rememberSelectedRows(selection, rows.value)
  emit('selection-change', selectedCount.value)
}

function onClearSelection() {
  clearAll(tableRef.value)
  selectedRowCache.value = new Map()
  selectedRows.value = []
  emit('selection-change', 0)
}

async function selectAllByIds(ids: string[]) {
  setSelectedIds(ids)
  pruneSelectedRowCache(ids)
  applyingSelection.value = true
  applyToCurrentPage(tableRef.value, rows.value)
  await nextTick()
  applyingSelection.value = false
  const idSet = new Set(ids)
  const pageSelected = rows.value.filter((r) => idSet.has(String(r.id ?? '')))
  rememberSelectedRows(pageSelected, rows.value)
  selectedRows.value = pageSelected
  emit('selection-change', selectedCount.value)
}

function buildFilterQueryParams(): Record<string, string> {
  const params: Record<string, string> = {}
  if (!moreSearchFields.value.length && keyword.value) params.keyword = keyword.value
  for (const f of moreSearchFields.value) {
    const v = moreSearchValues.value[f.key]?.trim()
    if (!v) continue
    params[f.key] = v
  }
  if (props.config.listMode) params.mode = props.config.listMode
  for (const f of props.config.listFilters ?? []) {
    const v = filterValues[f.key]
    if (f.type === 'daterange' || f.type === 'datetimerange') {
      const range = v as string[] | undefined
      if (Array.isArray(range) && range[0]) params[`${f.key}From`] = range[0]
      if (Array.isArray(range) && range[1]) params[`${f.key}To`] = range[1]
      continue
    }
    if (f.type === 'date' || f.type === 'datetime') {
      if (v !== undefined && v !== null && v !== '') params[f.key] = String(v)
      continue
    }
    if (f.multiple && Array.isArray(v) && v.length) {
      params[f.key] = v.join(',')
      continue
    }
    if (v !== undefined && v !== null && v !== '') params[f.key] = String(v)
  }
  for (const [k, v] of Object.entries(props.config.listParams ?? {})) {
    if (v !== undefined && v !== null && v !== '') params[k] = String(v)
  }
  return params
}

async function openPinyinDialog() {
  const scope = await promptPinyinScope(selectedCount.value)
  if (!scope || !assertScopeSelection(scope, selectedCount.value)) return
  try {
    const ok = await executePinyinGenerate(pinyinCodeUrl.value, scope, {
      selectedIds: selectedIds(),
      keyword: keyword.value || undefined
    })
    if (ok) {
      onClearSelection()
      load()
    }
  } catch {
    ElMessage.error('生成拼音简码失败')
  }
}

async function exportCsv() {
  const scope = await promptListActionScope(selectedCount.value, '导出')
  if (!scope || !assertScopeSelection(scope, selectedCount.value)) return
  try {
    const params = new URLSearchParams()
    if (scope === 'selected') {
      params.set('ids', selectedIds().join(','))
    } else {
      for (const [k, v] of Object.entries(buildFilterQueryParams())) {
        params.set(k, v)
      }
    }
    const qs = params.toString()
    const url = qs ? `${exportUrl.value}?${qs}` : exportUrl.value
    await downloadApiFile(url, `${props.config.table}_export.csv`)
  } catch {
    ElMessage.error('导出失败')
  }
}

function onRowDblClick(row: Record<string, unknown>) {
  if (props.detailMode) {
    if (canEditRow(row)) emit('detail', row)
    else emit('view', row)
    return
  }
  if (viewEnabled.value && canViewRow(row) && !canEditRow(row)) {
    onView(row)
    return
  }
  if (canEditRow(row)) onEdit(row)
}

watch(() => props.config, load, { deep: true })

let initialized = false
onMounted(async () => {
  const listDictTypes = (listFields.value ?? [])
    .map((f) => f.dictType)
    .concat((props.config.listFilters ?? []).map((f) => f.dictType))
  await preloadDictTypes(listDictTypes)
  for (const f of props.config.listFilters ?? []) {
    if (f.dictType) {
      const all = await loadDict(f.dictType)
      filterOptions[f.key] = f.dictValues?.length
        ? all.filter((o: { label: string; value: string }) => f.dictValues!.includes(o.value))
        : all
    } else if (f.options?.length) {
      filterOptions[f.key] = f.options
    }
  }
  await loadRefLabels()
  await load()
  initialized = true
})
// 顶栏页签切换靠 keep-alive 保活，勿在 onActivated 无条件重查（PLT-TAB-01）；
// 侧栏再次打开由 MainLayout :key=menuEpoch 重建触发 onMounted。

watch(
  () => props.extraQuery,
  () => {
    if (!initialized) return
    page.value = 1
    onClearSelection()
    void load()
  },
  { deep: true }
)

function getSelectedRows() {
  const ids = selectedIds()
  if (!ids.length) return []
  const cached = ids
    .map((id) => selectedRowCache.value.get(id))
    .filter((r): r is Record<string, unknown> => !!r)
  // 缓存未齐时回退当前页 selection（兼容未走过跨页缓存的调用方）
  if (cached.length) return cached
  return selectedRows.value
}

defineExpose({
  load,
  openView: onView,
  openEdit: onEdit,
  formVisible,
  formMode,
  remove,
  getSelectedRows,
  selectedCount,
  selectedIds,
  getFilterQueryParams: buildFilterQueryParams,
  clearSelection: onClearSelection,
  selectAllByIds,
  total
})
</script>

<style scoped>
:deep(.filter-item) {
  width: 160px;
}
:deep(.filter-item.el-select--multiple) {
  width: 200px;
}
:deep(.filter-ref) {
  width: 180px;
}
:deep(.filter-daterange) {
  width: 280px;
}
:deep(.filter-date.el-date-editor),
:deep(.filter-date) {
  --el-date-editor-width: 138px;
  width: 138px !important;
  max-width: 138px !important;
}
:deep(.filter-text) {
  width: 160px;
}
.filter-own-label {
  color: var(--el-text-color-regular);
  font-size: 14px;
  white-space: nowrap;
  line-height: 32px;
}
:deep(.filter-own-row .filter-date) {
  width: 150px;
}
:deep(.el-table .row-status-returned > td.el-table__cell) {
  background-color: #fef2f2 !important;
}
:deep(.el-table .row-status-returned:hover > td.el-table__cell) {
  background-color: #fee2e2 !important;
}
.value-summary-item {
  white-space: nowrap;
}
.value-summary-num {
  font-style: normal;
  font-weight: 700;
  color: #f56c6c;
}
:deep(.el-table .cell) {
  padding-left: 16px;
  padding-right: 16px;
}
:deep(.col-selection.el-table__cell),
:deep(th.col-selection) {
  padding-left: 0 !important;
  padding-right: 0 !important;
}
:deep(.col-selection .cell) {
  display: flex;
  justify-content: center;
  align-items: center;
  height: 100%;
  padding-left: 0 !important;
  padding-right: 0 !important;
  overflow: visible;
}
:deep(.col-row-index.el-table__cell),
:deep(th.col-row-index) {
  padding-left: 4px !important;
  padding-right: 4px !important;
}
:deep(.col-row-index .cell) {
  padding-left: 0 !important;
  padding-right: 0 !important;
  white-space: nowrap;
  overflow: visible;
  text-overflow: clip;
  text-align: center;
}
/* 固定列：高度跟主体、底部留给横滚条（与 list-surface 12px 一致），避免滚到尽头错位 */
:deep(.el-table__fixed),
:deep(.el-table__fixed-right) {
  height: auto !important;
  bottom: 12px !important;
}
:deep(.el-table__fixed-right-patch) {
  background-color: var(--el-bg-color) !important;
}
:deep(.col-operations .cell) {
  padding-left: 12px;
  padding-right: 12px;
  white-space: nowrap;
}
:deep(.col-operations .table-actions) {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-wrap: nowrap;
}
/* 功能分列窄列：覆盖全局 cell 16px 左右内边距，表头两字完整显示（§5.7 / U.14） */
:deep(.col-op-fn.el-table__cell),
:deep(th.col-op-fn.el-table__cell) {
  padding: 0 !important;
}
:deep(.col-op-fn .cell) {
  display: flex !important;
  justify-content: center;
  align-items: center;
  padding-left: 2px !important;
  padding-right: 2px !important;
  overflow: visible !important;
  text-overflow: clip !important;
  white-space: nowrap !important;
  text-align: center;
}
:deep(.col-op-fn .el-button.is-link) {
  padding: 0 1px;
  margin: 0;
  height: auto;
  min-height: 0;
}
/* 状态窄列：审批/确认/作废等，压留白、标签完整；值水平垂直居中 */
:deep(.col-status-fn.el-table__cell),
:deep(th.col-status-fn.el-table__cell) {
  padding: 0 !important;
}
:deep(.col-status-fn .cell) {
  display: flex !important;
  justify-content: center;
  align-items: center;
  padding-left: 4px !important;
  padding-right: 4px !important;
  overflow: visible !important;
  text-overflow: clip !important;
  white-space: nowrap !important;
  text-align: center;
}
:deep(.col-status-fn .el-tag) {
  margin: 0;
  max-width: 100%;
  height: auto;
  padding: 0 6px;
  line-height: 20px;
  white-space: nowrap;
}
/* 定长日期/时间：完整显示，禁止省略号 */
:deep(.col-date-fixed .cell) {
  white-space: nowrap !important;
  overflow: visible !important;
  text-overflow: clip !important;
}
.code-view-link {
  padding: 0;
  height: auto;
  font-weight: 500;
}
</style>
