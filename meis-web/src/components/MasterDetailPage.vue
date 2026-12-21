<template>
  <div class="master-detail-page">
    <CrudPage
      ref="crudRef"
      :config="config"
      detail-mode
      enable-view
      :hide-add="hideAdd"
      :can-edit="canEditRow"
      :can-delete="canDeleteRow"
      :operation-column-width="operationColumnWidth"
      :hide-operation-column="hideOperationColumn"
      @detail="(row) => openDetail(row, 'edit')"
      @view="(row) => openDetail(row, 'view')"
      @add="openCreate"
    >
      <template v-if="$slots['actions-after']" #actions-after>
        <slot
          name="actions-after"
          :master="master"
          :reload="reloadList"
          :selected-id="selectedId"
          :get-selected-rows="getSelectedRows"
        />
      </template>
      <template v-if="(showApproval && showApprovalToolbar) || $slots['table-bar-after-add']" #table-bar-after-add>
        <el-button
          v-if="showApproval && showApprovalToolbar"
          type="primary"
          :icon="Upload"
          :loading="submitting"
          :disabled="saving"
          @click="submitApproval"
        >
          提交
        </el-button>
        <el-button
          v-if="showApproval && showApprovalToolbar"
          :icon="RefreshLeft"
          :loading="withdrawing"
          :disabled="saving || submitting"
          @click="withdrawApproval"
        >
          撤回审批
        </el-button>
        <slot
          name="table-bar-after-add"
          :master="master"
          :reload="reloadList"
          :get-selected-rows="getSelectedRows"
        />
      </template>
      <template #toolbar-extra>
        <slot name="toolbar-extra" :master="master" :reload="reloadList" :get-selected-rows="getSelectedRows" />
      </template>
      <template v-if="$slots['extra-columns']" #extra-columns>
        <slot name="extra-columns" />
      </template>
      <template #row-actions-before="{ row }">
        <el-button
          v-if="!hideOperationColumn && showApproval && showProgressAction(row)"
          link
          type="primary"
          @click.stop="openProgress(row)"
        >
          审批进度
        </el-button>
        <slot name="row-actions-before" :row="row" />
      </template>
      <template v-if="$slots['row-actions']" #row-actions="{ row }">
        <slot name="row-actions" :row="row" />
      </template>
    </CrudPage>

    <ApprovalProgressDrawer
      v-if="showApproval"
      v-model="progressVisible"
      :business-type="props.businessType!"
      :business-id="progressBusinessId"
      :title="progressTitle"
      :document-status="progressDocumentStatus"
    />

    <AppModal v-model="detailVisible" :title="detailModalTitle" size="xl" :before-close="confirmLeaveEditor">
      <template #header-actions>
        <slot
          name="detail-header-actions"
          :master="master"
          :items="items"
          :replace-items="replaceItems"
          :visible="detailVisible"
          :reload="reloadMaster"
          :editor-mode="editorMode"
        />
      </template>
      <template v-if="master">
        <GroupedFormFields
          :table="config.table"
          :model="master"
          :fields="displayBasicFields"
          :group-columns="config.formGroupColumns"
          :group-titles="config.formGroupTitles"
          :highlight-labels="formHighlightLabels"
          :flow="!!config.formFlowLayout"
        />
        <GroupedFormFields
          v-if="displayBudgetFields.length"
          :table="config.table"
          :model="master"
          :fields="displayBudgetFields"
          :group-columns="config.formGroupColumns"
          :group-titles="config.formGroupTitles"
          :flow="!!config.formFlowLayout"
        />
        <MasterDetailForm
          :items="items"
          :detail-title="config.detailSectionTitle ?? '明细信息'"
          :show-add-button="false"
          :show-operations="!isViewMode && !isHandleContentReadonly"
          :allow-delete="!isViewMode && !isHandleContentReadonly"
          :show-row-selection="showDetailRowSelection && !isViewMode && !isHandleContentReadonly"
          @add-item="addItem"
          @selection-change="onDetailSelectionChange"
        >
          <template #row-actions="{ row }">
            <slot
              name="detail-row-actions"
              :row="row"
              :readonly="isViewMode || isApplyConfirmed(master) || isVoided(master)"
              :reload="reloadMaster"
              :master="master"
            />
          </template>
          <template #detail-columns>
            <el-table-column
              v-for="f in displayDetailFields"
              :key="f.prop"
              :prop="f.prop"
              :label="f.label"
              :min-width="f.width ?? Math.max(120, f.label.length * 14 + 24)"
              :align="f.wrap ? 'left' : f.align ?? undefined"
              :header-align="f.wrap ? 'left' : f.align ? 'center' : undefined"
              :class-name="f.wrap ? 'col-cell-wrap' : undefined"
              :label-class-name="f.wrap ? 'col-cell-wrap' : undefined"
              :sortable="f.detailSortable || false"
              :show-overflow-tooltip="!f.wrap"
            >
              <template #header>
                <span :class="{ 'detail-col-required': f.required && !isViewMode }">{{ f.label }}</span>
              </template>
              <template #default="{ row }">
                <span v-if="f.visibleWhen && !detailFieldActive(row, f)" class="cell-muted">—</span>
                <WarehouseStockDeviceSelect
                  v-else-if="isStockSelectField(f.prop) && !isViewMode"
                  :model-value="String(row[f.prop] ?? '')"
                  :scope="isDeviceReturn ? 'dept' : 'warehouse'"
                  :warehouse-id="stockWarehouseId"
                  :dept-id="stockDeptId"
                  :mode="f.prop === 'device_name' ? 'name' : 'code'"
                  :exclude-ids="stockExcludeIds"
                  @update:model-value="(v) => (row[f.prop] = v)"
                  @select="(device) => applyWarehouseStock(row, device)"
                  @clear="() => clearWarehouseStock(row)"
                />
                <RefDisplay
                  v-else-if="f.readonly && f.linkTable"
                  :link-table="f.linkTable"
                  :value="row[f.prop]"
                />
                <TableCellValue
                  v-else-if="f.readonly || isViewMode"
                  :field="f"
                  :value="row[f.prop]"
                />
                <FieldRenderer
                  v-else-if="f.widget === 'devicePicker' || f.widget === 'repairDevicePicker' || f.linkTable || f.dictType || f.type === 'boolean' || f.type === 'date' || f.type === 'datetime' || f.type === 'file'"
                  v-model="row[f.prop]"
                  :field="f"
                  :model="row"
                  @update:model-value="() => onDetailFieldChange(row, f.prop)"
                />
                <el-input v-else-if="f.type === 'textarea'" v-model="row[f.prop]" type="textarea" :rows="2" />
                <el-input-number
                  v-else-if="f.type === 'number'"
                  v-model="row[f.prop]"
                  :min="numberMin(f)"
                  :precision="numberPrecision(f)"
                  :controls="false"
                  style="width:100%"
                  @change="() => onDetailFieldChange(row, f.prop)"
                />
                <el-input v-else v-model="row[f.prop]" />
              </template>
            </el-table-column>
          </template>
        </MasterDetailForm>
        <div v-if="showDetailAmountTotal" class="detail-amount-summary">
          <span class="detail-amount-summary__label">合计</span>
          <span class="detail-amount-summary__item"
            >数量：<em class="detail-amount-summary__num">{{ detailQuantityTotalText }}</em></span
          >
          <span class="detail-amount-summary__item"
            >金额：<em class="detail-amount-summary__num">{{ detailAmountTotalText }}</em></span
          >
        </div>
        <GroupedFormFields
          v-if="displayExtraFields.length"
          :table="config.table"
          :model="master"
          :fields="displayExtraFields"
          :group-titles="config.formGroupTitles"
          :flow="!!config.formFlowLayout"
        />
      </template>
      <template #footer>
        <el-button
          v-if="!isViewMode && !isHandleContentReadonly"
          type="primary"
          plain
          :icon="Plus"
          :disabled="saving"
          @click="addItem"
        >
          添加明细
        </el-button>
        <el-button
          v-if="!isViewMode && !isHandleContentReadonly"
          type="danger"
          plain
          :disabled="saving || selectedDetailRows.length === 0"
          @click="removeSelectedItems"
        >
          删除所选
        </el-button>
        <slot
          name="detail-toolbar-extra"
          :master="master"
          :items="items"
          :reload="reloadMaster"
          :readonly="isViewMode || isHandleContentReadonly || isApplyConfirmed(master) || isVoided(master)"
          :saving="saving"
          :creating="creating"
          :persisted="!!selectedId"
        />
        <el-button :icon="isViewMode || isHandleContentReadonly ? Close : CircleClose" :disabled="saving" @click="requestCloseDetail">
          {{ isViewMode || isHandleContentReadonly ? '关闭' : '取消' }}
        </el-button>
        <el-button
          v-if="!isViewMode && !isHandleContentReadonly"
          type="primary"
          :icon="Select"
          :loading="saving"
          @click="saveMaster"
        >
          保存
        </el-button>
        <!-- PUR-APPLY-ACCEPT-01：处理详情可受理/打回；无改明细/保存 -->
        <el-button
          v-if="canAcceptHandle"
          type="success"
          :loading="accepting"
          :disabled="saving"
          @click="acceptHandlePlan"
        >
          受理
        </el-button>
        <el-button
          v-if="canReturnHandle"
          type="danger"
          :loading="rejecting"
          :disabled="saving"
          @click="returnHandlePlan"
        >
          打回
        </el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { CircleClose, Close, Plus, RefreshLeft, Select, Upload } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FieldSchema } from '@/config/pageSchemas'
import http from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import CrudPage from './CrudPage.vue'
import MasterDetailForm from './MasterDetailForm.vue'
import FieldRenderer from './FieldRenderer.vue'
import TableCellValue from './table/TableCellValue.vue'
import RefDisplay from './form/RefDisplay.vue'
import AppModal from './AppModal.vue'
import GroupedFormFields from './form/GroupedFormFields.vue'
import WarehouseStockDeviceSelect from './form/WarehouseStockDeviceSelect.vue'
import ApprovalProgressDrawer from './ApprovalProgressDrawer.vue'
import type { PageConfig } from '@/config/pageRegistry'
import { getDetailFields, getSchema } from '@/config/pageSchemas'
import { applyHistoryRecordMode } from '@/utils/recordMode'
import { warnDeviceExpiry } from '@/utils/deviceExpiryWarn'

const props = withDefaults(
  defineProps<{
    config: PageConfig
    saveUrl: string
    businessType?: string
    /** 操作列加宽（行级多按钮时） */
    operationColumnWidth?: number
    /** 隐藏默认操作列，由 #extra-columns 功能分列（约定包 §5.7 / U.14） */
    hideOperationColumn?: boolean
    /** 隐藏工具栏新增（处理菜单） */
    hideAdd?: boolean
    /** 是否展示提交/撤回（申请菜单有；处理菜单无） */
    showApprovalToolbar?: boolean
    /**
     * 可编策略：clinical=草稿/驳回；handle=未确认未作废均可补录（PUR-APPLY-SPLIT-01）
     */
    editPolicy?: 'clinical' | 'handle'
    /** 非新建编辑态标题后缀，默认「修改」；处理菜单传「处理」 */
    detailEditTitle?: string
    beforeSave?: (ctx: {
      master: Record<string, unknown>
      items: Record<string, unknown>[]
      payload: Record<string, unknown>
    }) => Promise<Record<string, unknown> | void>
    beforeSubmit?: (row: Record<string, unknown>) => Promise<void>
  }>(),
  {
    operationColumnWidth: undefined,
    hideOperationColumn: false,
    hideAdd: false,
    showApprovalToolbar: true,
    editPolicy: 'clinical',
    detailEditTitle: undefined
  }
)

const auth = useAuthStore()
const route = useRoute()
const crudRef = ref<InstanceType<typeof CrudPage> | null>(null)
const detailVisible = ref(false)
const editorMode = ref<'edit' | 'view'>('edit')
const creating = ref(false)
const isViewMode = computed(() => editorMode.value === 'view')
/** 处理菜单：头表/明细内容只读（PUR-APPLY-ACCEPT-01），关联台账仍可写 */
const isHandleContentReadonly = computed(
  () => props.editPolicy === 'handle' && props.businessType === 'purchase_plan'
)
const detailModalTitle = computed(() => {
  if (isViewMode.value) return `${props.config.title} 查看`
  if (creating.value) return `${props.config.title} 新增`
  const editLabel = (props.detailEditTitle || '').trim() || '修改'
  return `${props.config.title} ${editLabel}`
})
const master = ref<Record<string, unknown> | null>(null)
const items = ref<Record<string, unknown>[]>([])
const selectedDetailRows = ref<Record<string, unknown>[]>([])
const editorSnapshot = ref('')
const selectedId = ref('')
const approvalInstanceId = ref('')
const saving = ref(false)
const submitting = ref(false)
const withdrawing = ref(false)
const rejecting = ref(false)
const accepting = ref(false)
const progressVisible = ref(false)
const progressBusinessId = ref('')
const progressTitle = ref('审批进度')
const progressDocumentStatus = ref('')
const showApproval = computed(() => !!props.businessType)
const detailFields = computed(() => getDetailFields(props.config.detailTable ?? `${props.config.table}_item`))
const masterFormFields = computed(() =>
  getSchema(props.config.table).filter((f) => {
    if (f.form === false) return false
    // 默认只读冗余字段不进表单；显式 form:true 的只读字段仍展示（如总金额汇总）
    if (f.readonly && f.form !== true) return false
    return true
  })
)
const basicFormFields = computed(() => masterFormFields.value.filter((f) => (f.group ?? 'other') === 'basic'))
const budgetFormFields = computed(() => masterFormFields.value.filter((f) => f.group === 'budget'))
const extraFormFields = computed(() =>
  masterFormFields.value.filter((f) => {
    const g = f.group ?? 'other'
    return g !== 'basic' && g !== 'approval' && g !== 'budget'
  })
)
const formFieldsReadonly = computed(() => isViewMode.value || isHandleContentReadonly.value)
const displayBasicFields = computed(() =>
  formFieldsReadonly.value ? basicFormFields.value.map((f) => ({ ...f, readonly: true })) : basicFormFields.value
)
const displayBudgetFields = computed(() =>
  formFieldsReadonly.value ? budgetFormFields.value.map((f) => ({ ...f, readonly: true })) : budgetFormFields.value
)
const displayExtraFields = computed(() =>
  formFieldsReadonly.value ? extraFormFields.value.map((f) => ({ ...f, readonly: true })) : extraFormFields.value
)
const displayDetailFields = computed(() => {
  const fields = formFieldsReadonly.value
    ? detailFields.value.map((f) => ({ ...f, readonly: true }))
    : detailFields.value
  return fields.filter((f) => !f.visibleWhen || items.value.some((row) => detailFieldActive(row, f)))
})
/** 明细含金额列时，表底展示数量+金额合计（采购申请等） */
const showDetailAmountTotal = computed(() => detailFields.value.some((f) => f.prop === 'total_price'))
const detailQuantityTotal = computed(() => {
  let sum = 0
  for (const row of items.value) {
    const q = toNumber(row.quantity)
    if (q != null) sum += q
  }
  return Math.round(sum)
})
const detailQuantityTotalText = computed(() =>
  detailQuantityTotal.value.toLocaleString('zh-CN', { maximumFractionDigits: 0 })
)
const detailAmountTotal = computed(() => {
  let sum = 0
  for (const row of items.value) {
    const line = toNumber(row.total_price)
    if (line != null) sum += line
  }
  return Math.round(sum * 100) / 100
})
const detailAmountTotalText = computed(() =>
  detailAmountTotal.value.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
)
/** 处理菜单：仅已提交未受理可受理/打回；已受理不可打回 */
function isSubmittedUnacceptedMaster(row: Record<string, unknown> | null) {
  if (!row) return false
  if (isApplyConfirmed(row) || isVoided(row)) return false
  if (String(row.accept_status ?? 'none') === 'accepted') return false
  return String(row.approval_status ?? '') === 'pending'
}
const canReturnHandle = computed(() => {
  if (!selectedId.value || props.editPolicy !== 'handle' || props.businessType !== 'purchase_plan') return false
  return isSubmittedUnacceptedMaster(master.value)
})
const canAcceptHandle = computed(() => {
  if (!selectedId.value || props.editPolicy !== 'handle' || props.businessType !== 'purchase_plan') return false
  return isSubmittedUnacceptedMaster(master.value)
})

const isPurchasePlanDoc = computed(() => props.config.table === 'purchase_plan')
const isGoodsReturn = computed(() => props.config.table === 'device_goods_return')
const isOutbound = computed(() => props.config.table === 'device_outbound')
const isDeviceReturn = computed(() => props.config.table === 'device_return')
const isWarehouseStockDoc = computed(() => isGoodsReturn.value || isOutbound.value)
/** 出库/退货：库房库存；退库：科室在用设备 */
const isStockSelectDoc = computed(() => isWarehouseStockDoc.value || isDeviceReturn.value)
/** 明细表序号前统一带勾选列（非查看态） */
const showDetailRowSelection = computed(() => true)
const formHighlightLabels = computed(() => {
  if (isDeviceReturn.value) {
    return ['warehouse_id', 'dept_id', 'total_amount']
  }
  if (isOutbound.value || isGoodsReturn.value) {
    return ['warehouse_id']
  }
  return ['plan_type', 'campus_id', 'dept_id', 'warehouse_id', 'total_budget', 'total_amount']
})
const stockWarehouseId = computed(() => {
  const v = master.value?.warehouse_id
  return v != null && String(v).trim() !== '' ? String(v) : ''
})
const stockDeptId = computed(() => {
  const v = master.value?.dept_id
  return v != null && String(v).trim() !== '' ? String(v) : ''
})
const stockExcludeIds = computed(() =>
  items.value.map((it) => String(it.device_id ?? '')).filter((id) => id && id !== 'undefined')
)

function isStockSelectField(prop: string) {
  return isStockSelectDoc.value && (prop === 'device_code' || prop === 'device_name')
}

function toPrice(v: unknown): number | null {
  const n = toNumber(v)
  return n
}

function idOrNull(v: unknown): string | null {
  if (v == null || String(v).trim() === '') return null
  return String(v)
}

function applyWarehouseStock(row: Record<string, unknown>, device: Record<string, unknown>) {
  row.device_id = idOrNull(device.id)
  if (isOutbound.value) {
    void warnDeviceExpiry(device.id)
  }
  row.device_code = device.device_code ?? ''
  row.device_name = device.device_name ?? ''
  row.specification = device.specification ?? device.model ?? ''
  row.model = device.model ?? ''
  row.unit = device.unit_name ?? device.unit ?? ''
  if (row.quantity == null || row.quantity === '' || Number(row.quantity) <= 0) {
    row.quantity = 1
  }
  const price = toPrice(device.original_value) ?? toPrice(device.contract_price)
  if (price != null) row.unit_price = price
  row.manufacturer_id = idOrNull(device.manufacturer_id)
  row.supplier_id = idOrNull(device.supplier_id)
  row.serial_number = device.serial_number ?? ''
  row.brand = device.brand ?? ''
  row.registration_no = device.registration_no ?? ''
  row.production_date = device.production_date ?? null
  row.has_power_tag = device.has_power_tag ?? false
  row.power_tag_code = device.power_tag_code ?? ''
  row.dept_name = device.dept_name ?? ''
  row.warehouse_name = device.warehouse_name ?? ''
  row.acceptance_date = device.acceptance_date ?? null
  row.enable_date = device.enable_date ?? null
  row.install_location = device.install_location ?? ''
  row.location_detail = device.location_detail ?? ''
  row.responsible_person_name = device.responsible_person_name ?? device.use_dept_head ?? ''
  row.manufacturer_code = device.manufacturer_code ?? ''
  row.manufacturer_name = device.manufacturer_name ?? ''
  row.supplier_code = device.supplier_code ?? ''
  row.supplier_name = device.supplier_name ?? ''
  row.device_status = device.device_status ?? ''
  row.category_id = idOrNull(device.category_id)
  row.category_name = device.category_name ?? ''
  row.asset_category_id = idOrNull(device.asset_category_id)
  row.asset_category_name = device.asset_category_name ?? ''
  row.finance_category_id = idOrNull(device.finance_category_id)
  row.finance_category_name = device.finance_category_name ?? ''
  recalcLineAmount(row)
  syncTotalBudget()
}

function clearWarehouseStock(row: Record<string, unknown>) {
  row.device_id = null
  row.device_code = ''
  row.device_name = ''
  row.specification = ''
  row.model = ''
  row.unit = ''
  row.unit_price = null
  row.total_price = null
  row.manufacturer_id = null
  row.supplier_id = null
  row.serial_number = ''
  row.brand = ''
  row.registration_no = ''
  row.production_date = null
  row.acceptance_date = null
  row.enable_date = null
  row.has_power_tag = false
  row.power_tag_code = ''
  row.dept_name = ''
  row.warehouse_name = ''
  row.install_location = ''
  row.location_detail = ''
  row.responsible_person_name = ''
  row.manufacturer_code = ''
  row.manufacturer_name = ''
  row.supplier_code = ''
  row.supplier_name = ''
  row.device_status = ''
  row.category_id = null
  row.category_name = ''
  row.asset_category_id = null
  row.asset_category_name = ''
  row.finance_category_id = null
  row.finance_category_name = ''
  syncTotalBudget()
}

function approvalStatusOf(row: Record<string, unknown> | null | undefined) {
  return String(row?.approval_status ?? 'draft')
}

function isApplyConfirmed(row: Record<string, unknown> | null | undefined) {
  return String(row?.apply_confirm_status ?? '') === 'confirmed'
}

function isVoided(row: Record<string, unknown> | null | undefined) {
  return String(row?.void_status ?? '') === 'voided'
}

function canEditRow(row: Record<string, unknown>) {
  if (isVoided(row)) return false
  if (isApplyConfirmed(row)) return false
  const st = String(row.status ?? '')
  if (st === 'completed' || st === 'issued' || st === 'returned') return false
  if (props.editPolicy === 'handle') {
    // 设备科处理：确认前可补录明细/台账关联
    return true
  }
  const s = approvalStatusOf(row)
  return s === 'draft' || s === 'rejected'
}

function canDeleteRow(row: Record<string, unknown>) {
  // 删除仍仅草稿/驳回（处理菜单也不删已提交单）
  if (isVoided(row) || isApplyConfirmed(row)) return false
  const s = approvalStatusOf(row)
  return s === 'draft' || s === 'rejected'
}

/** 未提交不显示进度；已提交（审批中/已通过/已驳回）显示 */
function showProgressAction(row: Record<string, unknown>) {
  return approvalStatusOf(row) !== 'draft'
}

function resolveTargetRow(): Record<string, unknown> | null {
  if (selectedId.value && master.value?.id && String(master.value.id) === selectedId.value) {
    return master.value
  }
  const selected = crudRef.value?.getSelectedRows?.() ?? []
  if (selected.length === 1) return selected[0]
  if (selected.length > 1) {
    ElMessage.warning('请只勾选一条单据')
    return null
  }
  if (selectedId.value) {
    return { id: selectedId.value, approval_status: master.value?.approval_status }
  }
  return null
}

function todayStr() {
  const d = new Date()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${d.getFullYear()}-${m}-${day}`
}

function applyCurrentUserDefaults(target: Record<string, unknown>) {
  if (!target.applicant_id && auth.user?.userId) {
    target.applicant_id = auth.user.userId
    target.applicant_name = auth.user.realName ?? ''
  }
  if (!target.fill_date) {
    target.fill_date = todayStr()
  }
}

function toNumber(v: unknown): number | null {
  if (v == null || v === '') return null
  const n = typeof v === 'number' ? v : Number(v)
  return Number.isFinite(n) ? n : null
}

function numberMin(f: FieldSchema): number {
  if (f.minExclusive == null) return 0
  // 数量等整数：大于 0 → 控件最小为 1
  return Number.isInteger(f.minExclusive) ? f.minExclusive + 1 : f.minExclusive
}

/** 数量类整数 0 位小数；其余金额等默认不限（跟控件） */
function numberPrecision(f: FieldSchema): number | undefined {
  if (typeof f.precision === 'number') return f.precision
  if (f.prop === 'quantity' || /_count$/i.test(f.prop)) return 0
  return undefined
}

function recalcLineAmount(row: Record<string, unknown>) {
  const qty = toNumber(row.quantity)
  const price = toNumber(row.unit_price ?? row.estimated_price)
  if (qty == null || price == null) {
    row.total_price = null
    return
  }
  row.total_price = Math.round(qty * price * 100) / 100
}

/** 主表总金额 = 明细金额合计（只读，不手工录入） */
function syncTotalBudget() {
  if (!master.value) return
  let sum = 0
  for (const row of items.value) {
    const name = row.device_name
    if (name == null || String(name).trim() === '') continue
    recalcLineAmount(row)
    const line = toNumber(row.total_price)
    if (line != null) sum += line
  }
  const rounded = Math.round(sum * 100) / 100
  master.value.total_budget = rounded
  master.value.total_amount = rounded
  const hasOccupied = masterFormFields.value.some((f) => f.prop === 'budget_occupied_amount')
  const occ = master.value.budget_occupied_amount
  if (hasOccupied && (occ == null || occ === '')) {
    master.value.budget_occupied_amount = rounded
  }
}

function detailFieldActive(row: Record<string, unknown>, f: FieldSchema) {
  const rule = f.visibleWhen
  if (!rule) return true
  for (const p of rule.anyTruthy ?? []) {
    const v = row[p]
    if (v === true || v === 1 || v === '1' || v === 'true') return true
  }
  for (const p of rule.anyNotBlank ?? []) {
    if (row[p] != null && String(row[p]).trim() !== '') return true
  }
  return false
}

const LARGE_ITEM_RULE: FieldSchema = {
  prop: '_large',
  label: '',
  visibleWhen: { anyTruthy: ['is_large_equipment'], anyNotBlank: ['large_equipment_class'] }
}

function onDetailFieldChange(row: Record<string, unknown>, prop: string) {
  if (prop === 'quantity' || prop === 'estimated_price' || prop === 'unit_price') {
    recalcLineAmount(row)
    syncTotalBudget()
  }
  if (prop === 'is_large_equipment' || prop === 'large_equipment_class') {
    const large = detailFieldActive(row, LARGE_ITEM_RULE)
    const st = String(row.license_handle_status ?? '')
    if (large) {
      if (!st || st === 'na') row.license_handle_status = 'pending'
    } else if (!st || st === 'pending') {
      row.license_handle_status = 'na'
    }
  }
}

function newClientId() {
  return globalThis.crypto?.randomUUID?.() ?? `tmp-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function defaultItem() {
  const item: Record<string, unknown> = { id: newClientId() }
  for (const f of detailFields.value) {
    if (f.prop === 'id') continue
    if (f.prop === 'quantity') {
      item.quantity = 1
    } else if (f.prop === 'total_price') {
      item.total_price = null
    } else if (f.type === 'number') {
      item[f.prop] = null
    } else if (f.type === 'boolean') {
      item[f.prop] = false
    } else {
      item[f.prop] = ''
    }
  }
  return item
}

function isBlank(v: unknown) {
  return v == null || String(v).trim() === ''
}

function validateDetailItems(rows: Record<string, unknown>[]): string | null {
  if (!rows.length) return isPurchasePlanDoc.value ? '请至少保留一条明细' : null
  for (let i = 0; i < rows.length; i++) {
    const row = rows[i]
    const line = i + 1
    if (
      detailFieldActive(row, LARGE_ITEM_RULE) &&
      String(row.license_handle_status ?? '') === 'certified' &&
      isBlank(row.config_license_no)
    ) {
      return `第 ${line} 行已获证，请填写配置许可证号`
    }
    for (const f of detailFields.value) {
      if (!f.required) continue
      if (f.visibleWhen && !detailFieldActive(row, f)) continue
      const v = row[f.prop]
      if (f.type === 'number') {
        const n = toNumber(v)
        if (n == null) return `第 ${line} 行请填写${f.label}`
        if (f.minExclusive != null && !(n > f.minExclusive)) {
          return `第 ${line} 行${f.label}须大于 ${f.minExclusive}`
        }
      } else if (isBlank(v)) {
        return `第 ${line} 行请填写${f.label}`
      }
    }
  }
  return null
}

async function loadApprovalState() {
  approvalInstanceId.value = ''
  if (!selectedId.value || !props.businessType) return
  const { data } = await http.get('/system/approval/business', {
    params: { businessType: props.businessType, businessId: selectedId.value }
  })
  if (data.data?.id && data.data?.status === 'pending') {
    approvalInstanceId.value = String(data.data.id)
  }
}

async function openDetail(row: Record<string, unknown>, mode: 'edit' | 'view' = 'edit') {
  const id = row?.id != null ? String(row.id).trim() : ''
  if (!id) {
    ElMessage.warning('单据无效')
    return
  }
  editorMode.value = mode
  creating.value = false
  selectedId.value = id
  try {
    const { data } = await http.get(`${props.saveUrl}/${id}`)
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '加载单据失败')
      return
    }
    const plan = (data.data ?? {}) as Record<string, unknown>
    if (mode === 'edit') applyCurrentUserDefaults(plan)
    master.value = plan
    items.value = ((data.data?.items as Record<string, unknown>[]) ?? []).map((it) => {
      const rowItem = { ...it }
      recalcLineAmount(rowItem)
      return rowItem
    })
    syncTotalBudget()
    selectedDetailRows.value = []
    detailVisible.value = true
    await loadApprovalState()
    await markEditorClean()
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '加载单据失败')
  }
}

async function openCreate() {
  editorMode.value = 'edit'
  creating.value = true
  selectedId.value = ''
  approvalInstanceId.value = ''
  const defaults: Record<string, unknown> = {
    id: newClientId(),
    approval_status: 'draft',
    is_active: true
  }
  for (const f of masterFormFields.value) {
    if (defaults[f.prop] !== undefined) continue
    defaults[f.prop] = f.type === 'number' ? undefined : f.type === 'boolean' ? false : ''
  }
  applyCurrentUserDefaults(defaults)
  if (props.config.table === 'purchase_plan') {
    // 计划年度默认当前自然年；计划编号由后端按 CG-日期+流水生成
    defaults.plan_year = new Date().getFullYear()
    defaults.in_annual_budget = 'unknown'
    try {
      const { data } = await http.get(`${props.saveUrl}/next-code`)
      if (data.data?.plan_code) defaults.plan_code = data.data.plan_code
      if (data.data?.plan_year != null) defaults.plan_year = data.data.plan_year
    } catch {
      // 编号接口失败时仍可打开表单，保存时后端会兜底生成
    }
    defaults.budget_year = defaults.plan_year
  }
  if (props.config.table === 'device_entry') {
    defaults.entry_date = todayStr()
    defaults.entry_type = 'purchase'
    defaults.status = 'draft'
    defaults.approval_status = 'draft'
    try {
      const { data } = await http.get(`${props.saveUrl}/next-no`)
      if (data.data?.entry_no) defaults.entry_no = data.data.entry_no
    } catch {
      // 编号接口失败时仍可打开表单，保存时后端会兜底生成
    }
    try {
      const { data } = await http.get('/system/warehouse/list', { params: { limit: 50 } })
      const rows = (data.data?.records ?? data.data ?? []) as Record<string, unknown>[]
      const first = rows.find((r) => r.is_active !== false && r.id != null)
      if (first?.id != null) defaults.warehouse_id = String(first.id)
    } catch {
      // 仓库列表失败时仍可打开表单，保存时必填校验会提示
    }
  }
  if (props.config.table === 'device_goods_return') {
    defaults.return_date = todayStr()
    defaults.created_at = todayStr()
    defaults.status = 'draft'
    defaults.doc_status = 'draft'
    defaults.approval_status = 'draft'
    if (auth.user?.realName) defaults.created_by_name = auth.user.realName
    else if (auth.user?.username) defaults.created_by_name = auth.user.username
    try {
      const { data } = await http.get(`${props.saveUrl}/next-no`)
      if (data.data?.return_no) defaults.return_no = data.data.return_no
    } catch {
      // 编号接口失败时仍可打开表单，保存时后端会兜底生成
    }
    try {
      const { data } = await http.get('/system/warehouse/list', { params: { limit: 50 } })
      const rows = (data.data?.records ?? data.data ?? []) as Record<string, unknown>[]
      const first = rows.find((r) => r.is_active !== false && r.id != null)
      if (first?.id != null) defaults.warehouse_id = String(first.id)
    } catch {
      // 仓库列表失败时仍可打开表单
    }
  }
  if (props.config.table === 'device_outbound') {
    defaults.outbound_date = todayStr()
    defaults.status = 'draft'
    defaults.doc_status = 'draft'
    defaults.approval_status = 'draft'
    if (auth.user?.realName) defaults.created_by_name = auth.user.realName
    else if (auth.user?.username) defaults.created_by_name = auth.user.username
    try {
      const { data } = await http.get(`${props.saveUrl}/next-no`)
      if (data.data?.outbound_no) defaults.outbound_no = data.data.outbound_no
    } catch {
      // 编号接口失败时仍可打开表单，保存时后端会兜底生成
    }
    try {
      const { data } = await http.get('/system/warehouse/list', { params: { limit: 50 } })
      const rows = (data.data?.records ?? data.data ?? []) as Record<string, unknown>[]
      const first = rows.find((r) => r.is_active !== false && r.id != null)
      if (first?.id != null) defaults.warehouse_id = String(first.id)
    } catch {
      // 仓库列表失败时仍可打开表单
    }
  }
  if (props.config.table === 'device_return') {
    defaults.return_date = todayStr()
    defaults.status = 'draft'
    defaults.doc_status = 'draft'
    defaults.approval_status = 'draft'
    if (auth.user?.realName) defaults.created_by_name = auth.user.realName
    else if (auth.user?.username) defaults.created_by_name = auth.user.username
    try {
      const { data } = await http.get(`${props.saveUrl}/next-no`)
      if (data.data?.return_no) defaults.return_no = data.data.return_no
    } catch {
      // 编号接口失败时仍可打开表单，保存时后端会兜底生成
    }
    try {
      const { data } = await http.get('/system/warehouse/list', { params: { limit: 50 } })
      const rows = (data.data?.records ?? data.data ?? []) as Record<string, unknown>[]
      const first = rows.find((r) => r.is_active !== false && r.id != null)
      if (first?.id != null) defaults.warehouse_id = String(first.id)
    } catch {
      // 仓库列表失败时仍可打开表单
    }
  }
  master.value = defaults
  items.value = isPurchasePlanDoc.value ? [defaultItem()] : []
  selectedDetailRows.value = []
  syncTotalBudget()
  detailVisible.value = true
  await markEditorClean()
}

function addItem() {
  if (isViewMode.value) return
  if (isWarehouseStockDoc.value && !stockWarehouseId.value) {
    ElMessage.warning('请先选择仓库')
    return
  }
  if (isDeviceReturn.value && !stockDeptId.value) {
    ElMessage.warning('请先选择科室')
    return
  }
  items.value.push(defaultItem())
  syncTotalBudget()
}

function replaceItems(rows: Record<string, unknown>[]) {
  items.value = rows.map((row) => {
    const base = defaultItem()
    return { ...base, ...row }
  })
  syncTotalBudget()
}

watch(
  items,
  () => {
    syncTotalBudget()
  },
  { deep: true }
)

function openProgress(row: Record<string, unknown>) {
  progressBusinessId.value = String(row.id ?? '')
  progressDocumentStatus.value = String(row.approval_status ?? row.apply_confirm_status ?? '')
  const code = row.plan_code != null ? String(row.plan_code) : ''
  progressTitle.value = code ? `审批进度 · ${code}` : '审批进度'
  progressVisible.value = true
}

async function saveMaster() {
  if (!master.value || saving.value || isViewMode.value) return
  applyCurrentUserDefaults(master.value)
  const missing = basicFormFields.value.filter((f) => {
    if (!f.required) return false
    if (f.prop === 'total_budget' || f.prop === 'total_amount') return false // 由明细自动汇总
    const v = master.value![f.prop]
    return v === null || v === undefined || v === ''
  })
  if (missing.length) {
    ElMessage.warning(`请填写：${missing.map((f) => f.label).join('、')}`)
    return
  }
  if (props.config.table === 'device_entry') {
    const wh = master.value.warehouse_id
    if (wh == null || String(wh).trim() === '') {
      ElMessage.warning('请选择仓库')
      return
    }
  }
  if (isGoodsReturn.value || isOutbound.value || isDeviceReturn.value) {
    const wh = master.value.warehouse_id
    if (wh == null || String(wh).trim() === '') {
      ElMessage.warning('请选择仓库')
      return
    }
  }
  if (isDeviceReturn.value) {
    const dept = master.value.dept_id
    if (dept == null || String(dept).trim() === '') {
      ElMessage.warning('请选择科室')
      return
    }
  }
  const payloadItems = items.value.filter((it) => {
    const name = it.device_name
    return name != null && String(name).trim() !== ''
  })
  if (items.value.length > 0 && payloadItems.length === 0) {
    ElMessage.warning('请填写明细资产名称，或删除空白明细行')
    return
  }
  if (isPurchasePlanDoc.value && payloadItems.length === 0) {
    ElMessage.warning('请至少保留一条明细')
    return
  }
  if (isWarehouseStockDoc.value) {
    const missingDevice = payloadItems.find((it) => !it.device_id)
    if (missingDevice) {
      ElMessage.warning('请从库存中选择资产（输入资产编码或名称后点选）')
      return
    }
  }
  if (isDeviceReturn.value) {
    const missingDevice = payloadItems.find((it) => !it.device_id)
    if (missingDevice) {
      ElMessage.warning('请从科室在用设备中选择资产（输入资产编码或名称后点选）')
      return
    }
  }
  const detailErr = validateDetailItems(payloadItems)
  if (detailErr) {
    ElMessage.warning(detailErr)
    return
  }
  for (const row of payloadItems) recalcLineAmount(row)
  syncTotalBudget()
  const payload: Record<string, unknown> = applyHistoryRecordMode({
    ...master.value,
    items: payloadItems
  }, route)
  // 计划年度仅采购计划需要；勿套用到入库/出库等其它主从单据
  if (props.config.table === 'purchase_plan') {
    const planYear = master.value.plan_year
    const yearNum =
      typeof planYear === 'number'
        ? planYear
        : planYear != null && String(planYear).trim() !== ''
          ? Number(planYear)
          : undefined
    if (yearNum == null || Number.isNaN(yearNum)) {
      ElMessage.warning('请填写计划年度')
      return
    }
    payload.plan_year = yearNum
  }
  if (props.beforeSave) {
    try {
      const extra = await props.beforeSave({
        master: master.value,
        items: payloadItems,
        payload
      })
      if (extra) Object.assign(payload, extra)
    } catch {
      return
    }
  }
  saving.value = true
  try {
    const { data } = await http.post(props.saveUrl, payload)
    const saved = (data?.data ?? null) as Record<string, unknown> | null
    if (saved?.id != null) {
      master.value.id = String(saved.id)
      selectedId.value = String(saved.id)
    }
    const warns = Array.isArray(data?.warnings) ? (data.warnings as string[]) : []
    if (warns.length) {
      ElMessage.warning(warns.join('；'))
    } else {
      ElMessage.success('保存成功')
    }
    editorSnapshot.value = serializeEditor()
    detailVisible.value = false
    crudRef.value?.load()
  } catch {
    // 错误提示由 http 拦截器统一处理
  } finally {
    saving.value = false
  }
}

async function submitApproval() {
  if (submitting.value || saving.value) return
  const row = resolveTargetRow()
  if (!row?.id) {
    ElMessage.warning('请先勾选一条单据')
    return
  }
  if (isApplyConfirmed(row)) {
    ElMessage.warning('申请单已确认，不可再提交')
    return
  }
  const status = approvalStatusOf(row)
  if (status !== 'draft' && status !== 'rejected') {
    ElMessage.warning(status === 'pending' ? '该单据已在审批中' : '该单据不可再提交')
    return
  }
  const id = String(row.id)
  if (props.beforeSubmit) {
    try {
      await props.beforeSubmit(row)
    } catch {
      return
    }
  }
  submitting.value = true
  try {
    await http.post(`${props.saveUrl}/${id}/submit`, { applicantId: auth.user?.userId })
    ElMessage.success('已提交审批')
    selectedId.value = id
    await reloadMaster()
    crudRef.value?.load()
  } finally {
    submitting.value = false
  }
}

async function withdrawApproval() {
  if (withdrawing.value || saving.value || submitting.value) return
  const row = resolveTargetRow()
  if (!row?.id) {
    ElMessage.warning('请先勾选一条单据')
    return
  }
  if (approvalStatusOf(row) !== 'pending') {
    ElMessage.warning('仅审批中的单据可撤回')
    return
  }
  // PLT-APPLY-UI-07：已有手工审核进程后禁止撤回
  const processCount = Number(row.audit_process_count ?? 0)
  if (props.businessType === 'purchase_plan' && processCount > 0) {
    ElMessage.warning('已添加审核进程，不可撤回审批')
    return
  }
  if (String(row.void_status ?? '') === 'voided') {
    ElMessage.warning('申请单已作废，不可撤回')
    return
  }
  const id = String(row.id)
  withdrawing.value = true
  try {
    await http.post(`${props.saveUrl}/${id}/withdraw`, { applicantId: auth.user?.userId })
    ElMessage.success('已撤回审批')
    selectedId.value = id
    await reloadMaster()
    crudRef.value?.load()
  } finally {
    withdrawing.value = false
  }
}

async function acceptHandlePlan() {
  if (!canAcceptHandle.value || accepting.value || !selectedId.value) return
  try {
    await ElMessageBox.confirm(
      '受理后将固化当前科室填报数据，之后方可审批与会签处理。是否继续？',
      '受理申请单',
      { type: 'warning', confirmButtonText: '确认受理' }
    )
    accepting.value = true
    await http.post(`${props.saveUrl}/${selectedId.value}/accept`, { client: 'web' })
    ElMessage.success('已受理')
    await reloadMaster()
    crudRef.value?.load()
  } catch (e: unknown) {
    if (e === 'cancel' || e === 'close') return
    if ((e as { isBizError?: boolean })?.isBizError) return
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '受理失败')
  } finally {
    accepting.value = false
  }
}

/** 处理详情「打回」：仅 reject-audit，不走系统审批流 reject */
async function returnHandlePlan() {
  if (!canReturnHandle.value || rejecting.value || !selectedId.value) return
  try {
    const { value } = await ElMessageBox.prompt('请填写打回意见', '打回', {
      type: 'warning',
      confirmButtonText: '确认打回',
      inputPlaceholder: '打回意见',
      inputValidator: (v: string) => (!!v && v.trim() ? true : '请填写打回意见')
    })
    rejecting.value = true
    await http.post(`${props.saveUrl}/${selectedId.value}/reject-audit`, {
      client: 'web',
      comment: String(value || '').trim()
    })
    ElMessage.success('已打回')
    await reloadMaster()
    crudRef.value?.load()
  } catch (e: unknown) {
    if (e === 'cancel' || e === 'close') return
    if ((e as { isBizError?: boolean })?.isBizError) return
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '打回失败')
  } finally {
    rejecting.value = false
  }
}

async function reloadMaster() {
  if (!selectedId.value) return
  const { data } = await http.get(`${props.saveUrl}/${selectedId.value}`)
  const plan = (data.data ?? {}) as Record<string, unknown>
  if (!isViewMode.value) applyCurrentUserDefaults(plan)
  master.value = plan
  items.value = ((data.data?.items as Record<string, unknown>[]) ?? []).map((it) => {
    const rowItem = { ...it }
    recalcLineAmount(rowItem)
    return rowItem
  })
  syncTotalBudget()
  selectedDetailRows.value = []
  await loadApprovalState()
  await markEditorClean()
}

function getSelectedRows(): Record<string, unknown>[] {
  return crudRef.value?.getSelectedRows?.() ?? []
}

function reloadList() {
  crudRef.value?.load()
  void reloadMaster()
}

/** 从台账添加（未落库）：每台一条明细 qty=1，并暂存 linked_device_ids 供保存时写关联表 */
function isBlankDetailRow(row: Record<string, unknown>) {
  const name = row.device_name
  return (name == null || String(name).trim() === '') && !row.id
}

function appendItemsFromDevices(devices: Record<string, unknown>[]) {
  if (!devices?.length) return { added: 0, skipped: 0 }
  if (items.value.length > 0 && items.value.every((row) => isBlankDetailRow(row))) {
    items.value = []
  }
  const linked = new Set<string>()
  for (const it of items.value) {
    const ids = it.linked_device_ids
    if (Array.isArray(ids)) {
      for (const id of ids) {
        if (id != null && String(id).trim()) linked.add(String(id))
      }
    }
  }
  let added = 0
  let skipped = 0
  for (const d of devices) {
    const deviceId = d.id != null ? String(d.id) : ''
    if (!deviceId) continue
    if (linked.has(deviceId)) {
      skipped++
      continue
    }
    const row = defaultItem()
    row.device_name = d.device_name ?? ''
    row.specification = d.specification ?? d.model ?? ''
    row.brand_intent = d.brand ?? ''
    if (d.category_id != null) row.category_id = d.category_id
    if (d.unit != null) row.unit = d.unit
    row.quantity = 1
    row.estimated_price = d.original_value ?? d.net_value ?? d.contract_price ?? 0
    row.linked_device_ids = [deviceId]
    row.linked_device_count = 1
    const pending = {
      device_id: deviceId,
      device_code: d.device_code ?? '',
      device_name: d.device_name ?? ''
    }
    row._pending_links = [pending]
    // 与详情接口 linked_devices 同形，便于「查看关联」未保存也能看到
    row.linked_devices = [{ ...pending, _pending: true }]
    recalcLineAmount(row)
    items.value.push(row)
    linked.add(deviceId)
    added++
  }
  syncTotalBudget()
  return { added, skipped }
}

function removeRow(row: Record<string, unknown>) {
  return crudRef.value?.remove?.(row)
}

function onDetailSelectionChange(rows: Record<string, unknown>[]) {
  selectedDetailRows.value = rows
}

async function removeSelectedItems() {
  if (!selectedDetailRows.value.length || isViewMode.value || isHandleContentReadonly.value) return
  try {
    await ElMessageBox.confirm(
      `确认删除已选 ${selectedDetailRows.value.length} 条明细？`,
      '删除明细',
      { type: 'warning' }
    )
  } catch {
    return
  }
  const drop = new Set(selectedDetailRows.value)
  items.value = items.value.filter((row) => !drop.has(row))
  selectedDetailRows.value = []
  syncTotalBudget()
}

function serializeEditor() {
  return JSON.stringify({ master: master.value, items: items.value })
}

async function markEditorClean() {
  await nextTick()
  syncTotalBudget()
  editorSnapshot.value = serializeEditor()
}

function isEditorDirty() {
  if (!detailVisible.value || isViewMode.value || !master.value) return false
  return serializeEditor() !== editorSnapshot.value
}

async function confirmLeaveEditor() {
  if (saving.value) return false
  if (!isEditorDirty()) return true
  try {
    await ElMessageBox.confirm('有未保存的修改，确认关闭？', '关闭确认', {
      type: 'warning',
      confirmButtonText: '关闭',
      cancelButtonText: '继续编辑'
    })
    return true
  } catch {
    return false
  }
}

async function requestCloseDetail() {
  if (!(await confirmLeaveEditor())) return
  detailVisible.value = false
}

/** 本单已关联/待关联台账 ID（选择器排除用） */
function linkedDeviceIds(): string[] {
  const set = new Set<string>()
  for (const it of items.value) {
    const ids = it.linked_device_ids
    if (Array.isArray(ids)) {
      for (const id of ids) {
        if (id != null && String(id).trim()) set.add(String(id))
      }
    }
    for (const key of ['_pending_links', 'linked_devices'] as const) {
      const rows = it[key]
      if (!Array.isArray(rows)) continue
      for (const r of rows) {
        const id = (r as Record<string, unknown>)?.device_id
        if (id != null && String(id).trim()) set.add(String(id))
      }
    }
  }
  return [...set]
}

defineExpose({
  selectedId,
  resolveTargetRow,
  getSelectedRows,
  reloadList,
  reloadMaster,
  master,
  items,
  appendItemsFromDevices,
  linkedDeviceIds,
  openDetail,
  openProgress,
  showProgressAction,
  canEditRow,
  canDeleteRow,
  remove: removeRow
})
</script>

<style scoped>
.detail-col-required::before {
  content: '*';
  color: var(--el-color-danger);
  margin-right: 4px;
}
.cell-muted {
  color: var(--el-text-color-placeholder);
}
.detail-amount-summary {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
  margin: 6px 0 0;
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
</style>
