<template>
  <div class="workflow-crud">
    <CrudPage
      ref="crudRef"
      :config="config"
      enable-view
      :operation-column-width="420"
      :can-edit="canEditContract"
      :can-delete="canEditContract"
      :before-save="onBeforeSave"
      @saved="onSaved"
      @view="onContractViewOpen"
    >
      <template #form-header-actions="{ form, mode }">
        <el-button
          v-if="form.id"
          type="primary"
          plain
          @click="openHistory(form)"
        >
          历程
        </el-button>
        <el-button v-if="mode !== 'view'" type="primary" plain @click="openBiddingRef(form)">
          引用招标计划
        </el-button>
        <el-button
          v-if="form.id && mode !== 'view'"
          type="primary"
          plain
          @click="submitContract(form)"
        >
          提交审批
        </el-button>
        <el-button
          v-if="form.id && contractHandle && effectActionOf(form) === 'sent'"
          type="warning"
          plain
          :loading="effecting"
          @click="advanceEffect(form, 'sent')"
        >
          标记送签
        </el-button>
        <el-button
          v-if="form.id && contractHandle && effectActionOf(form) === 'seal'"
          type="warning"
          plain
          :loading="effecting"
          @click="advanceEffect(form, 'seal')"
        >
          标记盖章
        </el-button>
        <el-button
          v-if="form.id && contractHandle && effectActionOf(form) === 'effect'"
          type="success"
          plain
          :loading="effecting"
          @click="advanceEffect(form, 'effect')"
        >
          生效落实
        </el-button>
        <el-button
          v-if="form.id && contractHandle && !isContractClosed(form)"
          type="warning"
          plain
          :loading="breaking"
          @click="recordContractBreak(form, false)"
        >
          记录挂起
        </el-button>
        <el-button
          v-if="form.id && contractHandle && !isContractClosed(form)"
          type="info"
          plain
          :loading="breaking"
          @click="recordContractBreak(form, true)"
        >
          记录恢复
        </el-button>
        <el-button
          v-if="form.id && contractHandle && isContractApproved(form) && !isContractClosed(form)"
          type="success"
          plain
          @click="completeContract(form)"
        >
          完结
        </el-button>
        <el-button
          v-if="form.id && canEditPayments(form, mode)"
          type="primary"
          plain
          :loading="savingPayments"
          @click="savePaymentsOnly(form)"
        >
          保存付款
        </el-button>
        <el-dropdown
          v-if="form.id"
          trigger="click"
          @command="(cmd: string) => onContractMore(cmd, form, mode)"
        >
          <el-button plain>
            更多
            <span class="more-caret">▾</span>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item
                v-if="mode !== 'view' && mode !== 'create'"
                command="amend"
                :disabled="amending"
              >
                生成变更版本
              </el-dropdown-item>
              <el-dropdown-item
                v-if="contractHandle && isContractApproved(form) && !isContractClosed(form)"
                command="terminate"
              >
                终止
              </el-dropdown-item>
              <el-dropdown-item command="print">打印合同</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </template>
      <template #form="{ form, mode }">
        <el-form label-width="110px" :disabled="mode === 'view'">
          <FormSection>
            <div class="contract-basic">
              <div class="contract-basic__main">
                <div
                  class="form-grid form-grid--dense"
                  :style="{ gridTemplateColumns: `repeat(${MAIN_COLS}, max-content)` }"
                >
                  <el-form-item
                    v-for="f in mainFormFields"
                    :key="f.prop"
                    :label="f.label"
                    :required="f.required"
                  >
                    <FieldRenderer v-model="form[f.prop]" :field="f" :model="form" />
                  </el-form-item>
                </div>
              </div>
              <div class="contract-basic__attach">
                <div class="contract-basic__attach-title">证件信息</div>
                <el-form-item
                  v-for="f in attachFormFields"
                  :key="f.prop"
                  :label="f.label"
                  :required="f.required"
                  class="contract-basic__attach-item"
                >
                  <FieldRenderer v-model="form[f.prop]" :field="f" :model="form" />
                </el-form-item>
              </div>
            </div>
          </FormSection>
          <div class="contract-items">
            <div class="contract-items__head">
              <span class="contract-items__title">设备明细</span>
              <div class="contract-items__actions">
                <el-button
                  v-if="mode !== 'view' && form.id"
                  type="primary"
                  plain
                  link
                  @click="openFromDevices(form)"
                >从台账添加</el-button>
                <el-button v-if="mode !== 'view'" type="primary" link @click="addItem(form)">新增行</el-button>
              </div>
            </div>
            <el-table :data="ensureItems(form)" border size="small">
              <el-table-column type="index" label="序号" width="56" align="center" />
              <el-table-column label="设备名称" min-width="140">
                <template #default="{ row }">
                  <el-input v-model="row.device_name" placeholder="设备名称" :disabled="mode === 'view'" />
                </template>
              </el-table-column>
              <el-table-column label="设备规格型号" min-width="140">
                <template #default="{ row }">
                  <el-input v-model="row.specification" placeholder="规格型号" :disabled="mode === 'view'" />
                </template>
              </el-table-column>
              <el-table-column label="品牌" width="120">
                <template #default="{ row }">
                  <el-input v-model="row.brand" placeholder="品牌" :disabled="mode === 'view'" />
                </template>
              </el-table-column>
              <el-table-column label="数量" width="100">
                <template #default="{ row }">
                  <el-input
                    v-model="row.quantity"
                    placeholder="数量"
                    :disabled="mode === 'view'"
                    @change="recalcAmount(row)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="单价" width="110">
                <template #default="{ row }">
                  <el-input
                    v-model="row.unit_price"
                    placeholder="单价"
                    :disabled="mode === 'view'"
                    @change="recalcAmount(row)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="金额" width="110" align="right">
                <template #default="{ row }">{{ formatAmount(row.amount) }}</template>
              </el-table-column>
              <el-table-column label="生产厂家" min-width="160">
                <template #default="{ row }">
                  <RefSelect
                    v-model="row.manufacturer_id"
                    link-table="manufacturer"
                    placeholder="生产厂家"
                    :disabled="mode === 'view'"
                    @update:model-value="(v) => onManufacturerChange(row, v)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="台账" width="160" align="center" fixed="right">
                <template #default="{ row }">
                  <PurchaseItemDeviceLink
                    v-if="row.id"
                    :item-id="String(row.id)"
                    item-entity-type="purchase_contract_item"
                    :readonly="mode === 'view'"
                  />
                  <span v-else class="link-hint">保存后可关联</span>
                </template>
              </el-table-column>
              <el-table-column v-if="mode !== 'view'" label="操作" width="70" align="center" fixed="right">
                <template #default="{ $index }">
                  <el-button link type="danger" @click="removeItem(form, $index)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-form>
          <div class="contract-items">
            <div class="contract-items__head">
              <span class="contract-items__title">付款计划</span>
              <el-button
                v-if="canEditPayments(form, mode)"
                type="primary"
                link
                @click="addPaymentRow(form)"
              >
                新增行
              </el-button>
            </div>
            <el-table :data="ensurePayments(form)" border size="small">
              <el-table-column type="index" label="序号" width="56" align="center" />
              <el-table-column label="付款阶段" width="120">
                <template #default="{ row }">
                  <FieldRenderer
                    v-model="row.payment_stage"
                    :field="{
                      prop: 'payment_stage',
                      label: '付款阶段',
                      dictType: 'payment_stage',
                      readonly: !canEditPaymentRow(form, mode, row)
                    }"
                    :model="row"
                  />
                </template>
              </el-table-column>
              <el-table-column label="计划付款日" width="150">
                <template #default="{ row }">
                  <el-date-picker
                    v-model="row.payment_date"
                    type="date"
                    value-format="YYYY-MM-DD"
                    placeholder="计划付款日"
                    style="width: 100%"
                    :disabled="!canEditPaymentRow(form, mode, row)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="支付比例(%)" width="110">
                <template #default="{ row }">
                  <el-input
                    v-model="row.payment_ratio"
                    placeholder="比例"
                    :disabled="!canEditPaymentRow(form, mode, row)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="付款金额" width="110" align="right">
                <template #default="{ row }">{{ formatAmount(row.payment_amount) }}</template>
              </el-table-column>
              <el-table-column label="付款条件" min-width="120">
                <template #default="{ row }">
                  <el-input
                    v-model="row.payment_condition"
                    placeholder="付款条件"
                    :disabled="!canEditPaymentRow(form, mode, row)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="发票号" width="120">
                <template #default="{ row }">
                  <el-input
                    v-model="row.invoice_no"
                    placeholder="发票号"
                    :disabled="!canEditPaymentRow(form, mode, row)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="备注" min-width="100">
                <template #default="{ row }">
                  <el-input
                    v-model="row.remark"
                    placeholder="备注"
                    :disabled="!canEditPaymentRow(form, mode, row)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="已支付" width="80" align="center">
                <template #default="{ row }">
                  <el-checkbox
                    v-model="row.paid_flag"
                    :true-value="1"
                    :false-value="0"
                    :disabled="!canEditPaymentRow(form, mode, row)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="实际支付日" width="150">
                <template #default="{ row }">
                  <el-date-picker
                    v-model="row.actual_payment_date"
                    type="date"
                    value-format="YYYY-MM-DD"
                    placeholder="实际支付日"
                    style="width: 100%"
                    :disabled="!canEditPaymentRow(form, mode, row)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="付款状态" width="110">
                <template #default="{ row }">
                  <FieldRenderer
                    v-model="row.status"
                    :field="{
                      prop: 'status',
                      label: '付款状态',
                      dictType: 'payment_status',
                      readonly: !canEditPaymentRow(form, mode, row)
                    }"
                    :model="row"
                  />
                </template>
              </el-table-column>
              <el-table-column label="确认" width="100" align="center">
                <template #default="{ row }">
                  <StatusTag
                    :value="row.confirm_status || 'draft'"
                    dict-type="payment_confirm_status"
                  />
                </template>
              </el-table-column>
              <el-table-column label="确认人" width="90" show-overflow-tooltip>
                <template #default="{ row }">{{ row.confirmed_by_name || '—' }}</template>
              </el-table-column>
              <el-table-column label="操作" width="180" align="center" fixed="right">
                <template #default="{ row, $index }">
                  <el-button
                    v-if="canEditPayments(form, mode) && form.id && row.id && !isPaymentConfirmed(row)"
                    link
                    type="success"
                    @click="confirmPayment(form, row)"
                  >
                    确认
                  </el-button>
                  <el-button
                    v-if="canEditPayments(form, mode) && form.id && row.id && isPaymentConfirmed(row) && (!row.approval_status || row.approval_status === 'draft')"
                    link
                    type="primary"
                    @click="submitPayment(form, row)"
                  >
                    提交审批
                  </el-button>
                  <el-button
                    v-if="canEditPayments(form, mode) && !isPaymentConfirmed(row)"
                    link
                    type="danger"
                    @click="removePaymentRow(form, $index)"
                  >
                    删除
                  </el-button>
                  <span v-if="isPaymentConfirmed(row) && canEditPayments(form, mode)" class="pay-locked">已锁定</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
          <div v-if="form.id" class="contract-items">
            <div class="contract-items__head">
              <span class="contract-items__title">过程附件</span>
            </div>
            <BizDocFilesPanel
              entity-type="purchase_contract"
              :entity-id="String(form.id)"
              :biz-no="String(form.contract_no || '')"
              :readonly="mode === 'view' && !contractHandle"
            />
          </div>
          <ApprovalPanel
            v-if="form.id"
            business-type="purchase_contract"
            :business-id="String(form.id)"
            :readonly="mode === 'view' && !contractHandle"
            @changed="() => crudRef?.load()"
          />
      </template>
      <template #row-actions="{ row }">
        <el-button
          v-if="row.id && !isContractClosed(row) && (isContractApproved(row) || isContractEffective(row))"
          link
          type="primary"
          @click.stop="openContractHandle(row)"
        >
          办理
        </el-button>
        <el-button
          v-if="row.id && isContractApproved(row) && !isContractClosed(row)"
          link
          type="primary"
          @click.stop="openContractPay(row)"
        >
          付款
        </el-button>
      </template>
      <template #table-bar-after-add>
        <el-button type="primary" :icon="CircleCheck" @click="reviewSelected">审核</el-button>
      </template>
    </CrudPage>

    <AppModal v-model="biddingRefVisible" title="引用招标计划" size="xl">
      <el-table
        v-loading="biddingLoading"
        :data="biddingRows"
        border
        size="small"
        max-height="420"
        row-key="id"
        @selection-change="onBiddingSelectionChange"
      >
        <el-table-column type="selection" width="48" align="center" />
        <el-table-column type="index" label="序号" width="64" align="center" />
        <el-table-column prop="bidding_no" label="单号" min-width="150" show-overflow-tooltip />
        <el-table-column prop="device_name" label="设备名称" min-width="140" show-overflow-tooltip />
        <el-table-column prop="specification" label="设备规格型号" min-width="140" show-overflow-tooltip />
        <el-table-column prop="quantity" label="数量" width="90" align="right" />
        <el-table-column label="单价" width="110" align="right">
          <template #default="{ row }">{{ formatAmount(row.estimated_price) }}</template>
        </el-table-column>
        <el-table-column label="总金额" width="120" align="right">
          <template #default="{ row }">{{ formatAmount(row.total_price) }}</template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="biddingRefVisible = false">取消</el-button>
        <el-button type="primary" @click="confirmBiddingRef">确认</el-button>
      </template>
    </AppModal>

    <AssetDevicePicker v-model="fromDevicesVisible" multiple @confirm-many="onFromDevices" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { CircleCheck } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import CrudPage from '@/components/CrudPage.vue'
import AppModal from '@/components/AppModal.vue'
import BizDocFilesPanel from '@/components/biz/BizDocFilesPanel.vue'
import FormSection from '@/components/form/FormSection.vue'
import FieldRenderer from '@/components/FieldRenderer.vue'
import ApprovalPanel from '@/components/ApprovalPanel.vue'
import RefSelect from '@/components/form/RefSelect.vue'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'
import PurchaseItemDeviceLink from '@/components/purchase/PurchaseItemDeviceLink.vue'
import StatusTag from '@/components/table/StatusTag.vue'
import { getPageConfig } from '@/config/pageRegistry'
import { getSchema } from '@/config/pageSchemas'
import { printContractDoc } from '@/utils/printDoc'
import { openPurchaseHistory } from '@/utils/purchaseHistory'

function openHistory(form: Record<string, unknown>) {
  void openPurchaseHistory('purchase_contract', form.id ? String(form.id) : null)
}

type ItemRow = {
  id?: string
  device_name: string
  specification: string
  brand: string
  quantity: string | number
  unit_price: string | number
  amount: string | number
  manufacturer_id: string
  manufacturer_name: string
}

type PaymentRow = {
  id?: string
  payment_no?: string
  payment_stage?: string
  payment_date: string
  payment_ratio: string | number
  payment_condition: string
  payment_amount?: string | number
  invoice_no?: string
  remark?: string
  status: string
  approval_status?: string
  confirm_status?: string
  confirmed_by_name?: string
  confirmed_at?: string
  paid_flag?: number | boolean
  actual_payment_date?: string
}

const ATTACH_PROPS = ['registration_cert_url', 'contract_file_url', 'acceptance_report_url'] as const
/** 基本信息左侧：一行 4 个输入框（PUR-UI-39） */
const MAIN_COLS = 4

const auth = useAuthStore()
const config = getPageConfig('/purchase/contract')!
const crudRef = ref<InstanceType<typeof CrudPage> | null>(null)
const contractPay = ref(false)
const contractHandle = ref(false)
let openingContractSurface = false

watch(
  () => crudRef.value?.formVisible,
  (visible) => {
    if (!visible) {
      contractPay.value = false
      contractHandle.value = false
    }
  }
)
const manufacturerCache = ref<Map<string, string>>(new Map())

const biddingRefVisible = ref(false)
const biddingLoading = ref(false)
const biddingRows = ref<Record<string, unknown>[]>([])
const biddingSelected = ref<Record<string, unknown>[]>([])
const biddingTargetForm = ref<Record<string, unknown> | null>(null)
const fromDevicesVisible = ref(false)
const fromDevicesTarget = ref<Record<string, unknown> | null>(null)
const amending = ref(false)
const savingPayments = ref(false)
const effecting = ref(false)
const breaking = ref(false)

function openFromDevices(form: Record<string, unknown> | null) {
  if (!form?.id) {
    ElMessage.warning('请先保存合同后再从台账添加')
    return
  }
  fromDevicesTarget.value = form
  fromDevicesVisible.value = true
}

async function onFromDevices(devices: Record<string, unknown>[]) {
  const target = fromDevicesTarget.value
  if (!target?.id || !devices.length) return
  try {
    const { data } = await http.post('/purchase/item-device/from-devices', {
      doc_entity_type: 'purchase_contract',
      doc_id: target.id,
      device_ids: devices.map((d) => d.id),
      client: 'web'
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '添加失败')
      return
    }
    const skipped = Number(data.data?.skipped ?? 0)
    const created = Array.isArray(data.data?.created_items) ? data.data.created_items.length : 0
    ElMessage.success(
      skipped ? `新增 ${created} 条明细（幂等跳过 ${skipped} 台）` : `已新增 ${created} 条明细`
    )
    try {
      const detail = await http.get(`/purchase/contract/${target.id}`)
      if (detail.data?.data) {
        Object.assign(target, detail.data.data)
      }
    } catch {
      /* 列表仍刷新 */
    }
    crudRef.value?.load?.()
  } catch (e: unknown) {
    if ((e as { isBizError?: boolean })?.isBizError) return
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '添加失败')
  }
}

const contractSchemaFields = computed(() => getSchema(config.table).filter((f) => f.form !== false))
const attachPropSet = new Set<string>(ATTACH_PROPS)
const mainFormFields = computed(() => contractSchemaFields.value.filter((f) => !attachPropSet.has(f.prop)))
const attachFormFields = computed(() =>
  ATTACH_PROPS.map((prop) => contractSchemaFields.value.find((f) => f.prop === prop)).filter(
    (f): f is NonNullable<typeof f> => !!f
  )
)

async function openBiddingRef(form: Record<string, unknown>) {
  biddingTargetForm.value = form
  biddingSelected.value = []
  biddingRefVisible.value = true
  biddingLoading.value = true
  try {
    const { data } = await http.get('/purchase/bidding/page', {
      params: { page: 1, size: 500, bidding_review_result: 'passed' }
    })
    biddingRows.value = data.data?.records ?? []
  } catch {
    biddingRows.value = []
    ElMessage.error('加载招标计划失败')
  } finally {
    biddingLoading.value = false
  }
}

async function createAmend(form: Record<string, unknown>) {
  if (!form?.id) {
    ElMessage.warning('请先保存合同')
    return
  }
  try {
    await ElMessageBox.confirm(
      '将复制本版合同头/明细/付款计划为新草稿（变更版），原合同保留。确认？',
      '生成变更版本',
      { type: 'warning' }
    )
  } catch {
    return
  }
  amending.value = true
  try {
    const { data } = await http.post(`/purchase/contract/${form.id}/amend`, { client: 'web' })
    ElMessage.success(`已生成变更版 ${data.data?.contract_code || ''}，请在列表中打开编辑`)
    crudRef.value?.load?.()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '生成变更版本失败')
  } finally {
    amending.value = false
  }
}

function onBiddingSelectionChange(rows: Record<string, unknown>[]) {
  biddingSelected.value = rows
}

function confirmBiddingRef() {
  const form = biddingTargetForm.value
  if (!form) return
  if (!biddingSelected.value.length) {
    ElMessage.warning('请至少选择一条招标明细')
    return
  }
  form.items = biddingSelected.value.map((row) => {
    const quantity = (row.quantity ?? '') as string | number
    const unitPrice = (row.estimated_price ?? '') as string | number
    let amount: string | number = (row.total_price ?? '') as string | number
    if ((amount === '' || amount == null) && quantity !== '' && unitPrice !== '') {
      const q = Number(quantity)
      const p = Number(unitPrice)
      if (Number.isFinite(q) && Number.isFinite(p)) {
        amount = Math.round(q * p * 100) / 100
      }
    }
    return {
      device_name: String(row.device_name ?? ''),
      specification: String(row.specification ?? ''),
      brand: '',
      quantity,
      unit_price: unitPrice,
      amount,
      manufacturer_id: '',
      manufacturer_name: ''
    } satisfies ItemRow
  })
  biddingRefVisible.value = false
  ElMessage.success(`已引用 ${biddingSelected.value.length} 条招标明细`)
}

function emptyItem(): ItemRow {
  return {
    device_name: '',
    specification: '',
    brand: '',
    quantity: '',
    unit_price: '',
    amount: '',
    manufacturer_id: '',
    manufacturer_name: ''
  }
}

function emptyPayment(): PaymentRow {
  return {
    payment_stage: '',
    payment_date: '',
    payment_ratio: '',
    payment_condition: '',
    payment_amount: '',
    invoice_no: '',
    remark: '',
    status: 'pending',
    approval_status: 'draft',
    confirm_status: 'draft',
    paid_flag: 0,
    actual_payment_date: ''
  }
}

function isPaymentConfirmed(row: PaymentRow | Record<string, unknown>) {
  return String(row.confirm_status ?? '') === 'confirmed'
}

function ensureItems(form: Record<string, unknown>) {
  if (!Array.isArray(form.items)) {
    form.items = [emptyItem()]
  }
  return form.items as ItemRow[]
}

function ensurePayments(form: Record<string, unknown>) {
  if (!Array.isArray(form.payments)) {
    form.payments = [emptyPayment()]
  }
  return form.payments as PaymentRow[]
}

function addItem(form: Record<string, unknown>) {
  ensureItems(form).push(emptyItem())
}

async function removeItem(form: Record<string, unknown>, index: number) {
  try {
    await ElMessageBox.confirm('确认删除该明细？', '删除明细', { type: 'warning' })
  } catch {
    return
  }
  const list = ensureItems(form)
  list.splice(index, 1)
  if (!list.length) list.push(emptyItem())
}

function addPaymentRow(form: Record<string, unknown>) {
  ensurePayments(form).push(emptyPayment())
}

function removePaymentRow(form: Record<string, unknown>, index: number) {
  const list = ensurePayments(form)
  list.splice(index, 1)
  if (!list.length) list.push(emptyPayment())
}

function recalcAmount(row: ItemRow) {
  const q = Number(row.quantity)
  const p = Number(row.unit_price)
  if (!Number.isFinite(q) || !Number.isFinite(p)) {
    row.amount = ''
    return
  }
  row.amount = Math.round(q * p * 100) / 100
}

function formatAmount(v: unknown) {
  if (v == null || v === '') return '-'
  const n = Number(v)
  return Number.isFinite(n) ? n.toFixed(2) : String(v)
}

async function ensureManufacturerCache() {
  if (manufacturerCache.value.size) return
  const { data } = await http.get('/system/manufacturer/list', { params: { limit: 500 } })
  const list = (data.data?.records ?? data.data ?? []) as Record<string, unknown>[]
  const map = new Map<string, string>()
  for (const r of list) {
    if (r.id != null) map.set(String(r.id), String(r.manufacturer_name ?? ''))
  }
  manufacturerCache.value = map
}

async function onManufacturerChange(row: ItemRow, v: unknown) {
  await ensureManufacturerCache()
  const id = v == null || v === '' ? '' : String(v)
  row.manufacturer_id = id
  row.manufacturer_name = id ? manufacturerCache.value.get(id) || '' : ''
}

function onSaved() {
  // list reloads inside CrudPage
}

async function onBeforeSave(payload: Record<string, unknown>) {
  const projectId = payload.project_id
  const amount = payload.contract_amount
  if (projectId == null || projectId === '' || amount == null || amount === '') return
  try {
    const { data } = await http.get('/purchase/contract/warnings', {
      params: { projectId, contractAmount: amount }
    })
    const warnings: string[] = Array.isArray(data?.data?.warnings)
      ? data.data.warnings
      : Array.isArray(data?.warnings)
        ? data.warnings
        : []
    if (!warnings.length) return
    await ElMessageBox.confirm(warnings.join('\n') + '\n\n仅预警，确认后仍保存。', '保存提醒', {
      type: 'warning',
      confirmButtonText: '继续保存'
    })
  } catch {
    return false
  }
}

function isContractApproved(row: Record<string, unknown>) {
  return String(row.approval_status ?? '') === 'approved'
}

function isContractClosed(row: Record<string, unknown>) {
  const s = String(row.status ?? '')
  return s === 'completed' || s === 'terminated'
}

function onContractMore(cmd: string, form: Record<string, unknown>, mode?: string) {
  if (cmd === 'amend') {
    if (mode === 'view') return
    void createAmend(form)
    return
  }
  if (cmd === 'terminate') {
    void terminateContract(form)
    return
  }
  if (cmd === 'print') {
    printContract(form)
  }
}

function isContractEffective(row: Record<string, unknown>) {
  return String(row.contract_effect_status ?? 'draft') === 'effective'
}

function effectActionOf(row: Record<string, unknown>): 'sent' | 'seal' | 'effect' | null {
  if (isContractClosed(row)) return null
  const cur = String(row.contract_effect_status ?? 'draft')
  if (cur === 'draft') return 'sent'
  if (cur === 'sent') return 'seal'
  if (cur === 'sealed') return 'effect'
  return null
}

function canEditContract(row: Record<string, unknown>) {
  return !isContractApproved(row) && !isContractClosed(row) && !isContractEffective(row)
}

/** 草稿编辑态可改付款；已审批付款走独立「付款」入口 */
function canEditPayments(form: Record<string, unknown>, mode: string) {
  if (isContractClosed(form)) return false
  if (contractPay.value) return true
  if (mode !== 'view') return true
  return false
}

function onContractViewOpen() {
  if (openingContractSurface) return
  contractPay.value = false
  contractHandle.value = false
}

function openContractPay(row: Record<string, unknown>) {
  openingContractSurface = true
  contractPay.value = true
  contractHandle.value = false
  crudRef.value?.openView?.(row)
  openingContractSurface = false
}

function openContractHandle(row: Record<string, unknown>) {
  openingContractSurface = true
  contractPay.value = false
  contractHandle.value = true
  crudRef.value?.openView?.(row)
  openingContractSurface = false
}

function canEditPaymentRow(
  form: Record<string, unknown>,
  mode: string,
  row: PaymentRow | Record<string, unknown>
) {
  return canEditPayments(form, mode) && !isPaymentConfirmed(row)
}

function applyContractPayload(form: Record<string, unknown>, payload: Record<string, unknown> | undefined) {
  if (!payload || typeof payload !== 'object') return
  Object.assign(form, payload)
  if (Array.isArray(payload.payments)) form.payments = payload.payments
  if (Array.isArray(payload.items)) form.items = payload.items
}

async function savePaymentsOnly(form: Record<string, unknown>) {
  if (!form.id || !canEditPayments(form, isContractApproved(form) ? 'view' : 'edit')) return
  savingPayments.value = true
  try {
    const { data } = await http.post('/purchase/contract', {
      id: form.id,
      payments_only: true,
      payments: ensurePayments(form),
      client: 'web'
    })
    if (data?.code != null && data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '保存付款失败')
      return
    }
    applyContractPayload(form, data?.data)
    ElMessage.success('付款计划已保存')
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '保存付款失败')
  } finally {
    savingPayments.value = false
  }
}

async function advanceEffect(form: Record<string, unknown>, action: 'sent' | 'seal' | 'effect') {
  if (!form.id) return
  const labels = { sent: '标记已送签', seal: '标记已盖章', effect: '生效落实（内容将锁定）' }
  try {
    await ElMessageBox.confirm(`确认${labels[action]}？`, '合同落实', { type: 'warning' })
  } catch {
    return
  }
  effecting.value = true
  try {
    const { data } = await http.post(`/purchase/contract/${form.id}/effect`, { action, client: 'web' })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '落实失败')
      return
    }
    applyContractPayload(form, data?.data)
    ElMessage.success(labels[action] + '成功')
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '落实失败')
  } finally {
    effecting.value = false
  }
}

/** FILL-02：合同挂起/恢复打点（无状态列，仅写 Doc） */
async function recordContractBreak(form: Record<string, unknown>, resume: boolean) {
  if (!form.id || isContractClosed(form)) return
  const label = resume ? '记录恢复' : '记录挂起'
  try {
    await ElMessageBox.confirm(`确认${label}？将写入历程断点，不拦截落实操作。`, '合同历程', {
      type: 'warning'
    })
  } catch {
    return
  }
  breaking.value = true
  try {
    const { data } = await http.post(
      `/purchase/contract/${form.id}/${resume ? 'resume' : 'suspend'}`,
      { client: 'web' }
    )
    if (data?.code != null && data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || `${label}失败`)
      return
    }
    applyContractPayload(form, data?.data)
    ElMessage.success(label + '成功')
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || `${label}失败`)
  } finally {
    breaking.value = false
  }
}

async function completeContract(form: Record<string, unknown>) {
  if (!form.id || !isContractApproved(form) || isContractClosed(form)) return
  try {
    await ElMessageBox.confirm('完结后合同不可再改。是否继续？', '合同完结', { type: 'warning' })
  } catch {
    return
  }
  try {
    const { data } = await http.post(`/purchase/contract/${form.id}/complete`, { client: 'web' })
    if (data?.code != null && data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '完结失败')
      return
    }
    applyContractPayload(form, data?.data)
    ElMessage.success('合同已完结')
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '完结失败')
  }
}

async function terminateContract(form: Record<string, unknown>) {
  if (!form.id || !isContractApproved(form) || isContractClosed(form)) return
  let reason = ''
  try {
    const { value } = await ElMessageBox.prompt('请填写终止原因', '合同终止', {
      inputType: 'textarea',
      inputPlaceholder: '必填',
      confirmButtonText: '确认终止',
      type: 'warning',
      inputValidator: (v) => (!!v && !!String(v).trim()) || '须填写原因'
    })
    reason = String(value ?? '').trim()
  } catch {
    return
  }
  try {
    const { data } = await http.post(`/purchase/contract/${form.id}/terminate`, {
      client: 'web',
      reason
    })
    if (data?.code != null && data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '终止失败')
      return
    }
    applyContractPayload(form, data?.data)
    ElMessage.success('合同已终止')
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '终止失败')
  }
}

async function reviewSelected() {
  const ids = (crudRef.value?.selectedIds?.() ?? []).filter(Boolean)
  if (!ids.length) {
    ElMessage.warning('请先勾选要审核的合同')
    return
  }
  try {
    await ElMessageBox.confirm(`确认审核通过选中的 ${ids.length} 份合同？（已审批的将自动跳过）`, '合同审核', {
      type: 'warning',
      confirmButtonText: '确认审核'
    })
  } catch {
    return
  }
  try {
    const { data } = await http.post('/purchase/contract/review', { ids })
    if (data?.code != null && data.code !== 0) {
      ElMessage.error(data.message || '审核失败')
      return
    }
    const approved = data?.data?.approved ?? 0
    const skipped = data?.data?.skipped ?? 0
    ElMessage.success(`已审核 ${approved} 条` + (skipped ? `，跳过 ${skipped} 条` : ''))
    crudRef.value?.clearSelection?.()
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } }; message?: string }
    ElMessage.error(err?.response?.data?.message || err?.message || '审核失败')
  }
}

async function submitContract(form: Record<string, unknown>) {
  if (!form.id) return
  try {
    await http.post(`/purchase/contract/${form.id}/submit`, { applicantId: auth.user?.userId })
    ElMessage.success('已提交合同审批')
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '提交失败')
  }
}

async function confirmPayment(form: Record<string, unknown>, row: PaymentRow) {
  if (!form.id || !row.id || isPaymentConfirmed(row)) return
  try {
    await ElMessageBox.confirm(
      '确认后该付款行不可再改删；误录请追加更正行说明。是否继续？',
      '确认付款行',
      { type: 'warning' }
    )
  } catch {
    return
  }
  try {
    const saveBody: Record<string, unknown> = isContractApproved(form)
      ? { id: form.id, payments_only: true, payments: ensurePayments(form), client: 'web' }
      : {
          ...form,
          payments: ensurePayments(form),
          items: ensureItems(form),
          client: 'web'
        }
    const saved = await http.post('/purchase/contract', saveBody)
    if (saved.data?.code != null && saved.data.code !== 0 && saved.data.code !== 200) {
      ElMessage.error(saved.data.message || '保存付款失败')
      return
    }
    applyContractPayload(form, saved.data?.data)
    const { data } = await http.post(`/purchase/contract/${form.id}/payments/${row.id}/confirm`, {
      client: 'web'
    })
    if (data?.code != null && data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '确认失败')
      return
    }
    applyContractPayload(form, data?.data)
    ElMessage.success('付款行已确认')
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '确认失败')
  }
}

async function submitPayment(form: Record<string, unknown>, row: Record<string, unknown>) {
  if (!form.id || !row.id) return
  if (!isPaymentConfirmed(row)) {
    ElMessage.warning('请先确认付款行后再提交审批')
    return
  }
  try {
    await http.post(`/purchase/contract/${form.id}/payments/${row.id}/submit`, {
      applicantId: auth.user?.userId,
      client: 'web'
    })
    ElMessage.success('已提交付款审批')
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '提交失败')
  }
}

function printContract(form: Record<string, unknown>) {
  printContractDoc(form)
}
</script>

<style scoped>
.contract-basic {
  display: flex;
  /* 左侧按内容宽，证件区紧跟其后，勿把中间撑出大片留白（PUR-UI-39） */
  gap: 10px;
  align-items: flex-start;
  justify-content: flex-start;
}
.contract-basic__main {
  flex: 0 1 auto;
  min-width: 0;
  width: max-content;
  max-width: 100%;
}
.contract-basic__attach {
  /* 加宽以容纳「上传 + 高拍仪」完整显示（PUR-UI-39） */
  flex: 0 0 440px;
  width: 440px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 8px 12px 10px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  background: var(--el-fill-color-blank, #fff);
  box-sizing: border-box;
  align-self: flex-start;
  height: auto;
  max-height: none;
  overflow: visible;
}
.contract-basic__attach-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  padding-bottom: 6px;
  margin-bottom: 2px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.contract-basic__attach-item {
  margin-bottom: 0;
}
.contract-basic__attach :deep(.el-form-item) {
  display: flex;
  flex-direction: row;
  flex-wrap: nowrap;
  align-items: center;
  margin-bottom: 4px;
}
.contract-basic__attach :deep(.el-form-item:last-child) {
  margin-bottom: 0;
}
.contract-basic__attach :deep(.el-form-item__label) {
  width: 72px !important;
  min-width: 72px;
  max-width: 72px;
  text-align: right;
  line-height: 32px;
  padding: 0 4px 0 0;
  height: auto !important;
  white-space: nowrap;
  flex-shrink: 0;
  font-size: 12px;
}
.contract-basic__attach :deep(.el-form-item__content) {
  margin-left: 0 !important;
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  align-items: center;
  overflow: visible;
}
.contract-basic__attach :deep(.file-upload-field) {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 4px;
  width: 100%;
  min-width: 0;
}
.contract-basic__attach :deep(.file-upload-field .el-input) {
  flex: 1 1 auto;
  width: auto;
  min-width: 96px;
  max-width: 160px;
}
.contract-basic__attach :deep(.file-upload-field .el-upload),
.contract-basic__attach :deep(.file-upload-field .el-button),
.contract-basic__attach :deep(.file-upload-field .el-link) {
  flex: 0 0 auto;
  flex-shrink: 0;
  white-space: nowrap;
  padding-left: 2px;
  padding-right: 2px;
}
.form-grid {
  display: grid;
  /* 列按内容宽、小间距，靠左紧凑对齐（PUR-UI-39） */
  justify-content: start;
  gap: 2px 6px;
}
.form-grid--dense :deep(.el-form-item) {
  display: flex;
  flex-direction: row;
  align-items: center;
  margin-bottom: 4px;
  min-width: 0;
  width: max-content;
}
.form-grid--dense :deep(.el-form-item__label) {
  /* 固定标签宽，同列输入框左缘对齐（容纳「核心部件质保(月)」等） */
  width: 108px !important;
  min-width: 108px;
  max-width: 108px;
  padding: 0 4px 0 0;
  line-height: 1.25;
  white-space: nowrap;
  text-align: right;
  font-size: 12px;
  height: auto !important;
  flex-shrink: 0;
}
.form-grid--dense :deep(.el-form-item__content) {
  margin-left: 0 !important;
  flex: 0 0 auto;
  min-width: 0;
}
/* 左侧输入定宽略加长，便于档案号等显示（PUR-UI-39） */
.form-grid :deep(.el-select),
.form-grid :deep(.el-input),
.form-grid :deep(.el-input-number),
.form-grid :deep(.el-date-editor),
.form-grid :deep(.el-date-editor.el-input) {
  width: 156px !important;
  max-width: 156px !important;
}
.form-grid :deep(.el-date-editor .el-input__wrapper) {
  width: 156px !important;
}
.contract-items {
  margin-top: 16px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  padding: 12px;
}
.contract-items__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}
.contract-items__actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.link-hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.contract-items__title {
  font-weight: 600;
}
.mt-8 {
  margin-top: 8px;
}
.mt-12 {
  margin-top: 12px;
}
.pay-locked {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.more-caret {
  margin-left: 4px;
  font-size: 12px;
}
</style>
