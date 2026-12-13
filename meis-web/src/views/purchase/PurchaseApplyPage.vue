<template>
  <MasterDetailPage
    ref="pageRef"
    :config="config"
    save-url="/purchase/plan"
    business-type="purchase_plan"
    :operation-column-width="360"
    :before-save="onBeforeSave"
    :before-submit="onBeforeSubmit"
  >
    <template #row-actions-before="{ row }">
      <el-button
        v-if="canConfirmApply(row)"
        link
        type="success"
        @click.stop="confirmApply(row)"
      >
        确认
      </el-button>
      <el-dropdown trigger="click" @command="(cmd: string) => onApplyMore(cmd, row)">
        <el-button link type="primary" @click.stop>更多</el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="extras">审核进程</el-dropdown-item>
            <el-dropdown-item command="print">打印</el-dropdown-item>
            <el-dropdown-item command="export">导出 Word</el-dropdown-item>
            <el-dropdown-item v-if="isApplyConfirmed(row)" command="param">设备参数</el-dropdown-item>
            <el-dropdown-item v-if="canVoidApply(row)" divided command="void">作废</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </template>
    <template #detail-toolbar-extra="{ master, reload, readonly }">
      <el-button
        v-if="!readonly && master?.id"
        type="primary"
        plain
        :icon="Collection"
        @click="openFromDevices"
      >
        从台账添加
      </el-button>
    </template>
    <template #detail-row-actions="{ row, readonly, reload, master }">
      <PurchaseItemDeviceLink
        :item-id="row.id ? String(row.id) : null"
        :readonly="readonly"
        @changed="reload"
      />
      <el-button
        v-if="isLargePlanItem(row)"
        link
        type="primary"
        @click.stop="openItemLicense(row, master, readonly)"
      >
        证照
      </el-button>
    </template>
  </MasterDetailPage>

  <AssetDevicePicker v-model="fromDevicesVisible" multiple @confirm-many="onFromDevices" />

  <el-drawer v-model="licenseVisible" title="配置许可证照" size="480px" destroy-on-close append-to-body class="purchase-extras-drawer">
    <div class="purchase-extras-drawer__body">
      <BizDocFilesPanel
        v-if="licenseItemId"
        entity-type="purchase_plan_item"
        :entity-id="licenseItemId"
        :biz-no="licenseBizNo"
        :readonly="licenseReadonly"
      />
    </div>
  </el-drawer>

  <el-drawer v-model="extrasVisible" title="申请单附件与审核进程" size="520px" destroy-on-close class="purchase-extras-drawer">
    <div v-if="activeId" class="purchase-extras-drawer__body">
      <h4 class="extras-title">签字 / 扫描件附件</h4>
      <BizDocFilesPanel
        entity-type="purchase_plan"
        :entity-id="activeId"
        :biz-no="activeNo"
        :readonly="extrasReadonly"
      />
      <h4 class="extras-title">配置许可证照（大型设备明细）</h4>
      <template v-if="largeLicenseItems.length">
        <div v-for="it in largeLicenseItems" :key="it.id" class="license-block">
          <div class="license-block__name">{{ it.device_name }}</div>
          <BizDocFilesPanel
            entity-type="purchase_plan_item"
            :entity-id="it.id"
            :biz-no="activeNo"
            :readonly="extrasReadonly"
          />
        </div>
      </template>
      <el-empty v-else description="本单无大型设备明细" :image-size="64" />
      <h4 class="extras-title">手工审核进程</h4>
      <BizManualAuditPanel
        entity-type="purchase_plan"
        :entity-id="activeId"
        :biz-no="activeNo"
        :readonly="extrasReadonly"
        show-complete-audit
        :audit-completed="activeAuditCompleted"
        :audit-rejected="activeAuditRejected"
        :complete-audit-url="activeId ? `/purchase/plan/${activeId}/complete-audit` : ''"
        :reject-audit-url="activeId ? `/purchase/plan/${activeId}/reject-audit` : ''"
        @completed="onAuditCompleted"
        @rejected="onAuditRejected"
        @changed="onAuditChanged"
      />
      <el-alert
        v-if="activeRejectReason"
        type="error"
        :closable="false"
        show-icon
        class="reject-alert"
        :title="`整单不通过意见：${activeRejectReason}`"
      />
    </div>
    <el-empty v-else description="请先选择一条申请单" />
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Collection } from '@element-plus/icons-vue'
import MasterDetailPage from '@/components/MasterDetailPage.vue'
import BizDocFilesPanel from '@/components/biz/BizDocFilesPanel.vue'
import BizManualAuditPanel from '@/components/biz/BizManualAuditPanel.vue'
import PurchaseItemDeviceLink from '@/components/purchase/PurchaseItemDeviceLink.vue'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'
import { getPageConfig } from '@/config/pageRegistry'
import { printPlanDoc } from '@/utils/printDoc'
import http from '@/api/http'
import { downloadApiFile } from '@/utils/fileDownload'

const config = getPageConfig('/purchase/apply')!
const router = useRouter()
const pageRef = ref<InstanceType<typeof MasterDetailPage>>()
const extrasVisible = ref(false)
const extrasReadonly = ref(false)
const activeId = ref('')
const activeNo = ref('')
const activeApprovalStatus = ref('')
const activeRejectReason = ref('')
const fromDevicesVisible = ref(false)
const licenseVisible = ref(false)
const licenseItemId = ref('')
const licenseBizNo = ref('')
const licenseReadonly = ref(false)
const largeLicenseItems = ref<{ id: string; device_name: string }[]>([])

function isLargePlanItem(row: Record<string, unknown> | null | undefined) {
  if (!row) return false
  const flag = row.is_large_equipment
  if (flag === true || flag === 1 || flag === '1' || flag === 'true') return true
  return row.large_equipment_class != null && String(row.large_equipment_class).trim() !== ''
}

const activeAuditCompleted = computed(() => activeApprovalStatus.value === 'approved')
const activeAuditRejected = computed(() => activeApprovalStatus.value === 'rejected')

function openFromDevices() {
  const master = pageRef.value?.master as Record<string, unknown> | undefined
  if (!master?.id) {
    ElMessage.warning('请先保存申请单后再从台账添加')
    return
  }
  fromDevicesVisible.value = true
}

async function onFromDevices(devices: Record<string, unknown>[]) {
  const master = pageRef.value?.master as Record<string, unknown> | undefined
  if (!master?.id || !devices.length) return
  try {
    const { data } = await http.post('/purchase/item-device/from-devices', {
      doc_entity_type: 'purchase_plan',
      doc_id: master.id,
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
    await pageRef.value?.reloadMaster?.()
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '添加失败')
  }
}

function isApplyConfirmed(row: Record<string, unknown>) {
  return String(row.apply_confirm_status ?? '') === 'confirmed'
}

function goDeviceParam(row: Record<string, unknown>) {
  if (!row?.id) return
  void router.push({ path: '/purchase/device-param', query: { planId: String(row.id) } })
}

function onApplyMore(cmd: string, row: Record<string, unknown>) {
  if (cmd === 'extras') openExtras(row)
  else if (cmd === 'print') printPlan(row)
  else if (cmd === 'export') void exportWord(row)
  else if (cmd === 'param') goDeviceParam(row)
  else if (cmd === 'void') void voidApply(row)
}

function isVoided(row: Record<string, unknown>) {
  return String(row.void_status ?? '') === 'voided'
}

/** 审核完成：单据头已点「审核完成」（PLT-APPLY-UI-09） */
function isAuditComplete(row: Record<string, unknown>) {
  return String(row.approval_status ?? '') === 'approved'
}

function canConfirmApply(row: Record<string, unknown>) {
  return Boolean(row?.id) && !isApplyConfirmed(row) && !isVoided(row) && isAuditComplete(row)
}

/** 下游前可作废（含已确认但尚未建项目）；后端再拦已入下游 */
function canVoidApply(row: Record<string, unknown>) {
  return Boolean(row?.id) && !isVoided(row)
}

async function printPlan(row: Record<string, unknown>) {
  if (!row?.id) return
  const { data } = await http.get(`/purchase/plan/${row.id}`)
  if (data.code !== 0 || !data.data) return
  printPlanDoc(data.data)
}

async function exportWord(row: Record<string, unknown>) {
  if (!row?.id) return
  try {
    await downloadApiFile(`/purchase/plan/${row.id}/export-word`, `采购申请_${row.plan_no || row.id}.docx`)
    ElMessage.success('已导出 Word')
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '导出失败')
  }
}

function openItemLicense(
  row: Record<string, unknown>,
  master: Record<string, unknown> | null | undefined,
  readonly: boolean
) {
  if (!master?.id) {
    ElMessage.warning('请先保存申请单后再上传配置许可证照')
    return
  }
  if (!row?.id) {
    ElMessage.warning('请先保存明细后再上传配置许可证照')
    return
  }
  licenseItemId.value = String(row.id)
  licenseBizNo.value = String(master.plan_code || master.plan_no || '')
  licenseReadonly.value = readonly
  licenseVisible.value = true
}

async function openExtras(row: Record<string, unknown>) {
  if (!row?.id) return
  activeId.value = String(row.id)
  activeNo.value = String(row.plan_no || row.plan_code || '')
  activeApprovalStatus.value = String(row.approval_status ?? '')
  activeRejectReason.value = String(row.reject_reason ?? '')
  extrasReadonly.value = isApplyConfirmed(row) || isVoided(row) || isAuditComplete(row)
  largeLicenseItems.value = []
  extrasVisible.value = true
  try {
    const { data } = await http.get(`/purchase/plan/${row.id}`)
    const items = (data.data?.items ?? []) as Record<string, unknown>[]
    largeLicenseItems.value = items
      .filter((it) => isLargePlanItem(it) && it.id)
      .map((it) => ({ id: String(it.id), device_name: String(it.device_name ?? '未命名设备') }))
  } catch {
    largeLicenseItems.value = []
  }
}

function onAuditCompleted() {
  activeApprovalStatus.value = 'approved'
  activeRejectReason.value = ''
  extrasReadonly.value = true
  pageRef.value?.reloadList?.()
}

function onAuditRejected() {
  activeApprovalStatus.value = 'rejected'
  pageRef.value?.reloadList?.()
}

function onAuditChanged() {
  pageRef.value?.reloadList?.()
}

async function confirmApply(row: Record<string, unknown>) {
  if (!row?.id || !canConfirmApply(row)) return
  try {
    await ElMessageBox.confirm(
      '确认后申请单头表与明细不可再改删，签字件与审核进程亦只读。是否继续？',
      '确认申请单',
      { type: 'warning' }
    )
  } catch {
    return
  }
  try {
    const { data } = await http.post(`/purchase/plan/${row.id}/confirm`, { client: 'web' })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '确认失败')
      return
    }
    ElMessage.success('已确认')
    pageRef.value?.reloadList?.()
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '确认失败')
  }
}

async function collectDuplicateNote(
  master: Record<string, unknown>,
  items: Record<string, unknown>[],
  excludeId?: unknown
) {
  const deptId = master.dept_id
  const cats = [
    ...new Set(
      items
        .map((it) => it.category_id)
        .filter((v) => v != null && String(v).trim() !== '')
        .map((v) => String(v))
    )
  ]
  if (!deptId || !cats.length) return
  const { data } = await http.get('/purchase/plan/duplicate-hint', {
    params: {
      deptId,
      categoryId: cats.join(','),
      excludePlanId: excludeId || undefined
    }
  })
  const warnings: string[] = Array.isArray(data?.data?.warnings)
    ? data.data.warnings
    : Array.isArray(data?.warnings)
      ? data.warnings
      : []
  if (!warnings.length) return
  const { value } = await ElMessageBox.prompt(
    warnings.join('\n') + '\n\n请填写说明后继续（仅预警，不拦截）。',
    '在途重复采购提示',
    {
      type: 'warning',
      confirmButtonText: '继续',
      inputPlaceholder: '说明',
      inputValidator: (v: string) => (!!v && v.trim() ? true : '请填写说明')
    }
  )
  return String(value || '').trim()
}

async function onBeforeSave(ctx: {
  master: Record<string, unknown>
  items: Record<string, unknown>[]
  payload: Record<string, unknown>
}) {
  const note = await collectDuplicateNote(ctx.master, ctx.items, ctx.master.id)
  if (!note) return
  const remark = String(ctx.payload.remark ?? ctx.master.remark ?? '')
  const extra = remark ? `${remark}\n【在途重复说明】${note}` : `【在途重复说明】${note}`
  ctx.master.remark = extra
  return { remark: extra }
}

async function onBeforeSubmit(row: Record<string, unknown>) {
  if (!row?.id) return
  const { data } = await http.get(`/purchase/plan/${row.id}`)
  const plan = (data.data ?? row) as Record<string, unknown>
  const items = Array.isArray(plan.items) ? (plan.items as Record<string, unknown>[]) : []
  const note = await collectDuplicateNote(plan, items, row.id)
  if (!note) return
  const remark = String(plan.remark ?? '')
  await http.post('/purchase/plan', {
    ...plan,
    remark: remark ? `${remark}\n【在途重复说明】${note}` : `【在途重复说明】${note}`,
    client: 'web'
  })
}

async function voidApply(row: Record<string, unknown>) {
  if (!row?.id || !canVoidApply(row)) return
  try {
    await ElMessageBox.confirm(
      '作废后不可再编辑或确认。若已进入下游采购流程将拒绝作废。是否继续？',
      '作废申请单',
      { type: 'warning' }
    )
  } catch {
    return
  }
  try {
    const { data } = await http.post(`/purchase/plan/${row.id}/void`, { client: 'web' })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '作废失败')
      return
    }
    ElMessage.success('已作废')
    pageRef.value?.reloadList?.()
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '作废失败')
  }
}
</script>

<style scoped>
.extras-title {
  margin: 12px 0 8px;
  font-size: 14px;
}
.license-block {
  margin-bottom: 12px;
}
.license-block__name {
  margin-bottom: 4px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}
.reject-alert {
  margin-top: 12px;
}
.purchase-extras-drawer :deep(.el-drawer__body) {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  min-height: 0;
  padding-bottom: 12px;
}
.purchase-extras-drawer__body {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding-right: 12px;
  scrollbar-gutter: stable;
}
</style>
