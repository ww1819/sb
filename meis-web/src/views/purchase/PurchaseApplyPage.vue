<template>
  <MasterDetailPage
    ref="pageRef"
    :config="config"
    save-url="/purchase/plan"
    business-type="purchase_plan"
    hide-operation-column
    :hide-add="isHandle"
    :show-approval-toolbar="!isHandle"
    :edit-policy="isHandle ? 'handle' : 'clinical'"
    :detail-edit-title="isHandle ? '处理' : undefined"
    :before-save="onBeforeSave"
    :before-submit="isHandle ? undefined : onBeforeSubmit"
  >
    <!--
      PUR-APPLY-SPLIT-01：申请=临床填报（含从台账添加）；处理=设备科会签/行内关联台账/确认
      处理/审批不挂「修改」；处理挂「处理」入口；打回挂在处理列表（驳回仅审批）
    -->
    <template #extra-columns>
      <!-- 查看 →（处理：受理/打回）→ …；申请：快照查看 -->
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
          <el-button link type="primary" @click.stop="onViewRow(row)">查看</el-button>
        </template>
      </el-table-column>
      <template v-if="isHandle">
        <el-table-column
          label="受理"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button
              v-if="canAcceptApply(row)"
              link
              type="success"
              @click.stop="acceptApply(row)"
            >
              受理
            </el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
        <el-table-column
          label="打回"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button
              v-if="canReturnApply(row)"
              link
              type="danger"
              @click.stop="returnApply(row)"
            >
              打回
            </el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
        <el-table-column
          label="处理"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button
              v-if="pageRef?.canEditRow?.(row) && !isSuspended(row)"
              link
              type="primary"
              @click.stop="onEditRow(row)"
            >
              处理
            </el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
        <el-table-column
          label="挂起"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button
              v-if="canSuspendApply(row)"
              link
              type="warning"
              @click.stop="suspendApply(row)"
            >
              挂起
            </el-button>
            <el-button
              v-else-if="canResumeApply(row)"
              link
              type="success"
              @click.stop="resumeApply(row)"
            >
              恢复
            </el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
      </template>
      <el-table-column
        v-if="!isHandle"
        label="快照"
        width="48"
        align="center"
        header-align="center"
        fixed="right"
        class-name="col-op-fn"
        label-class-name="col-op-fn"
      >
        <template #default="{ row }">
          <el-button v-if="row?.id" link type="primary" @click.stop="openSnapshots(row)">快照</el-button>
          <span v-else class="op-dash">—</span>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHandle"
        label="修改"
        width="48"
        align="center"
        header-align="center"
        fixed="right"
        class-name="col-op-fn"
        label-class-name="col-op-fn"
      >
        <template #default="{ row }">
          <el-button
            v-if="pageRef?.canEditRow?.(row)"
            link
            type="primary"
            @click.stop="onEditRow(row)"
          >
            修改
          </el-button>
          <span v-else class="op-dash">—</span>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHandle"
        label="删除"
        width="48"
        align="center"
        header-align="center"
        fixed="right"
        class-name="col-op-fn"
        label-class-name="col-op-fn"
      >
        <template #default="{ row }">
          <el-button
            v-if="pageRef?.canDeleteRow?.(row)"
            link
            type="danger"
            @click.stop="onRemoveRow(row)"
          >
            删除
          </el-button>
          <span v-else class="op-dash">—</span>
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
          <el-button
            v-if="pageRef?.showProgressAction?.(row)"
            link
            type="primary"
            @click.stop="onProgressRow(row)"
          >
            进度
          </el-button>
          <span v-else class="op-dash">—</span>
        </template>
      </el-table-column>
      <el-table-column
        label="预算"
        width="72"
        align="center"
        header-align="center"
        fixed="right"
        class-name="col-op-fn"
        label-class-name="col-op-fn"
      >
        <template #default="{ row }">
          <el-dropdown v-if="canBudgetMilestone(row)" trigger="click" @command="(c: string) => actBudget(row, c)">
            <el-button link type="primary" @click.stop>预算</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="budget_source">记录来源</el-dropdown-item>
                <el-dropdown-item command="budget_verify">记录核验</el-dropdown-item>
                <el-dropdown-item command="budget_occupy">记录占用</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <span v-else class="op-dash">—</span>
        </template>
      </el-table-column>
      <el-table-column
        label="历程"
        width="168"
        align="center"
        header-align="center"
        fixed="right"
        class-name="col-op-fn"
        label-class-name="col-op-fn"
      >
        <template #default="{ row }">
          <template v-if="row?.id">
            <el-button link type="primary" @click.stop="openTimeline(row)">申请</el-button>
            <el-button link type="primary" @click.stop="openChainHistory(row)">链</el-button>
            <el-button link type="primary" @click.stop="openSlots(row)">台份</el-button>
          </template>
          <span v-else class="op-dash">—</span>
        </template>
      </el-table-column>
      <template v-if="isHandle">
        <el-table-column
          label="进程"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button v-if="row?.id" link type="primary" @click.stop="openExtras(row)">进程</el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
        <el-table-column
          label="确认"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button
              v-if="canConfirmApply(row)"
              link
              type="success"
              @click.stop="confirmApply(row)"
            >
              确认
            </el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
        <el-table-column
          label="打印"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button v-if="row?.id" link type="primary" @click.stop="printPlan(row)">打印</el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
        <el-table-column
          label="Word"
          width="52"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button v-if="row?.id" link type="primary" @click.stop="exportWord(row)">Word</el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
        <el-table-column
          label="参数"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button
              v-if="isApplyConfirmed(row)"
              link
              type="primary"
              @click.stop="goDeviceParam(row)"
            >
              参数
            </el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
        <el-table-column
          label="作废"
          width="48"
          align="center"
          header-align="center"
          fixed="right"
          class-name="col-op-fn"
          label-class-name="col-op-fn"
        >
          <template #default="{ row }">
            <el-button
              v-if="canVoidApply(row)"
              link
              type="danger"
              @click.stop="voidApply(row)"
            >
              作废
            </el-button>
            <span v-else class="op-dash">—</span>
          </template>
        </el-table-column>
      </template>
    </template>
    <!-- 采购申请：从台账添加明细（保存自动关联）；处理：仅行内关联台账 -->
    <template v-if="!isHandle" #detail-toolbar-extra="{ readonly }">
      <el-button
        v-if="!readonly"
        type="primary"
        plain
        @click="openFromDevices"
      >
        从台账添加
      </el-button>
    </template>
    <template #detail-row-actions="{ row, readonly, reload, master }">
      <PurchaseItemDeviceLink
        :item-id="row.id ? String(row.id) : null"
        :readonly="readonly"
        :pending-links="Array.isArray(row._pending_links) ? row._pending_links : []"
        :initial-links="Array.isArray(row.linked_devices) ? row.linked_devices : []"
        :exclude-ids="docLinkedDeviceIds"
        @before-pick="refreshDocLinkedDeviceIds"
        @changed="reload"
        @stage="(devs) => stageItemDevices(row, devs)"
        @unstage="(id) => unstageItemDevice(row, id)"
      />
      <el-button
        v-if="isHandle && isLargePlanItem(row)"
        link
        type="primary"
        @click.stop="openItemLicense(row, master, readonly)"
      >
        证照
      </el-button>
    </template>
  </MasterDetailPage>

  <AssetDevicePicker
    v-if="!isHandle"
    v-model="fromDevicesVisible"
    multiple
    :exclude-ids="docLinkedDeviceIds"
    @confirm-many="onFromDevices"
  />

  <!-- 申请：填报快照查看（受理/打回固化内容） -->
  <PurchaseApplyTimelineDrawer v-model="timelineVisible" :plan-id="timelinePlanId" />

  <el-drawer
    v-model="slotVisible"
    title="台份"
    direction="rtl"
    size="720px"
    append-to-body
    destroy-on-close
  >
    <PurchaseUnitSlotPanel :plan-id="slotPlanId" :readonly="slotReadonly" />
  </el-drawer>

  <el-drawer
    v-if="!isHandle"
    v-model="snapshotListVisible"
    :title="snapshotListTitle"
    size="520px"
    destroy-on-close
    append-to-body
  >
    <div v-loading="snapshotListLoading">
      <el-table v-if="snapshotRows.length" :data="snapshotRows" border size="small" height="100%">
        <el-table-column label="类型" width="88" align="center" header-align="center">
          <template #default="{ row }">{{ snapshotTypeLabel(row.snapshot_type) }}</template>
        </el-table-column>
        <el-table-column prop="created_by_name" label="操作人" min-width="90" show-overflow-tooltip header-align="center" />
        <el-table-column label="时间" min-width="160" align="center" header-align="center">
          <template #default="{ row }">{{ formatSnapshotTime(row.created_at) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="64" align="center" header-align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openSnapshotDetail(row)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-else description="暂无填报快照" :image-size="64" />
    </div>
  </el-drawer>

  <AppModal
    v-if="!isHandle"
    v-model="snapshotDetailVisible"
    :title="snapshotDetailTitle"
    size="xl"
  >
    <div v-loading="snapshotDetailLoading" class="snapshot-detail">
      <template v-if="snapshotMaster">
        <el-descriptions :column="3" border size="small" class="snapshot-desc">
          <el-descriptions-item
            v-for="f in snapshotHeaderFields"
            :key="f.prop"
            :label="f.label"
          >
            {{ formatSnapshotField(snapshotMaster, f) }}
          </el-descriptions-item>
        </el-descriptions>
        <el-table :data="snapshotItems" border size="small" class="snapshot-items" max-height="360">
          <el-table-column type="index" label="序号" width="56" align="center" header-align="center" />
          <el-table-column
            v-for="f in snapshotItemFields"
            :key="f.prop"
            :prop="f.prop"
            :label="f.label"
            :min-width="f.width ?? 100"
            show-overflow-tooltip
            header-align="center"
          />
        </el-table>
      </template>
      <el-empty v-else-if="!snapshotDetailLoading" description="快照无内容" :image-size="64" />
    </div>
    <template #footer>
      <el-button @click="snapshotDetailVisible = false">关闭</el-button>
    </template>
  </AppModal>

  <template v-if="isHandle">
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
          :readonly="extrasReadonly || !activeAccepted || activeSuspended"
          show-complete-audit
          :audit-completed="activeAuditCompleted"
          :audit-rejected="activeAuditRejected"
          :complete-audit-url="activeId && activeAccepted && !activeSuspended ? `/purchase/plan/${activeId}/complete-audit` : ''"
          :reject-audit-url="activeId ? `/purchase/plan/${activeId}/reject-audit` : ''"
          :reject-audit-action-label="activeAccepted ? '整单不通过' : '打回'"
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
          :title="`打回意见：${activeRejectReason}`"
        />
      </div>
      <el-empty v-else description="请先选择一条申请单" />
    </el-drawer>
  </template>
</template>

<script setup lang="ts">
import { computed, inject, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import MasterDetailPage from '@/components/MasterDetailPage.vue'
import AppModal from '@/components/AppModal.vue'
import BizDocFilesPanel from '@/components/biz/BizDocFilesPanel.vue'
import BizManualAuditPanel from '@/components/biz/BizManualAuditPanel.vue'
import PurchaseItemDeviceLink from '@/components/purchase/PurchaseItemDeviceLink.vue'
import PurchaseApplyTimelineDrawer from '@/components/purchase/PurchaseApplyTimelineDrawer.vue'
import PurchaseUnitSlotPanel from '@/components/purchase/PurchaseUnitSlotPanel.vue'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'
import { collectLinkedDeviceIds } from '@/utils/collectLinkedDeviceIds'
import { getPageConfig } from '@/config/pageRegistry'
import { getDetailFields } from '@/config/pageSchemas'
import { printPlanDoc } from '@/utils/printDoc'
import http from '@/api/http'
import { downloadApiFile } from '@/utils/fileDownload'

const route = useRoute()
const router = useRouter()
/**
 * PUR-APPLY-SPLIT-01 + PLT-TAB-01：
 * 优先用 ModulePage 注入的冻结路径；异步挂载时 live route 可能已切到「采购申请」，
 * 若仍读 route.path 会把处理页冻成申请模式 → 受理/打回列消失、误出新增/修改。
 */
const injectedPath = inject<string | null>('moduleFrozenPath', null)
const frozenPath = (() => {
  if (injectedPath && injectedPath.startsWith('/')) return injectedPath
  const module = String(route.params.module ?? '')
  const page = String(route.params.page ?? '')
  const sub = route.params.sub != null && String(route.params.sub) !== '' ? String(route.params.sub) : ''
  if (module && page) return sub ? `/${module}/${page}/${sub}` : `/${module}/${page}`
  return route.path
})()
const config =
  getPageConfig(frozenPath) ??
  getPageConfig(frozenPath.includes('apply-handle') ? '/purchase/apply-handle' : '/purchase/apply')!
const isHandle = config.listMode === 'handle' || frozenPath.includes('apply-handle')
const pageRef = ref<InstanceType<typeof MasterDetailPage>>()
const fromDevicesVisible = ref(false)
const selectedId = computed(() => pageRef.value?.selectedId)
/** 本单已选台账：打开选择器时刷新，避免仅依赖暴露 ref 的惰性追踪 */
const docLinkedDeviceIds = ref<string[]>([])
function refreshDocLinkedDeviceIds() {
  const fromApi = pageRef.value?.linkedDeviceIds?.()
  docLinkedDeviceIds.value =
    fromApi ?? collectLinkedDeviceIds(pageRef.value?.items as Record<string, unknown>[] | undefined)
}
const extrasVisible = ref(false)
const extrasReadonly = ref(false)
const activeId = ref('')
const activeNo = ref('')
const activeApprovalStatus = ref('')
const activeAcceptStatus = ref('none')
const activeSuspended = ref(false)
const activeRejectReason = ref('')
const licenseVisible = ref(false)
const licenseItemId = ref('')
const licenseBizNo = ref('')
const licenseReadonly = ref(false)
const largeLicenseItems = ref<{ id: string; device_name: string }[]>([])

const snapshotListVisible = ref(false)
const snapshotListLoading = ref(false)
const snapshotListTitle = ref('填报快照')
const snapshotPlanId = ref('')
const snapshotRows = ref<Record<string, unknown>[]>([])
const snapshotDetailVisible = ref(false)
const snapshotDetailLoading = ref(false)
const snapshotDetailTitle = ref('快照详情')
const snapshotMaster = ref<Record<string, unknown> | null>(null)
const snapshotItems = ref<Record<string, unknown>[]>([])
const snapshotHeaderFields = [
  { prop: 'plan_code', label: '计划编号' },
  { prop: 'plan_year', label: '计划年度' },
  { prop: 'plan_type', label: '计划类型' },
  { prop: 'total_budget', label: '总金额(预算)' },
  { prop: 'applicant_name', label: '申报人' },
  { prop: 'fill_date', label: '申报日期' }
]
const snapshotItemFields = getDetailFields('purchase_plan_item')
  .filter((f) => ['device_name', 'quantity', 'unit', 'estimated_price', 'total_price', 'specification'].includes(f.prop))
  .map((f) => ({ prop: f.prop, label: f.label, width: f.width }))

function isLargePlanItem(row: Record<string, unknown> | null | undefined) {
  if (!row) return false
  const flag = row.is_large_equipment
  if (flag === true || flag === 1 || flag === '1' || flag === 'true') return true
  return row.large_equipment_class != null && String(row.large_equipment_class).trim() !== ''
}

const activeAuditCompleted = computed(() => activeApprovalStatus.value === 'approved')
const activeAuditRejected = computed(() => activeApprovalStatus.value === 'rejected')
const activeAccepted = computed(() => activeAcceptStatus.value === 'accepted')

function openFromDevices() {
  refreshDocLinkedDeviceIds()
  fromDevicesVisible.value = true
}

/** 已落库走 from-devices；新增未保存走本地明细+linked_device_ids，保存自动关联 */
async function onFromDevices(devices: Record<string, unknown>[]) {
  if (!devices.length) return
  const savedId = selectedId.value
  if (savedId) {
    try {
      const { data } = await http.post('/purchase/item-device/from-devices', {
        doc_entity_type: 'purchase_plan',
        doc_id: savedId,
        device_ids: devices.map((d) => d.id),
        client: 'web'
      })
      if (data.code !== 0 && data.code !== 200) {
        ElMessage.error(data.message || '添加失败')
        return
      }
      ElMessage.success('已从台账添加明细')
      await pageRef.value?.reloadMaster?.()
    } catch (e: unknown) {
      if ((e as { isBizError?: boolean })?.isBizError) return
      const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
      ElMessage.error(msg || '添加失败')
    }
    return
  }
  const result = pageRef.value?.appendItemsFromDevices?.(devices) ?? { added: 0, skipped: 0 }
  if (result.added === 0 && result.skipped > 0) {
    ElMessage.warning(`所选设备均已在本单明细中（跳过 ${result.skipped} 台）`)
    return
  }
  ElMessage.success(
    result.skipped
      ? `已添加 ${result.added} 条明细（跳过 ${result.skipped} 台），保存后写入台账关联`
      : `已添加 ${result.added} 条明细，保存后写入台账关联`
  )
}

function stageItemDevices(row: Record<string, unknown>, devices: Record<string, unknown>[]) {
  const idSet = new Set<string>(
    (Array.isArray(row.linked_device_ids) ? row.linked_device_ids : [])
      .map((v) => String(v))
      .filter(Boolean)
  )
  const pending = Array.isArray(row._pending_links)
    ? [...(row._pending_links as Record<string, unknown>[])]
    : []
  for (const d of devices) {
    const id = d.id != null ? String(d.id) : ''
    if (!id || idSet.has(id)) continue
    idSet.add(id)
    pending.push({
      device_id: id,
      device_code: d.device_code ?? '',
      device_name: d.device_name ?? ''
    })
  }
  row.linked_device_ids = [...idSet]
  row.linked_device_count = idSet.size
  row._pending_links = pending
  row.linked_devices = pending.map((p) => ({ ...p, _pending: true }))
}

function unstageItemDevice(row: Record<string, unknown>, deviceId: string) {
  const id = String(deviceId || '')
  if (!id) return
  row.linked_device_ids = (Array.isArray(row.linked_device_ids) ? row.linked_device_ids : [])
    .map((v) => String(v))
    .filter((v) => v && v !== id)
  row._pending_links = (Array.isArray(row._pending_links) ? row._pending_links : []).filter(
    (p) => String((p as Record<string, unknown>).device_id ?? '') !== id
  )
  row.linked_device_count = (row.linked_device_ids as string[]).length
  row.linked_devices = (row._pending_links as Record<string, unknown>[]).map((p) => ({
    ...p,
    _pending: true
  }))
}


type DetailApi = {
  openDetail?: (row: Record<string, unknown>, mode?: 'edit' | 'view') => Promise<void>
  remove?: (row: Record<string, unknown>) => void
  openProgress?: (row: Record<string, unknown>) => void
  reloadList?: () => void
  canEditRow?: (row: Record<string, unknown>) => boolean
  canDeleteRow?: (row: Record<string, unknown>) => boolean
  showProgressAction?: (row: Record<string, unknown>) => boolean
}

function detailApi(): DetailApi | null {
  return (pageRef.value as unknown as DetailApi | null) ?? null
}

async function onViewRow(row: Record<string, unknown>) {
  if (!row?.id) {
    ElMessage.warning('单据无效')
    return
  }
  const api = detailApi()
  if (!api?.openDetail) {
    ElMessage.warning('页面未就绪，请稍后重试')
    return
  }
  try {
    await api.openDetail(row, 'view')
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '打开查看失败')
  }
}

async function onEditRow(row: Record<string, unknown>) {
  if (!row?.id) {
    ElMessage.warning('单据无效')
    return
  }
  const api = detailApi()
  if (!api?.openDetail) {
    ElMessage.warning('页面未就绪，请稍后重试')
    return
  }
  try {
    await api.openDetail(row, 'edit')
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '打开失败')
  }
}

function onRemoveRow(row: Record<string, unknown>) {
  pageRef.value?.remove?.(row)
}

function onProgressRow(row: Record<string, unknown>) {
  pageRef.value?.openProgress?.(row)
}

const timelineVisible = ref(false)
const timelinePlanId = ref<string | null>(null)
function openTimeline(row: Record<string, unknown>) {
  if (!row?.id) return
  timelinePlanId.value = String(row.id)
  timelineVisible.value = true
}

const slotVisible = ref(false)
const slotPlanId = ref<string | null>(null)
const slotReadonly = ref(true)
function openSlots(row: Record<string, unknown>) {
  if (!row?.id) return
  slotPlanId.value = String(row.id)
  slotReadonly.value = isVoided(row)
  slotVisible.value = true
}

async function openChainHistory(row: Record<string, unknown>) {
  const { openPurchaseHistory } = await import('@/utils/purchaseHistory')
  void openPurchaseHistory('purchase_plan', row.id ? String(row.id) : null)
}

function isApplyConfirmed(row: Record<string, unknown>) {
  return String(row.apply_confirm_status ?? '') === 'confirmed'
}

function goDeviceParam(row: Record<string, unknown>) {
  if (!row?.id) return
  void router.push({ path: '/purchase/device-param', query: { planId: String(row.id) } })
}

function isVoided(row: Record<string, unknown>) {
  return String(row.void_status ?? '') === 'voided'
}

/** 审核完成：单据头已点「审核完成」（PLT-APPLY-UI-09） */
function isAuditComplete(row: Record<string, unknown>) {
  return String(row.approval_status ?? '') === 'approved'
}

function canConfirmApply(row: Record<string, unknown>) {
  return (
    Boolean(row?.id) &&
    !isApplyConfirmed(row) &&
    !isVoided(row) &&
    !isSuspended(row) &&
    isAuditComplete(row)
  )
}

function isSuspended(row: Record<string, unknown>) {
  return String(row.suspend_status ?? 'none') === 'suspended'
}

/** FILL-03：已保存且未作废即可记预算历程（可重复） */
function canBudgetMilestone(row: Record<string, unknown>) {
  return !!row?.id && !isVoided(row)
}

async function actBudget(row: Record<string, unknown>, event: string) {
  if (!canBudgetMilestone(row)) return
  const labels: Record<string, string> = {
    budget_source: '预算来源',
    budget_verify: '预算核验',
    budget_occupy: '预算占用'
  }
  const label = labels[event] || event
  try {
    await ElMessageBox.confirm(
      `确认记录「${label}」？仅写入历程快照，不改金额、不建预算池。`,
      '预算历程'
    )
    const { data } = await http.post(`/purchase/plan/${row.id}/budget/${event}`, { client: 'web' })
    if (data?.code != null && data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '记录失败')
      return
    }
    ElMessage.success(`已记录${label}`)
    pageRef.value?.reloadList?.()
  } catch (e: unknown) {
    if (e === 'cancel' || e === 'close') return
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '记录失败')
  }
}

/** 已提交（审批中）且未受理：受理与打回同门禁 */
function isSubmittedUnaccepted(row: Record<string, unknown>) {
  if (!row?.id || isVoided(row) || isApplyConfirmed(row) || isSuspended(row)) return false
  if (String(row.accept_status ?? 'none') === 'accepted') return false
  return String(row.approval_status ?? '') === 'pending'
}

function canAcceptApply(row: Record<string, unknown>) {
  return isSubmittedUnaccepted(row)
}

function canReturnApply(row: Record<string, unknown>) {
  return isSubmittedUnaccepted(row)
}

function canSuspendApply(row: Record<string, unknown>) {
  if (!row?.id || isVoided(row) || isSuspended(row)) return false
  if (String(row.approval_status ?? '') === 'rejected') return false
  const s = String(row.approval_status ?? '')
  return s === 'pending' || s === 'in_review' || s === 'approved'
}

function canResumeApply(row: Record<string, unknown>) {
  return Boolean(row?.id) && isSuspended(row) && !isVoided(row)
}

function snapshotTypeLabel(v: unknown) {
  const s = String(v ?? '')
  if (s === 'accept') return '受理'
  if (s === 'return') return '打回'
  return s || '-'
}

function formatSnapshotTime(v: unknown) {
  if (v == null || v === '') return '-'
  const s = String(v)
  const m = s.match(/^(\d{4}-\d{2}-\d{2}[ T]\d{2}:\d{2}(?::\d{2})?)/)
  if (m) return m[1].replace('T', ' ')
  return s
}

function formatSnapshotField(master: Record<string, unknown>, f: { prop: string }) {
  const v = master[f.prop]
  if (v == null || v === '') return '-'
  return String(v)
}

async function openSnapshots(row: Record<string, unknown>) {
  if (!row?.id) return
  snapshotPlanId.value = String(row.id)
  const code = row.plan_code != null ? String(row.plan_code) : ''
  snapshotListTitle.value = code ? `填报快照 · ${code}` : '填报快照'
  snapshotListVisible.value = true
  snapshotListLoading.value = true
  snapshotRows.value = []
  try {
    const { data } = await http.get(`/purchase/plan/${row.id}/fill-snapshots`)
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '加载快照失败')
      return
    }
    snapshotRows.value = (data.data ?? []) as Record<string, unknown>[]
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '加载快照失败')
  } finally {
    snapshotListLoading.value = false
  }
}

async function openSnapshotDetail(row: Record<string, unknown>) {
  if (!row?.id || !snapshotPlanId.value) return
  snapshotDetailVisible.value = true
  snapshotDetailLoading.value = true
  snapshotMaster.value = null
  snapshotItems.value = []
  snapshotDetailTitle.value = `快照详情 · ${snapshotTypeLabel(row.snapshot_type)}`
  try {
    const { data } = await http.get(
      `/purchase/plan/${snapshotPlanId.value}/fill-snapshots/${row.id}`
    )
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '加载快照详情失败')
      snapshotDetailVisible.value = false
      return
    }
    const payload = (data.data?.payload ?? {}) as {
      master?: Record<string, unknown>
      items?: Record<string, unknown>[]
    }
    snapshotMaster.value = payload.master ?? null
    snapshotItems.value = Array.isArray(payload.items) ? payload.items : []
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '加载快照详情失败')
    snapshotDetailVisible.value = false
  } finally {
    snapshotDetailLoading.value = false
  }
}

async function acceptApply(row: Record<string, unknown>) {
  if (!row?.id || !canAcceptApply(row)) return
  try {
    await ElMessageBox.confirm(
      '受理后将固化当前科室填报数据，之后方可审批与会签处理。是否继续？',
      '受理申请单',
      { type: 'warning', confirmButtonText: '确认受理' }
    )
    const { data } = await http.post(`/purchase/plan/${row.id}/accept`, { client: 'web' })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '受理失败')
      return
    }
    ElMessage.success('已受理')
    pageRef.value?.reloadList?.()
  } catch (e: unknown) {
    if (e === 'cancel' || e === 'close') return
    if ((e as { isBizError?: boolean })?.isBizError) return
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '受理失败')
  }
}

/** 下游前可作废；已驳回禁作废（PUR-APPLY-SUSPEND-01） */
function canVoidApply(row: Record<string, unknown>) {
  if (!row?.id || isVoided(row)) return false
  if (String(row.approval_status ?? '') === 'rejected') return false
  return true
}

async function suspendApply(row: Record<string, unknown>) {
  if (!row?.id || !canSuspendApply(row)) return
  try {
    const { value } = await ElMessageBox.prompt('请填写挂起原因', '挂起申请单', {
      type: 'warning',
      confirmButtonText: '确认挂起',
      inputPlaceholder: '挂起原因',
      inputValidator: (v: string) => (!!v && v.trim() ? true : '请填写挂起原因')
    })
    const { data } = await http.post(`/purchase/plan/${row.id}/suspend`, {
      client: 'web',
      comment: String(value || '').trim()
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '挂起失败')
      return
    }
    ElMessage.success('已挂起')
    pageRef.value?.reloadList?.()
  } catch (e: unknown) {
    if (e === 'cancel' || e === 'close') return
    if ((e as { isBizError?: boolean })?.isBizError) return
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '挂起失败')
  }
}

async function resumeApply(row: Record<string, unknown>) {
  if (!row?.id || !canResumeApply(row)) return
  try {
    await ElMessageBox.confirm('确认恢复该申请单的挂起？', '恢复挂起', { type: 'info' })
    const { data } = await http.post(`/purchase/plan/${row.id}/resume`, { client: 'web' })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '恢复失败')
      return
    }
    ElMessage.success('已恢复')
    pageRef.value?.reloadList?.()
  } catch (e: unknown) {
    if (e === 'cancel' || e === 'close') return
    if ((e as { isBizError?: boolean })?.isBizError) return
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '恢复失败')
  }
}

async function returnApply(row: Record<string, unknown>) {
  if (!row?.id || !canReturnApply(row)) return
  try {
    const { value } = await ElMessageBox.prompt('请填写打回意见', '打回申请单', {
      type: 'warning',
      confirmButtonText: '确认打回',
      inputPlaceholder: '打回意见',
      inputValidator: (v: string) => (!!v && v.trim() ? true : '请填写打回意见')
    })
    const { data } = await http.post(`/purchase/plan/${row.id}/reject-audit`, {
      client: 'web',
      comment: String(value || '').trim()
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '打回失败')
      return
    }
    ElMessage.success('已打回')
    pageRef.value?.reloadList?.()
  } catch (e: unknown) {
    if (e === 'cancel' || e === 'close') return
    if ((e as { isBizError?: boolean })?.isBizError) return
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '打回失败')
  }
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
  if (!pageRef.value?.selectedId) {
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
  activeAcceptStatus.value = String(row.accept_status ?? 'none')
  activeSuspended.value = String(row.suspend_status ?? 'none') === 'suspended'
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
.op-dash {
  color: var(--el-text-color-placeholder);
  display: inline-block;
  width: 100%;
  text-align: center;
}
.snapshot-detail {
  min-height: 120px;
}
.snapshot-desc {
  margin-bottom: 12px;
}
.snapshot-items {
  width: 100%;
}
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
