<template>
  <div class="purchase-bidding-page">
    <SystemPageCard
      title="招标管理"
      :loading="loading"
      show-pager
      v-model:page="page"
      v-model:size="size"
      :total="total"
      @page-change="load"
    >
      <template #filterBar>
        <PageFilterBar hide-keyword @search="onSearch" @reset="onReset">
          <template #filters>
            <CrudListFilterField :filter="biddingNoFilter" v-model="biddingNo" @change="onSearch" />
            <CrudListFilterField :filter="orderNoFilter" v-model="orderNo" @change="onSearch" />
            <CrudListFilterField :filter="planCodeFilter" v-model="planCode" @change="onSearch" />
          </template>
          <template #ownRow>
            <span class="filter-own-label">日期:</span>
            <CrudListFilterField :filter="dateFromFilter" v-model="dateFrom" @change="onSearch" />
            <CrudListFilterField :filter="dateToFilter" v-model="dateTo" @change="onSearch" />
            <CrudListFilterField :filter="deptFilter" v-model="deptId" @change="onSearch" />
            <CrudListFilterField :filter="deviceNameFilter" v-model="deviceName" @change="onSearch" />
            <el-select
              v-model="biddingStatusFilter"
              placeholder="招标状态"
              clearable
              class="filter-item"
              @change="onSearch"
            >
              <el-option label="已招标" value="passed" />
              <el-option label="未招标" value="pending" />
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
        @selection-change="onSelectionChange"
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
        <el-table-column prop="bidding_no" label="单号" min-width="150" show-overflow-tooltip header-align="center" />
        <el-table-column prop="device_name" label="设备名称" min-width="160" show-overflow-tooltip header-align="center" />
        <el-table-column prop="license_handle_status" label="配置许可" width="110" align="center" header-align="center">
          <template #default="{ row }">
            {{ licenseStatusText(row) }}
          </template>
        </el-table-column>
        <el-table-column prop="dept_name" label="申请科室" min-width="140" show-overflow-tooltip header-align="center" />
        <el-table-column prop="order_no" label="订单号" min-width="150" show-overflow-tooltip header-align="center" />
        <el-table-column prop="plan_code" label="计划单号" min-width="140" show-overflow-tooltip header-align="center" />
        <el-table-column prop="specification" label="规格型号" min-width="160" show-overflow-tooltip header-align="center" />
        <el-table-column prop="quantity" label="数量" width="100" align="center" header-align="center">
          <template #default="{ row }">
            <TableCellValue :field="qtyField" :value="row.quantity" />
          </template>
        </el-table-column>
        <el-table-column prop="total_price" label="总金额" min-width="120" align="center" header-align="center">
          <template #default="{ row }">
            <TableCellValue :field="totalField" :value="row.total_price" />
          </template>
        </el-table-column>
        <el-table-column prop="bidding_status" label="招标状态" width="110" min-width="110" align="center" header-align="center">
          <template #default="{ row }">
            {{ biddingStatusText(row) }}
          </template>
        </el-table-column>
        <el-table-column label="制单途径" width="100" align="center" header-align="center">
          <template #default="{ row }">
            {{ resolveCodedLabel({ dictType: 'execution_channel', value: row.create_channel }) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="240" fixed="right" align="center" header-align="center" class-name="col-operations">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button link type="primary" @click="openBidView(row)">查看</el-button>
              <el-button link type="primary" @click="openBid(row)">招标</el-button>
              <el-button
                v-if="!isBiddingReviewed(row)"
                link
                type="primary"
                @click="openBiddingReview(row)"
              >
                招标审核
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </SystemPageCard>

    <AppModal v-model="bidVisible" :title="bidReadonly ? '招标 查看' : '招标'" size="xl">
      <div class="bid-split">
        <div class="bid-left">
          <div class="bid-panel-title">产品明细</div>
          <div class="bid-panel-scroll">
            <el-table :data="bidLeftRows" border size="small" class="bid-left-table" style="width: 860px">
              <el-table-column type="index" label="序号" width="52" align="center" />
              <el-table-column prop="device_name" label="设备名称" min-width="140" show-overflow-tooltip />
              <el-table-column prop="dept_name" label="申请科室" min-width="120" show-overflow-tooltip />
              <el-table-column prop="specification" label="规格型号" min-width="140" show-overflow-tooltip />
              <el-table-column prop="quantity" label="数量" width="90" align="right">
                <template #default="{ row }">
                  <TableCellValue :field="qtyField" :value="row.quantity" />
                </template>
              </el-table-column>
              <el-table-column prop="total_price" label="总金额" width="120" align="right">
                <template #default="{ row }">
                  <TableCellValue :field="totalField" :value="row.total_price" />
                </template>
              </el-table-column>
              <el-table-column label="台账" width="140" align="center">
                <template #default="{ row }">
                  <PurchaseItemDeviceLink
                    v-if="row.id"
                    :item-id="String(row.id)"
                    item-entity-type="purchase_plan_item"
                    :readonly="bidReadonly"
                  />
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>
        <div class="bid-right">
          <div class="bid-panel-head">
            <div class="bid-panel-title">供应商信息</div>
            <el-button v-if="!bidReadonly" type="primary" link @click="addSupplierRow">新增行</el-button>
          </div>
          <div class="bid-panel-scroll">
            <el-table :data="supplierRows" border size="small" class="bid-supplier-table" style="width: 1380px">
              <el-table-column label="中标" width="64" align="center" fixed="left">
                <template #default="{ row }">
                  <el-radio
                    :model-value="winnerKey"
                    :value="row._key"
                    :disabled="bidReadonly"
                    @change="() => setWinner(row._key)"
                  />
                </template>
              </el-table-column>
              <el-table-column type="index" label="序号" width="52" align="center" />
              <el-table-column label="供应商名称" min-width="180">
                <template #default="{ row }">
                  <el-select
                    :model-value="supplierSelectValue(row)"
                    filterable
                    allow-create
                    default-first-option
                    clearable
                    :disabled="bidReadonly"
                    placeholder="编码 名称，可录入"
                    style="width: 100%"
                    @change="(v: string | number | boolean | undefined) => onSupplierChange(row, v)"
                  >
                    <el-option
                      v-for="s in supplierOptionsFor(row)"
                      :key="s.id"
                      :label="s.label"
                      :value="s.id"
                    />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="联系人" width="110" show-overflow-tooltip>
                <template #default="{ row }">{{ row.contact_person || '-' }}</template>
              </el-table-column>
              <el-table-column label="联系电话" width="130" show-overflow-tooltip>
                <template #default="{ row }">{{ row.contact_phone || '-' }}</template>
              </el-table-column>
              <el-table-column label="品牌" width="110">
                <template #default="{ row }">
                  <el-input v-model="row.brand" placeholder="品牌" :disabled="bidReadonly" />
                </template>
              </el-table-column>
              <el-table-column label="规格型号" min-width="120">
                <template #default="{ row }">
                  <el-input v-model="row.specification" placeholder="规格型号" :disabled="bidReadonly" />
                </template>
              </el-table-column>
              <el-table-column label="最终金额" width="120">
                <template #default="{ row }">
                  <el-input v-model="row.final_amount" placeholder="最终金额" :disabled="bidReadonly" />
                </template>
              </el-table-column>
              <el-table-column label="质保期" width="100">
                <template #default="{ row }">
                  <el-input v-model="row.warranty_period" placeholder="质保期" :disabled="bidReadonly" />
                </template>
              </el-table-column>
              <el-table-column label="优惠条款" min-width="140">
                <template #default="{ row }">
                  <el-input v-model="row.preferential_terms" placeholder="优惠条款" :disabled="bidReadonly" />
                </template>
              </el-table-column>
              <el-table-column label="投标信息" width="140" align="center">
                <template #default="{ row }">
                  <div class="bid-file-cell">
                    <el-upload
                      v-if="!bidReadonly"
                      :show-file-list="false"
                      :http-request="(opt: UploadRequestOptions) => onBidUpload(row, opt)"
                    >
                      <el-button link type="primary" :loading="row._uploading">上传</el-button>
                    </el-upload>
                    <el-button
                      v-if="row.bid_doc_url"
                      link
                      type="primary"
                      :loading="row._downloading"
                      @click="onBidDownload(row)"
                    >
                      下载
                    </el-button>
                  </div>
                </template>
              </el-table-column>
              <el-table-column v-if="!bidReadonly" label="操作" width="70" align="center" fixed="right">
                <template #default="{ row, $index }">
                  <el-button link type="danger" @click="removeSupplierRow(row, $index)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </div>
      <div v-if="bidRow?.id" class="bid-files">
        <div class="bid-panel-title">过程附件</div>
        <BizDocFilesPanel
          entity-type="purchase_bidding"
          :entity-id="String(bidRow.id)"
          :biz-no="String(bidRow.bidding_no || '')"
          :readonly="bidReadonly"
        />
      </div>
      <template #footer>
        <el-button @click="bidVisible = false">{{ bidReadonly ? '关闭' : '取消' }}</el-button>
        <el-button v-if="!bidReadonly" type="primary" :loading="bidSubmitting" @click="submitBid">
          确认
        </el-button>
      </template>
    </AppModal>

    <AppModal v-model="biddingReviewVisible" title="招标审核" size="sm">
      <el-form label-width="110px">
        <el-form-item label="单号">
          <span>{{ biddingReviewRow?.bidding_no || '-' }}</span>
        </el-form-item>
        <el-form-item label="审核结果" required>
          <el-radio-group v-model="biddingReviewResult" @change="onBiddingReviewResultChange">
            <el-radio value="passed">招标通过</el-radio>
            <el-radio value="rejected">招标未通过</el-radio>
            <el-radio value="failed_bid">流标</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="招标建议" required>
          <el-input
            v-model="biddingReviewComment"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            placeholder="请填写招标建议"
          />
        </el-form-item>
        <el-form-item v-if="biddingReviewResult === 'failed_bid' || biddingReviewResult === 'rejected'" label="再招">
          <el-checkbox v-model="openNewAttempt">同一采购过程再开一轮招标（流标或未通过后）</el-checkbox>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="biddingReviewVisible = false">取消</el-button>
        <el-button type="primary" :loading="biddingReviewSubmitting" @click="submitBiddingReview">
          确认
        </el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { Download } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { TableInstance, UploadRequestOptions } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import CrudListFilterField from '@/components/CrudListFilterField.vue'
import TableCellValue from '@/components/table/TableCellValue.vue'
import AppModal from '@/components/AppModal.vue'
import BizDocFilesPanel from '@/components/biz/BizDocFilesPanel.vue'
import PurchaseItemDeviceLink from '@/components/purchase/PurchaseItemDeviceLink.vue'
import type { FieldSchema } from '@/config/pageSchemas'
import type { ListFilter } from '@/config/pageRegistry'
import { useCrossPageSelection } from '@/composables/useCrossPageSelection'
import { promptListActionScope } from '@/composables/useListActionScope'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import { downloadApiFile } from '@/utils/fileDownload'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

type SupplierOption = {
  id: string
  label: string
  supplier_name: string
  contact_person: string
  contact_phone: string
}

type SupplierRow = {
  _key: string
  id?: string
  supplier_id: string
  supplier_name: string
  contact_person: string
  contact_phone: string
  brand: string
  specification: string
  final_amount: string
  warranty_period: string
  preferential_terms: string
  bid_doc_url: string
  is_winner: boolean
  _uploading?: boolean
  _downloading?: boolean
}

const { selectedCount, selectedIds, syncFromTable, clearAll } = useCrossPageSelection()

const loading = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const biddingNo = ref('')
const orderNo = ref('')
const planCode = ref('')
const deptId = ref<string | string[] | undefined>()
const deviceName = ref('')
const dateFrom = ref<string | undefined>()
const dateTo = ref<string | undefined>()
const biddingStatusFilter = ref<string | undefined>()
const tableRef = ref<TableInstance>()
const selectedRowMap = ref<Map<string, Record<string, unknown>>>(new Map())
const tableHeight = useSystemTableHeight()

const biddingNoFilter: ListFilter = { key: 'bidding_no', label: '单号', type: 'text' }
const orderNoFilter: ListFilter = { key: 'order_no', label: '订单号', type: 'text' }
const planCodeFilter: ListFilter = { key: 'plan_code', label: '计划单号', type: 'text' }
const deptFilter: ListFilter = { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true }
const deviceNameFilter: ListFilter = { key: 'device_name', label: '设备名称', type: 'text' }
const dateFromFilter: ListFilter = { key: 'dateFrom', label: '自', type: 'date' }
const dateToFilter: ListFilter = { key: 'dateTo', label: '至', type: 'date' }

watch(tableHeight, () => {
  nextTick(() => tableRef.value?.doLayout?.())
})

const bidVisible = ref(false)
const bidSubmitting = ref(false)
const bidRow = ref<Record<string, unknown> | null>(null)
const supplierRows = ref<SupplierRow[]>([])
const supplierOptions = ref<SupplierOption[]>([])
const winnerKey = ref('')

const biddingReviewVisible = ref(false)
const biddingReviewSubmitting = ref(false)
const biddingReviewRow = ref<Record<string, unknown> | null>(null)
const biddingReviewResult = ref<'passed' | 'rejected' | 'failed_bid'>('passed')
const biddingReviewComment = ref('招标通过')
const openNewAttempt = ref(true)

const qtyField: FieldSchema = { prop: 'quantity', label: '数量', type: 'number', align: 'center' }
const totalField: FieldSchema = { prop: 'total_price', label: '总金额', type: 'number', align: 'center' }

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
    bidding_no: biddingNo.value.trim() || undefined,
    order_no: orderNo.value.trim() || undefined,
    plan_code: planCode.value.trim() || undefined,
    dept_id: csvParam(deptId.value),
    device_name: deviceName.value.trim() || undefined,
    dateFrom: dateFrom.value || undefined,
    dateTo: dateTo.value || undefined,
    bidding_status: biddingStatusFilter.value || undefined,
    ...extra
  }
}

const bidLeftRows = computed(() => (bidRow.value ? [bidRow.value] : []))
const bidViewOnly = ref(false)
const bidReadonly = computed(() => bidViewOnly.value || isBiddingReviewed(bidRow.value))

function isBiddingReviewed(row: Record<string, unknown> | null | undefined) {
  if (!row) return false
  return row.bidding_reviewed_at != null && String(row.bidding_reviewed_at).trim() !== ''
}

function biddingStatusText(row: Record<string, unknown>) {
  const raw =
    row.bidding_status != null && String(row.bidding_status).trim() !== ''
      ? row.bidding_status
      : row.bidding_review_result === 'passed'
        ? 'passed'
        : 'pending'
  return resolveCodedLabel({ dictType: 'bidding_status', value: raw })
}

let supplierKeySeq = 0
function nextSupplierKey() {
  supplierKeySeq += 1
  return `s-${supplierKeySeq}`
}

function emptySupplier(): SupplierRow {
  return {
    _key: nextSupplierKey(),
    supplier_id: '',
    supplier_name: '',
    contact_person: '',
    contact_phone: '',
    brand: '',
    specification: '',
    final_amount: '',
    warranty_period: '',
    preferential_terms: '',
    bid_doc_url: '',
    is_winner: false
  }
}

function setWinner(key: string) {
  if (bidReadonly.value) return
  winnerKey.value = key
  for (const r of supplierRows.value) {
    r.is_winner = r._key === key
  }
}

function supplierSelectValue(row: SupplierRow) {
  return row.supplier_id || row.supplier_name || undefined
}

function supplierOptionsFor(row: SupplierRow) {
  const name = row.supplier_name.trim()
  if (!row.supplier_id && name && !supplierOptions.value.some((s) => s.supplier_name.trim() === name)) {
    return [
      ...supplierOptions.value,
      {
        id: name,
        label: name,
        supplier_name: name,
        contact_person: '',
        contact_phone: ''
      }
    ]
  }
  return supplierOptions.value
}

function onSupplierChange(row: SupplierRow, raw: string | number | boolean | undefined) {
  const value = raw == null || raw === false ? '' : String(raw).trim()
  const found = supplierOptions.value.find((s) => s.id === value)
  if (found) {
    row.supplier_id = found.id
    row.supplier_name = found.supplier_name
    row.contact_person = found.contact_person
    row.contact_phone = found.contact_phone
    return
  }
  row.supplier_id = ''
  row.supplier_name = value
  if (!value) {
    row.contact_person = ''
    row.contact_phone = ''
  }
}

async function loadSupplierOptions() {
  const { data } = await http.get('/system/supplier/list', { params: { limit: 500 } })
  const list = (data.data?.records ?? data.data ?? []) as Record<string, unknown>[]
  supplierOptions.value = list
    .filter((r) => r.id != null)
    .map((r) => {
      const name = String(r.supplier_name ?? '')
      const code = r.supplier_code != null ? String(r.supplier_code) : ''
      return {
        id: String(r.id),
        label: code ? `${code} ${name}` : name,
        supplier_name: name,
        contact_person: String(r.contact_person ?? ''),
        contact_phone: String(r.contact_phone ?? '')
      }
    })
}

async function onBidUpload(row: SupplierRow, options: UploadRequestOptions) {
  row._uploading = true
  try {
    const form = new FormData()
    form.append('file', options.file as File)
    const { data } = await http.post('/file/upload', form, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
    if (data.code !== 0 || !data.data?.url) {
      ElMessage.error(data.message || '上传失败')
      return
    }
    row.bid_doc_url = String(data.data.url)
    ElMessage.success('上传成功')
  } catch {
    ElMessage.error('上传失败')
  } finally {
    row._uploading = false
  }
}

async function onBidDownload(row: SupplierRow) {
  if (!row.bid_doc_url) return
  row._downloading = true
  try {
    const name = row.supplier_name ? `${row.supplier_name}_投标信息` : '投标信息'
    await downloadApiFile(row.bid_doc_url, name)
  } catch (e: unknown) {
    const msg = e instanceof Error ? e.message : '下载失败'
    ElMessage.error(msg || '下载失败')
  } finally {
    row._downloading = false
  }
}

function rowSerial(index: number) {
  return (page.value - 1) * size.value + index + 1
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
    const { data } = await http.get('/purchase/bidding/page', {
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
  biddingNo.value = ''
  orderNo.value = ''
  planCode.value = ''
  deptId.value = undefined
  deviceName.value = ''
  dateFrom.value = undefined
  dateTo.value = undefined
  biddingStatusFilter.value = undefined
  onSearch()
}

function isLargeBidRow(row: Record<string, unknown>) {
  const flag = row.is_large_equipment
  if (flag === true || flag === 1 || flag === '1' || flag === 'true') return true
  return row.large_equipment_class != null && String(row.large_equipment_class).trim() !== ''
}

function licenseStatusText(row: Record<string, unknown>) {
  if (!isLargeBidRow(row)) return '—'
  return resolveCodedLabel({ dictType: 'license_handle_status', value: row.license_handle_status || 'pending' })
}

function licenseGapText(row: Record<string, unknown>) {
  if (!isLargeBidRow(row)) return ''
  const status = String(row.license_handle_status || 'pending')
  const name = String(row.device_name || '未命名设备')
  const until = String(row.license_valid_until || '').slice(0, 10)
  const today = new Date().toISOString().slice(0, 10)
  if (status === 'certified' && until && until < today) {
    return `设备「${name}」为大型设备，配置许可有效期已过（${until}），进入招标仅预警`
  }
  if (status === 'certified') return ''
  const label = resolveCodedLabel({ dictType: 'license_handle_status', value: status })
  return `设备「${name}」为大型设备，配置许可当前为「${label}」，进入招标仅预警`
}

async function showApiWarnings(data: { warnings?: string[] }) {
  const warnings = Array.isArray(data?.warnings) ? data.warnings : []
  if (!warnings.length) return
  await ElMessageBox.alert(warnings.join('\n'), '配置许可预警', { type: 'warning' })
}

async function openBidView(row: Record<string, unknown>) {
  await openBid(row, true)
}

async function openBid(row: Record<string, unknown>, viewOnly = false) {
  if (!row.id) return
  bidViewOnly.value = viewOnly
  const gap = licenseGapText(row)
  if (gap) ElMessage.warning(gap)
  bidRow.value = row
  bidVisible.value = true
  supplierRows.value = []
  winnerKey.value = ''
  try {
    await loadSupplierOptions()
    const { data } = await http.get(`/purchase/bidding/approved-items/${row.id}/suppliers`)
    const list = (data.data ?? []) as Record<string, unknown>[]
    if (list.length) {
      supplierRows.value = list.map((r) => {
        const key = nextSupplierKey()
        const winner = r.is_winner === true || r.is_winner === 'true' || r.is_winner === 1
        if (winner) winnerKey.value = key
        return {
          _key: key,
          id: r.id != null ? String(r.id) : undefined,
          supplier_id: r.supplier_id != null ? String(r.supplier_id) : '',
          supplier_name: String(r.supplier_name ?? ''),
          contact_person: String(r.contact_person ?? ''),
          contact_phone: String(r.contact_phone ?? ''),
          brand: String(r.brand ?? ''),
          specification: String(r.specification ?? ''),
          final_amount: r.final_amount == null ? '' : String(r.final_amount),
          warranty_period: String(r.warranty_period ?? ''),
          preferential_terms: String(r.preferential_terms ?? ''),
          bid_doc_url: String(r.bid_doc_url ?? ''),
          is_winner: winner
        }
      })
    } else {
      supplierRows.value = [emptySupplier()]
    }
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载供应商明细失败')
    bidVisible.value = false
  }
}

function addSupplierRow() {
  if (bidReadonly.value) return
  supplierRows.value.push(emptySupplier())
}

function removeSupplierRow(row: SupplierRow, index: number) {
  if (bidReadonly.value) return
  supplierRows.value.splice(index, 1)
  if (winnerKey.value === row._key) winnerKey.value = ''
  if (!supplierRows.value.length) {
    supplierRows.value.push(emptySupplier())
  }
}

async function submitBid() {
  const row = bidRow.value
  if (!row?.id) return
  if (isBiddingReviewed(row)) {
    ElMessage.warning('该明细已招标审核，不能修改供应商')
    return
  }
  const items = supplierRows.value
    .map((r) => ({
      supplier_id: r.supplier_id || null,
      supplier_name: r.supplier_name.trim(),
      contact_person: r.contact_person.trim(),
      contact_phone: r.contact_phone.trim(),
      brand: r.brand.trim(),
      specification: r.specification.trim(),
      final_amount: r.final_amount.trim(),
      warranty_period: r.warranty_period.trim(),
      preferential_terms: r.preferential_terms.trim(),
      bid_doc_url: r.bid_doc_url.trim(),
      is_winner: r._key === winnerKey.value
    }))
    .filter((r) => r.supplier_id || r.supplier_name)
  if (items.some((r) => !r.supplier_id && !r.supplier_name)) {
    ElMessage.warning('请选择或录入供应商')
    return
  }
  for (const it of items) {
    if (it.final_amount && Number.isNaN(Number(it.final_amount))) {
      ElMessage.warning('最终金额须为数字')
      return
    }
  }
  const winners = items.filter((r) => r.is_winner)
  if (winners.length > 1) {
    ElMessage.warning('同一明细只能选择一个中标供应商')
    return
  }
  bidSubmitting.value = true
  try {
    const { data } = await http.put(`/purchase/bidding/approved-items/${row.id}/suppliers`, { items })
    ElMessage.success('招标供应商已保存')
    await showApiWarnings(data)
    bidVisible.value = false
    load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '保存失败')
  } finally {
    bidSubmitting.value = false
  }
}

function onBiddingReviewResultChange(result: 'passed' | 'rejected' | 'failed_bid') {
  const defaults = { passed: '招标通过', rejected: '招标未通过', failed_bid: '流标' }
  const cur = biddingReviewComment.value.trim()
  if (!cur || Object.values(defaults).includes(cur)) {
    biddingReviewComment.value = defaults[result]
  }
}

async function openBiddingReview(row: Record<string, unknown>) {
  if (!row.id) return
  if (isBiddingReviewed(row)) {
    ElMessage.warning('该明细已招标审核，不能重复审核')
    return
  }
  const gap = licenseGapText(row)
  if (gap) ElMessage.warning(gap)
  biddingReviewRow.value = row
  biddingReviewResult.value = 'passed'
  biddingReviewComment.value = '招标通过'
  openNewAttempt.value = true
  biddingReviewVisible.value = true
}

async function submitBiddingReview() {
  const row = biddingReviewRow.value
  if (!row?.id) return
  if (!biddingReviewComment.value.trim()) {
    ElMessage.warning('请填写招标建议')
    return
  }
  biddingReviewSubmitting.value = true
  try {
    if (biddingReviewResult.value === 'passed') {
      const { data: suppliersRes } = await http.get(`/purchase/bidding/approved-items/${row.id}/suppliers`)
      const list = (suppliersRes.data ?? []) as Record<string, unknown>[]
      if (!list.length) {
        ElMessage.warning('请先维护招标供应商后再招标审核')
        return
      }
      const winners = list.filter(
        (r) => r.is_winner === true || r.is_winner === 'true' || r.is_winner === 1
      )
      if (!winners.length) {
        ElMessage.warning('请先选定中标供应商后再招标审核')
        return
      }
    }
    const { data } = await http.post(`/purchase/bidding/approved-items/${row.id}/bidding-review`, {
      result: biddingReviewResult.value,
      comment: biddingReviewComment.value.trim(),
      open_new_attempt: openNewAttempt.value,
      client: 'web'
    })
    const saved = data.data ?? {}
    Object.assign(row, saved)
    ElMessage.success('招标审核已保存')
    await showApiWarnings(data)
    biddingReviewVisible.value = false
    load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '招标审核失败')
  } finally {
    biddingReviewSubmitting.value = false
  }
}

async function exportCsv() {
  const scope = await promptListActionScope(selectedCount.value, '导出')
  if (!scope) return
  try {
    let list: Record<string, unknown>[] = []
    if (scope === 'selected') {
      list = selectedIds()
        .map((id) => selectedRowMap.value.get(id))
        .filter((r): r is Record<string, unknown> => !!r)
    } else {
      const { data } = await http.get('/purchase/bidding/page', {
        params: listQueryParams({ page: 1, size: 5000 })
      })
      list = (data.data?.records ?? []) as Record<string, unknown>[]
    }
    const headers = [
      '单号',
      '设备名称',
      '申请科室',
      '订单号',
      '计划单号',
      '规格型号',
      '数量',
      '总金额',
      '招标状态'
    ]
    const lines = [headers.join(',')]
    for (const r of list) {
      const cells = [
        r.bidding_no,
        r.device_name,
        r.dept_name,
        r.order_no,
        r.plan_code,
        r.specification,
        r.quantity,
        r.total_price,
        biddingStatusText(r)
      ].map((v) => {
        const s = v == null ? '' : String(v).replace(/"/g, '""')
        return `"${s}"`
      })
      lines.push(cells.join(','))
    }
    const blob = new Blob(['\uFEFF' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `招标管理_${new Date().toISOString().slice(0, 10)}.csv`
    a.click()
    URL.revokeObjectURL(url)
    ElMessage.success(`已导出 ${list.length} 条`)
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '导出失败')
  }
}

onMounted(() => {
  load()
})
</script>

<style scoped>
.filter-item {
  width: 160px;
}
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
:deep(.el-table .cell) {
  padding-left: 14px;
  padding-right: 14px;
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
  padding: 0 !important;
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
:deep(.el-table__fixed),
:deep(.el-table__fixed-right) {
  height: auto !important;
  bottom: 12px !important;
}
:deep(.col-operations .cell) {
  padding-left: 8px;
  padding-right: 8px;
  white-space: nowrap;
}
.table-actions {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  white-space: nowrap;
}
.bid-files {
  margin-top: 12px;
}
.bid-split {
  display: grid;
  grid-template-columns: minmax(280px, 38%) minmax(420px, 1fr);
  gap: 16px;
  align-items: stretch;
  min-height: 480px;
}
.bid-left,
.bid-right {
  min-width: 0;
  display: flex;
  flex-direction: column;
  height: 480px;
  max-height: 62vh;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  padding: 12px;
  background: var(--el-bg-color);
}
.bid-panel-title {
  font-weight: 600;
  margin-bottom: 8px;
  flex-shrink: 0;
}
.bid-panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  flex-shrink: 0;
}
.bid-panel-head .bid-panel-title {
  margin-bottom: 0;
}
.bid-panel-scroll {
  flex: 1;
  min-height: 0;
  overflow-x: scroll;
  overflow-y: auto;
  /* 始终预留滚动条槽位，避免悬停才出现 */
  scrollbar-gutter: stable both-edges;
}
.bid-panel-scroll::-webkit-scrollbar {
  height: 12px;
  width: 12px;
}
.bid-panel-scroll::-webkit-scrollbar-thumb {
  background: #c0c4cc;
  border-radius: 6px;
  border: 2px solid #f0f2f5;
}
.bid-panel-scroll::-webkit-scrollbar-track {
  background: #f0f2f5;
  border-radius: 6px;
}
.bid-panel-scroll {
  scrollbar-width: thin;
  scrollbar-color: #c0c4cc #f0f2f5;
}
.bid-left-table,
.bid-supplier-table {
  width: max-content;
  min-width: 100%;
}
.bid-file-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-wrap: nowrap;
}
@media (max-width: 1100px) {
  .bid-split {
    grid-template-columns: 1fr;
  }
  .bid-left,
  .bid-right {
    height: 360px;
  }
}
</style>
