<template>
  <div class="workflow-crud">
    <CrudPage
      ref="crudRef"
      :config="config"
      enable-view
      :can-view="isContractApproved"
      :can-edit="canEditContract"
      :can-delete="canEditContract"
      :before-save="onBeforeSave"
      @saved="onSaved"
    >
      <template #form-header-actions="{ form, mode }">
        <el-button v-if="mode !== 'view'" type="primary" plain @click="openBiddingRef(form)">
          引用招标计划
        </el-button>
        <el-button
          v-if="form.id && mode !== 'create'"
          type="warning"
          plain
          :loading="amending"
          @click="createAmend(form)"
        >
          生成变更版本
        </el-button>
        <el-button v-if="form.id" type="primary" plain @click="submitContract(form)">提交审批</el-button>
        <el-button v-if="form.id" plain @click="printContract(form)">打印合同</el-button>
      </template>
      <template #form="{ form, mode }">
        <el-form label-width="110px" :disabled="mode === 'view'">
          <FormSection title="基本信息">
            <div class="contract-basic">
              <div class="contract-basic__main">
                <div
                  class="form-grid form-grid--dense"
                  :style="{ gridTemplateColumns: `repeat(${MAIN_COLS}, minmax(0, 1fr))` }"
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
          <div class="contract-items">
            <div class="contract-items__head">
              <span class="contract-items__title">付款计划</span>
              <el-button v-if="mode !== 'view'" type="primary" link @click="addPaymentRow(form)">
                新增行
              </el-button>
            </div>
            <el-table :data="ensurePayments(form)" border size="small">
              <el-table-column type="index" label="序号" width="56" align="center" />
              <el-table-column label="付款日期" width="160">
                <template #default="{ row }">
                  <el-date-picker
                    v-model="row.payment_date"
                    type="date"
                    value-format="YYYY-MM-DD"
                    placeholder="付款日期"
                    style="width: 100%"
                    :disabled="mode === 'view'"
                  />
                </template>
              </el-table-column>
              <el-table-column label="支付比例(%)" width="130">
                <template #default="{ row }">
                  <el-input
                    v-model="row.payment_ratio"
                    placeholder="比例"
                    :disabled="mode === 'view'"
                  />
                </template>
              </el-table-column>
              <el-table-column label="付款条件" min-width="180">
                <template #default="{ row }">
                  <el-input
                    v-model="row.payment_condition"
                    placeholder="付款条件"
                    :disabled="mode === 'view'"
                  />
                </template>
              </el-table-column>
              <el-table-column label="付款状态" width="140">
                <template #default="{ row }">
                  <FieldRenderer
                    v-model="row.status"
                    :field="{
                      prop: 'status',
                      label: '付款状态',
                      dictType: 'payment_status',
                      readonly: mode === 'view'
                    }"
                    :model="row"
                  />
                </template>
              </el-table-column>
              <el-table-column label="操作" width="140" align="center" fixed="right">
                <template #default="{ row, $index }">
                  <el-button
                    v-if="mode !== 'view' && form.id && row.id && (!row.approval_status || row.approval_status === 'draft')"
                    link
                    type="primary"
                    @click="submitPayment(form, row)"
                  >
                    提交审批
                  </el-button>
                  <el-button
                    v-if="mode !== 'view'"
                    link
                    type="danger"
                    @click="removePaymentRow(form, $index)"
                  >
                    删除
                  </el-button>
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
              :readonly="mode === 'view'"
            />
          </div>
          <ApprovalPanel
            v-if="form.id"
            business-type="purchase_contract"
            :business-id="String(form.id)"
            @changed="() => crudRef?.load()"
          />
        </el-form>
      </template>
      <template #toolbar-after-add>
        <el-button type="primary" @click="reviewSelected">审核</el-button>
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
import { computed, ref } from 'vue'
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
import { getPageConfig } from '@/config/pageRegistry'
import { getSchema } from '@/config/pageSchemas'
import { printContractDoc } from '@/utils/printDoc'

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
  payment_date: string
  payment_ratio: string | number
  payment_condition: string
  payment_amount?: string | number
  status: string
  approval_status?: string
}

const ATTACH_PROPS = ['registration_cert_url', 'contract_file_url', 'acceptance_report_url'] as const
const MAIN_COLS = 3

const auth = useAuthStore()
const config = getPageConfig('/purchase/contract')!
const crudRef = ref<InstanceType<typeof CrudPage> | null>(null)
const manufacturerCache = ref<Map<string, string>>(new Map())

const biddingRefVisible = ref(false)
const biddingLoading = ref(false)
const biddingRows = ref<Record<string, unknown>[]>([])
const biddingSelected = ref<Record<string, unknown>[]>([])
const biddingTargetForm = ref<Record<string, unknown> | null>(null)
const fromDevicesVisible = ref(false)
const fromDevicesTarget = ref<Record<string, unknown> | null>(null)
const amending = ref(false)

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
    payment_date: '',
    payment_ratio: '',
    payment_condition: '',
    status: 'pending',
    approval_status: 'draft'
  }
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

function removeItem(form: Record<string, unknown>, index: number) {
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

function canEditContract(row: Record<string, unknown>) {
  return !isContractApproved(row)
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

async function submitPayment(form: Record<string, unknown>, row: Record<string, unknown>) {
  if (!form.id || !row.id) return
  try {
    await http.post('/purchase/contract', {
      ...form,
      payments: ensurePayments(form),
      items: ensureItems(form),
      client: 'web'
    })
    await http.post(`/purchase/contract/${form.id}/payments/${row.id}/submit`, {
      applicantId: auth.user?.userId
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
  gap: 16px;
  align-items: stretch;
}
.contract-basic__main {
  flex: 1;
  min-width: 0;
}
.contract-basic__attach {
  flex: 0 0 360px;
  width: 360px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  background: var(--el-fill-color-blank, #fff);
  box-sizing: border-box;
}
.contract-basic__attach-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  padding-bottom: 8px;
  margin-bottom: 4px;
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
  margin-bottom: 8px;
}
.contract-basic__attach :deep(.el-form-item__label) {
  width: 80px !important;
  min-width: 80px;
  max-width: 80px;
  text-align: right;
  line-height: 32px;
  padding: 0 6px 0 0;
  height: auto !important;
  white-space: nowrap;
  flex-shrink: 0;
  font-size: 12px;
}
.contract-basic__attach :deep(.el-form-item__content) {
  margin-left: 0 !important;
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
}
.contract-basic__attach :deep(.file-upload-field) {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 6px;
  width: 100%;
  min-width: 0;
}
.contract-basic__attach :deep(.file-upload-field .el-input) {
  flex: 0 0 110px;
  width: 110px;
  max-width: 110px;
}
.contract-basic__attach :deep(.file-upload-field .el-upload),
.contract-basic__attach :deep(.file-upload-field .el-link) {
  flex-shrink: 0;
  white-space: nowrap;
}
.form-grid {
  display: grid;
  gap: 4px 16px;
}
.form-grid--dense :deep(.el-form-item) {
  display: flex;
  flex-direction: row;
  align-items: center;
  margin-bottom: 10px;
}
.form-grid--dense :deep(.el-form-item__label) {
  width: auto !important;
  min-width: 72px;
  padding: 0 6px 0 0;
  line-height: 1.25;
  white-space: nowrap;
  text-align: right;
  font-size: 12px;
  height: auto !important;
  flex-shrink: 0;
}
.form-grid--dense :deep(.el-form-item__content) {
  margin-left: 0 !important;
  flex: 1;
  min-width: 0;
}
.form-grid :deep(.el-select),
.form-grid :deep(.el-input),
.form-grid :deep(.el-input-number) {
  width: 100%;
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
</style>
