<template>
  <div class="purchase-approval-page">
    <SystemPageCard title="采购申请审批" :loading="loading" show-pager v-model:page="page" v-model:size="size" :total="total" @page-change="load">
      <template #filterBar>
        <PageFilterBar hide-keyword @search="onSearch" @reset="onReset">
          <template #filters>
            <CrudListFilterField :filter="planCodeFilter" v-model="planCode" @change="onSearch" />
            <CrudListFilterField :filter="deptFilter" v-model="deptId" @change="onSearch" />
            <CrudListFilterField :filter="campusFilter" v-model="campusId" @change="onSearch" />
          </template>
          <template #ownRow>
            <span class="filter-own-label">日期:</span>
            <CrudListFilterField :filter="dateFromFilter" v-model="dateFrom" @change="onSearch" />
            <CrudListFilterField :filter="dateToFilter" v-model="dateTo" @change="onSearch" />
            <el-select
              v-model="status"
              placeholder="审批状态"
              clearable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item"
              @change="onSearch"
            >
              <el-option label="待审核" value="pending" />
              <el-option label="已通过" value="approved" />
              <el-option label="已驳回" value="rejected" />
            </el-select>
            <el-select v-model="businessType" placeholder="业务类型" clearable class="filter-item" @change="onSearch">
              <el-option label="采购申请" value="purchase_plan" />
              <el-option label="采购项目" value="purchase_project" />
              <el-option label="采购合同" value="purchase_contract" />
              <el-option label="安装验收" value="purchase_acceptance" />
              <el-option label="合同付款" value="contract_payment" />
            </el-select>
            <CrudListFilterField
              :filter="planTypeFilter"
              v-model="planType"
              :options="planTypeOptions"
              @change="onSearch"
            />
          </template>
        </PageFilterBar>
      </template>

      <template #tableBarActions>
        <el-button type="primary" :icon="CircleCheck" @click="openActDialog('approve')">审核</el-button>
        <el-button type="danger" plain :icon="CircleClose" @click="openActDialog('reject')">驳回</el-button>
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
        @selection-change="onSelectionChange"
        @row-dblclick="openDetail"
      >
        <el-table-column
          type="selection"
          width="48"
          fixed="left"
          reserve-selection
          align="center"
          header-align="center"
          class-name="col-selection"
          label-class-name="col-selection"
        />
        <el-table-column
          type="index"
          label="序号"
          width="72"
          min-width="72"
          align="center"
          header-align="center"
          :index="rowSerial"
          fixed="left"
          class-name="col-row-index"
          label-class-name="col-row-index"
        />
        <el-table-column prop="plan_code" label="计划单号" min-width="160" show-overflow-tooltip header-align="center" />
        <el-table-column prop="campus_name" label="院区" min-width="100" show-overflow-tooltip header-align="center" />
        <el-table-column prop="dept_name" label="科室名称" min-width="120" show-overflow-tooltip header-align="center" />
        <el-table-column prop="submitted_at" label="提交日期" width="130" min-width="130" align="center" header-align="center">
          <template #default="{ row }">{{ formatDay(row.submitted_at ?? row.created_at) }}</template>
        </el-table-column>
        <el-table-column prop="applicant_name" label="提交人" width="110" min-width="110" show-overflow-tooltip header-align="center" />
        <el-table-column prop="total_budget" label="总金额(预算/元)" min-width="150" align="center" header-align="center">
          <template #default="{ row }">
            <TableCellValue :field="budgetField" :value="row.total_budget" />
          </template>
        </el-table-column>
        <el-table-column prop="plan_year" label="计划年度" width="110" min-width="110" align="center" header-align="center" />
        <el-table-column prop="plan_type" label="计划类型" width="120" min-width="120" align="center" header-align="center">
          <template #default="{ row }">
            <TableCellValue :field="planTypeField" :value="row.plan_type" />
          </template>
        </el-table-column>
        <el-table-column prop="approved_by_name" label="审核人" width="100" header-align="center" />
        <el-table-column prop="approved_at" label="审核完成时间" width="170" show-overflow-tooltip align="center" header-align="center">
          <template #default="{ row }">{{ formatDateTime(row.approved_at) }}</template>
        </el-table-column>
        <el-table-column prop="accept_status" label="受理" width="90" align="center" header-align="center">
          <template #default="{ row }">
            <StatusTag :value="row.accept_status ?? 'none'" dict-type="accept_status" />
          </template>
        </el-table-column>
        <el-table-column prop="approval_status" label="审批状态" width="110" align="center" header-align="center">
          <template #default="{ row }">
            <StatusTag :value="row.approval_status ?? row.status" dict-type="approval_status" />
          </template>
        </el-table-column>
        <el-table-column
          prop="approval_comment"
          label="审核建议"
          min-width="140"
          show-overflow-tooltip
          header-align="center"
        >
          <template #default="{ row }">{{ row.approval_comment || '-' }}</template>
        </el-table-column>
        <el-table-column
          label="查看"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="openDetail(row)">查看</el-button>
          </template>
        </el-table-column>
        <el-table-column
          label="进度"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="openProgress(row)">进度</el-button>
          </template>
        </el-table-column>
        <el-table-column
          label="驳回"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button
              v-if="isPending(row)"
              link
              type="danger"
              @click.stop="rejectOne(row)"
            >
              驳回
            </el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
      </el-table>
    </SystemPageCard>

    <ApprovalProgressDrawer
      v-model="progressVisible"
      :business-type="progressBusinessType"
      :business-id="progressBusinessId"
      :title="progressTitle"
      :document-status="progressDocumentStatus"
    />

    <AppModal
      v-model="actVisible"
      :title="actMode === 'approve' ? '审核' : '驳回'"
      size="sm"
    >
      <el-form label-width="88px">
        <el-form-item label="审核建议" required>
          <el-input
            v-model="actComment"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            placeholder="请填写审核建议"
          />
        </el-form-item>
        <div class="act-hint">将处理已勾选且「审批中」的 {{ pendingSelectedCount }} 条单据</div>
      </el-form>
      <template #footer>
        <el-button @click="actVisible = false">取消</el-button>
        <el-button
          :type="actMode === 'approve' ? 'primary' : 'danger'"
          :loading="actSubmitting"
          @click="submitAct"
        >
          确认{{ actMode === 'approve' ? '审核' : '驳回' }}
        </el-button>
      </template>
    </AppModal>

    <AppModal v-model="visible" title="采购申请 查看" size="xl">
      <div v-loading="planLoading" class="approval-view-body">
        <template v-if="planMaster">
          <!-- 结构对齐 MasterDetailPage：grouped-form / master-detail 为 body 下直接子级，保留左右留白与明细撑高 -->
          <GroupedFormFields
            table="purchase_plan"
            :model="planMaster"
            :fields="viewHeaderFields"
            :group-columns="{ basic: 6, budget: 4 }"
            :group-titles="{ basic: '', budget: '', compliance: '', other: '' }"
            flow
            :highlight-labels="['plan_type', 'campus_id', 'dept_id', 'total_budget']"
          />
          <MasterDetailForm
            :items="planItems"
            detail-title=""
            :show-add-button="false"
            :show-operations="false"
            :show-row-selection="false"
          >
            <template #detail-columns>
              <el-table-column
                v-for="f in viewDetailFields"
                :key="f.prop"
                :prop="f.prop"
                :label="f.label"
                :width="f.width"
                :min-width="f.width ?? Math.max(120, f.label.length * 14 + 24)"
                :align="f.align ?? undefined"
                :header-align="f.align ? 'center' : undefined"
                :sortable="f.detailSortable || false"
                show-overflow-tooltip
              >
                <template #default="{ row }">
                  <TableCellValue :field="f" :value="row[f.prop]" />
                </template>
              </el-table-column>
            </template>
          </MasterDetailForm>
          <div class="detail-amount-summary">
            <span class="detail-amount-summary__label">合计</span>
            <span class="detail-amount-summary__item"
              >数量：<em class="detail-amount-summary__num">{{ detailQuantityTotalText }}</em></span
            >
            <span class="detail-amount-summary__item"
              >金额：<em class="detail-amount-summary__num">{{ detailAmountTotalText }}</em></span
            >
          </div>
          <div v-if="planMaster.id" class="approval-view-files">
            <BizDocFilesPanel
              entity-type="purchase_plan"
              :entity-id="String(planMaster.id)"
              :biz-no="String(planMaster.plan_code || '')"
              readonly
            />
          </div>
        </template>
        <el-empty v-else-if="!planLoading" description="暂无单据数据" :image-size="64" />
      </div>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { CircleCheck, CircleClose, Download } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import CrudListFilterField from '@/components/CrudListFilterField.vue'
import AppModal from '@/components/AppModal.vue'
import ApprovalProgressDrawer from '@/components/ApprovalProgressDrawer.vue'
import MasterDetailForm from '@/components/MasterDetailForm.vue'
import GroupedFormFields from '@/components/form/GroupedFormFields.vue'
import BizDocFilesPanel from '@/components/biz/BizDocFilesPanel.vue'
import StatusTag from '@/components/table/StatusTag.vue'
import TableCellValue from '@/components/table/TableCellValue.vue'
import { getDetailFields, getSchema, type FieldSchema } from '@/config/pageSchemas'
import type { ListFilter } from '@/config/pageRegistry'
import { useDict } from '@/composables/useDict'
import { useCrossPageSelection } from '@/composables/useCrossPageSelection'
import { promptListActionScope, assertScopeSelection } from '@/composables/useListActionScope'
import { useAuthStore } from '@/stores/auth'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'

const auth = useAuthStore()
const { loadDict, resolveDictLabel, getCached } = useDict()
const loading = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const planCode = ref('')
const deptId = ref<string | string[] | undefined>()
const campusId = ref<string | string[] | undefined>()
const dateFrom = ref<string | undefined>()
const dateTo = ref<string | undefined>()
const planType = ref<string | string[] | undefined>()
const businessType = ref('purchase_plan')
const status = ref<string[]>([])
const visible = ref(false)
const tableRef = ref()
const tableHeight = useSystemTableHeight()
const planTypeOptions = ref<{ label: string; value: string }[]>([])

const planCodeFilter: ListFilter = { key: 'plan_code', label: '单号', type: 'text' }
const deptFilter: ListFilter = { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true }
const campusFilter: ListFilter = { key: 'campus_id', label: '院区', linkTable: 'campus', multiple: true }
const dateFromFilter: ListFilter = { key: 'dateFrom', label: '自', type: 'date' }
const dateToFilter: ListFilter = { key: 'dateTo', label: '至', type: 'date' }
const planTypeFilter: ListFilter = { key: 'plan_type', label: '计划类型', dictType: 'plan_type', multiple: true }

watch(tableHeight, () => {
  nextTick(() => tableRef.value?.doLayout?.())
})

const {
  selectedCount,
  syncFromTable,
  selectedIds,
  clearAll
} = useCrossPageSelection()

const selectedRowMap = ref(new Map<string, Record<string, unknown>>())

const planLoading = ref(false)
const planMaster = ref<Record<string, unknown> | null>(null)
const planItems = ref<Record<string, unknown>[]>([])

const masterFormFields = computed(() =>
  getSchema('purchase_plan').filter((f) => {
    if (f.form === false) return false
    if (f.readonly && f.form !== true) return false
    return true
  })
)
const viewHeaderFields = computed(() =>
  masterFormFields.value
    .filter((f) => {
      const g = f.group ?? 'other'
      return g === 'basic' || g === 'budget' || g === 'compliance'
    })
    .map((f) => ({ ...f, readonly: true }))
)
const viewDetailFields = computed(() =>
  getDetailFields('purchase_plan_item').map((f) => ({ ...f, readonly: true }))
)
const detailQuantityTotalText = computed(() => {
  let sum = 0
  for (const row of planItems.value) {
    const n = Number(row.quantity)
    if (Number.isFinite(n)) sum += n
  }
  return Math.round(sum).toLocaleString('zh-CN', { maximumFractionDigits: 0 })
})
const detailAmountTotalText = computed(() => {
  let sum = 0
  for (const row of planItems.value) {
    const n = Number(row.total_price)
    if (Number.isFinite(n)) sum += n
  }
  return (Math.round(sum * 100) / 100).toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })
})

const progressVisible = ref(false)
const progressBusinessType = ref('purchase_plan')
const progressBusinessId = ref('')
const progressTitle = ref('审批进度')
const progressDocumentStatus = ref('')

const actVisible = ref(false)
const actMode = ref<'approve' | 'reject'>('approve')
const actComment = ref('同意审批')
const actSubmitting = ref(false)

const budgetField: FieldSchema = {
  prop: 'total_budget',
  label: '总金额(预算/元)',
  type: 'number',
  align: 'center'
}
const planTypeField: FieldSchema = { prop: 'plan_type', label: '计划类型', dictType: 'plan_type' }

function csvParam(v: unknown): string | undefined {
  if (Array.isArray(v)) {
    const parts = v.map((x) => String(x).trim()).filter(Boolean)
    return parts.length ? parts.join(',') : undefined
  }
  if (v == null || v === '') return undefined
  const s = String(v).trim()
  return s || undefined
}

function listQueryParams(extra?: Record<string, unknown>) {
  return {
    page: page.value,
    size: size.value,
    plan_code: planCode.value.trim() || undefined,
    dept_id: csvParam(deptId.value),
    campus_id: csvParam(campusId.value),
    dateFrom: dateFrom.value || undefined,
    dateTo: dateTo.value || undefined,
    plan_type: csvParam(planType.value),
    businessType: businessType.value || undefined,
    status: status.value.length ? status.value.join(',') : undefined,
    ...extra
  }
}

const pendingSelectedCount = computed(() =>
  selectedIds().filter((id) => {
    const row = selectedRowMap.value.get(id)
    return isPending(row)
  }).length
)

function formatDay(v: unknown) {
  if (v == null || v === '') return '-'
  const s = String(v)
  const m = s.match(/^(\d{4}-\d{2}-\d{2})/)
  if (m) return m[1]
  const d = new Date(s)
  if (Number.isNaN(d.getTime())) return s
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

function formatDateTime(v: unknown) {
  if (v == null || v === '') return '-'
  const s = String(v)
  const m = s.match(/^(\d{4}-\d{2}-\d{2}[ T]\d{2}:\d{2}(?::\d{2})?)/)
  if (m) return m[1].replace('T', ' ')
  const d = new Date(s)
  if (Number.isNaN(d.getTime())) return s
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

function rowSerial(index: number) {
  return (page.value - 1) * size.value + index + 1
}

/** PUR-APPLY-SPLIT-01：审批菜单一律走系统审批实例，仅 pending 可审 */
function isPending(row: Record<string, unknown> | undefined) {
  if (!row) return false
  const s = String(row.approval_status ?? row.status ?? '')
  return s === 'pending'
}

function planIdOf(row: Record<string, unknown>) {
  return String(row.business_id ?? row.id ?? '')
}

function onSelectionChange(selection: Record<string, unknown>[]) {
  syncFromTable(selection)
  const next = new Map(selectedRowMap.value)
  const idSet = new Set(selection.map((r) => String(r.id)))
  for (const [id] of next) {
    if (!idSet.has(id)) next.delete(id)
  }
  for (const row of selection) {
    if (row.id != null) next.set(String(row.id), row)
  }
  selectedRowMap.value = next
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/purchase/approval/page', {
      params: listQueryParams()
    })
    rows.value = data.data?.records ?? []
    total.value = data.data?.total ?? 0
    await nextTick()
    tableRef.value?.doLayout?.()
  } finally {
    loading.value = false
  }
}

function onSearch() {
  page.value = 1
  clearAll(tableRef.value)
  selectedRowMap.value = new Map()
  load()
}

function onReset() {
  planCode.value = ''
  deptId.value = undefined
  campusId.value = undefined
  dateFrom.value = undefined
  dateTo.value = undefined
  planType.value = undefined
  businessType.value = 'purchase_plan'
  status.value = []
  onSearch()
}

function isAcceptedRow(row: Record<string, unknown> | undefined) {
  return String(row?.accept_status ?? 'none') === 'accepted'
}

function openActDialog(mode: 'approve' | 'reject') {
  if (selectedCount.value === 0) {
    ElMessage.warning('请先勾选要处理的单据')
    return
  }
  if (pendingSelectedCount.value === 0) {
    ElMessage.warning('勾选行中没有「审批中」的单据')
    return
  }
  if (mode === 'approve') {
    const pending = selectedIds()
      .map((id) => selectedRowMap.value.get(id))
      .filter((row): row is Record<string, unknown> => !!row && isPending(row))
    if (pending.some((row) => !isAcceptedRow(row))) {
      ElMessage.warning('存在未受理单据，请先在「采购申请处理」受理后再审核')
      return
    }
  }
  actMode.value = mode
  actComment.value = mode === 'approve' ? '同意审批' : '驳回'
  actVisible.value = true
}

async function submitAct() {
  const comment = actComment.value.trim()
  if (!comment) {
    ElMessage.warning('请填写审核建议')
    return
  }
  const approverId = auth.user?.userId
  if (!approverId) {
    ElMessage.error('未登录或无法获取当前用户')
    return
  }
  const targets = selectedIds()
    .map((id) => selectedRowMap.value.get(id))
    .filter((row): row is Record<string, unknown> => !!row && isPending(row) && row.id != null)

  if (!targets.length) {
    ElMessage.warning('没有可处理的单据')
    return
  }

  actSubmitting.value = true
  let ok = 0
  let fail = 0
  const failMsgs: string[] = []
  try {
    for (const row of targets) {
      try {
        const path = actMode.value === 'approve' ? 'approve' : 'reject'
        await http.post(`/system/approval/${row.id}/${path}`, {
          approverId,
          comment
        })
        ok++
      } catch (e: unknown) {
        fail++
        const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
        if (msg) failMsgs.push(msg)
      }
    }
    if (ok && !fail) {
      ElMessage.success(actMode.value === 'approve' ? `已审核通过 ${ok} 条` : `已驳回 ${ok} 条`)
    } else if (ok && fail) {
      ElMessage.warning(`成功 ${ok} 条，失败 ${fail} 条` + (failMsgs[0] ? `：${failMsgs[0]}` : ''))
    } else {
      ElMessage.error(failMsgs[0] || '操作失败')
    }
    actVisible.value = false
    clearAll(tableRef.value)
    selectedRowMap.value = new Map()
    await load()
  } finally {
    actSubmitting.value = false
  }
}

async function fetchExportRows() {
  const { data } = await http.get('/purchase/approval/page', {
    params: listQueryParams({ page: 1, size: 5000 })
  })
  return (data.data?.records ?? []) as Record<string, unknown>[]
}

async function exportCsv() {
  try {
    const scope = await promptListActionScope(selectedCount.value, '导出')
    if (!scope) return
    if (!assertScopeSelection(scope, selectedCount.value)) return

    let list = await fetchExportRows()
    if (scope === 'selected') {
      const ids = new Set(selectedIds())
      list = list.filter((r) => r.id != null && ids.has(String(r.id)))
    }

    const isPlan = businessType.value === 'purchase_plan'
    const headers = isPlan
      ? [
          '计划单号',
          '院区',
          '科室名称',
          '提交日期',
          '提交人',
          '总金额(预算/元)',
          '计划年度',
          '计划类型',
          '审核完成时间',
          '审批状态'
        ]
      : [
          '计划单号',
          '院区',
          '科室名称',
          '提交日期',
          '提交人',
          '总金额(预算/元)',
          '计划年度',
          '计划类型',
          '审核人',
          '审核完成时间',
          '审批状态',
          '审核建议'
        ]
    const lines = [headers.join(',')]
    for (const r of list) {
      const statusLabel =
        resolveDictLabel('approval_status', r.approval_status ?? r.status) ||
        String(r.approval_status ?? r.status ?? '')
      const planType =
        resolveDictLabel('plan_type', r.plan_type) || String(r.plan_type ?? '')
      const base = [
        r.plan_code ?? r.business_no,
        r.campus_name,
        r.dept_name,
        formatDay(r.submitted_at ?? r.created_at),
        r.applicant_name,
        r.total_budget,
        r.plan_year,
        planType
      ]
      const cells = (
        isPlan
          ? [...base, formatDateTime(r.approved_at), statusLabel]
          : [...base, r.approved_by_name, formatDateTime(r.approved_at), statusLabel, r.approval_comment]
      ).map((v) => {
        const s = v == null ? '' : String(v).replace(/"/g, '""')
        return `"${s}"`
      })
      lines.push(cells.join(','))
    }
    const blob = new Blob(['\uFEFF' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob)
    a.download = `purchase_approval_export.csv`
    a.click()
    URL.revokeObjectURL(a.href)
    ElMessage.success(`已导出 ${list.length} 条`)
  } catch {
    ElMessage.error('导出失败')
  }
}

/** 审批实例行：business_id 为业务单；兼容 camelCase */
function resolvePlanId(row: Record<string, unknown>) {
  const bid = row.business_id ?? (row as { businessId?: unknown }).businessId
  if (bid != null && String(bid).trim()) return String(bid).trim()
  return ''
}

function resolveBusinessType(row: Record<string, unknown>) {
  return String(
    row.business_type ?? (row as { businessType?: unknown }).businessType ?? businessType.value ?? ''
  )
}

async function openDetail(row: Record<string, unknown>) {
  const bt = resolveBusinessType(row)
  const planId = resolvePlanId(row)
  if (bt && bt !== 'purchase_plan') {
    ElMessage.warning('当前仅支持查看采购计划类单据')
    return
  }
  if (!planId) {
    ElMessage.warning('无法定位业务单据')
    return
  }
  visible.value = true
  planLoading.value = true
  planMaster.value = null
  planItems.value = []
  try {
    const { data } = await http.get(`/purchase/plan/${planId}`)
    if ((data.code === 0 || data.code === 200) && data.data) {
      const { items, ...master } = data.data as Record<string, unknown> & { items?: Record<string, unknown>[] }
      planMaster.value = master
      planItems.value = items ?? []
    } else {
      ElMessage.error(data.message || '加载单据失败')
      visible.value = false
    }
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '加载单据失败')
    visible.value = false
  } finally {
    planLoading.value = false
  }
}

function openProgress(row: Record<string, unknown>) {
  progressBusinessType.value = resolveBusinessType(row) || 'purchase_plan'
  progressBusinessId.value = resolvePlanId(row) || String(row.id ?? '')
  progressDocumentStatus.value = String(row.approval_status ?? row.status ?? '')
  const code = row.plan_code != null ? String(row.plan_code) : String(row.business_no ?? '')
  progressTitle.value = code ? `审批进度 · ${code}` : '审批进度'
  progressVisible.value = true
}

/** 行级驳回：走系统审批实例 reject */
async function rejectOne(row: Record<string, unknown>) {
  if (!isPending(row) || row.id == null) return
  const approverId = auth.user?.userId
  if (!approverId) {
    ElMessage.error('未登录或无法获取当前用户')
    return
  }
  try {
    const { value } = await ElMessageBox.prompt('请填写驳回意见', '驳回', {
      type: 'warning',
      confirmButtonText: '确认驳回',
      inputPlaceholder: '驳回意见',
      inputValue: '驳回',
      inputValidator: (v: string) => (!!v && v.trim() ? true : '请填写驳回意见')
    })
    await http.post(`/system/approval/${row.id}/reject`, {
      approverId,
      comment: String(value || '').trim()
    })
    ElMessage.success('已驳回')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel' || e === 'close') return
    if ((e as { isBizError?: boolean })?.isBizError) return
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '驳回失败')
  }
}

watch(visible, (v) => {
  if (!v) {
    planMaster.value = null
    planItems.value = []
  }
})

onMounted(async () => {
  await loadDict('approval_status')
  planTypeOptions.value = await loadDict('plan_type')
  if (!planTypeOptions.value.length) planTypeOptions.value = getCached('plan_type')
  load()
})
</script>

<style scoped>
.filter-item { width: 160px; }
.filter-own-label {
  color: var(--el-text-color-regular);
  font-size: 14px;
  white-space: nowrap;
  line-height: 32px;
}
:deep(.filter-item.filter-date) {
  width: 150px;
}
:deep(.filter-item.filter-text) {
  width: 160px;
}
:deep(.filter-item.filter-ref) {
  width: 180px;
}
.act-hint {
  margin-left: 88px;
  margin-top: 8px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.act-alert {
  margin-bottom: 8px;
}
.table-actions {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  white-space: nowrap;
}
.op-dash {
  color: var(--el-text-color-placeholder);
}
:deep(.col-op-fn.el-table__cell),
:deep(th.col-op-fn.el-table__cell) {
  padding: 0 !important;
}
:deep(.col-op-fn .cell) {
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
:deep(.el-table .cell) {
  padding-left: 14px;
  padding-right: 14px;
}
/* 勾选列：水平垂直居中，去掉左右内边距 */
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
  padding: 0 !important;
  overflow: visible;
}
/* 序号列：收紧内边距，禁止省略，保证「序号」两字完整显示 */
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
:deep(.el-table__fixed),
:deep(.el-table__fixed-right) {
  height: auto !important;
  bottom: 12px !important;
}
:deep(.col-operations) {
  background: var(--el-bg-color);
}
:deep(.col-operations .cell) {
  padding-left: 8px;
  padding-right: 8px;
  white-space: nowrap;
}
.detail-amount-summary {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
  margin-top: 6px;
  margin-bottom: 0;
  padding: 6px 12px;
  background: var(--meis-report-header-bg, #d6ebf8);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}
.detail-amount-summary__label {
  font-weight: 700;
  color: var(--el-text-color-primary);
}
.detail-amount-summary__num {
  font-weight: 700;
  color: var(--el-color-danger);
  font-style: normal;
}
.approval-view-files {
  margin-top: 10px;
  margin-bottom: 8px;
  flex-shrink: 0;
}
</style>
