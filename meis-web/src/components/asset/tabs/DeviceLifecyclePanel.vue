<template>
  <div class="lifecycle-panel">
    <div class="toolbar">
      <el-button size="small" :loading="loading" @click="load">刷新</el-button>
    </div>
    <el-alert
      v-if="needsFormalLink"
      type="warning"
      :closable="false"
      show-icon
      class="formal-hint"
      title="已发现对应采购过程，尚未确认关联"
      :description="
        discoveredChainNo
          ? `发现采购过程编号 ${discoveredChainNo}；请到修改态「采购历程补录」关联。查看态只读。`
          : '请到修改态「采购历程补录」关联采购过程；查看态只读。'
      "
    />

    <el-tabs v-model="mainTab" class="lc-tabs">
      <el-tab-pane label="台账" name="ledger">
        <el-table v-loading="loading" :data="nodes" size="small" empty-text="暂无生命周期节点">
          <el-table-column prop="occurred_at" label="时间" min-width="150">
            <template #default="{ row }">{{ formatTime(row.occurred_at) }}</template>
          </el-table-column>
          <el-table-column prop="stageLabel" label="阶段" width="110" />
          <el-table-column prop="resultLabel" label="结果" min-width="180">
            <template #default="{ row }">
              <el-tag size="small" :type="resultTag(row.result)">{{ displayResult(row) }}</el-tag>
              <el-tag v-if="isInterrupt(row.result)" size="small" type="danger" class="ml">中断</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="title" label="摘要" min-width="180" show-overflow-tooltip />
          <el-table-column prop="bizNo" label="单号" min-width="130" show-overflow-tooltip>
            <template #default="{ row }">
              <el-button v-if="canDrill(row)" link type="primary" @click="openDoc(row)">
                {{ row.bizNo || '—' }}
              </el-button>
              <span v-else>{{ row.bizNo || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="台份编号" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">{{ row.slotNo || row.slot_no || '—' }}</template>
          </el-table-column>
          <el-table-column label="招标轮次" width="90">
            <template #default="{ row }">{{ row.attemptNo != null ? `第${row.attemptNo}次` : '—' }}</template>
          </el-table-column>
          <el-table-column label="关联方式" width="110">
            <template #default="{ row }">{{ linkTypeLabel(row.linkType) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="采购历程时间轴" name="purchase">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          class="swim-hint"
          :title="purchaseHint"
        />
        <div class="swim-toolbar">
          <el-radio-group v-model="purchaseViewMode" size="small">
            <el-radio-button value="timeline">时间轴</el-radio-button>
            <el-radio-button value="sandbox">沙盘</el-radio-button>
            <el-radio-button value="matrix">过程对照</el-radio-button>
            <el-radio-button value="lattice">立体探索（实验）</el-radio-button>
          </el-radio-group>
          <el-checkbox
            v-model="showEffectivePurchaseOnly"
            size="small"
            @change="persistShowEffectivePurchaseOnly(showEffectivePurchaseOnly)"
          >
            仅显示最终生效历程链
          </el-checkbox>
          <el-button size="small" :loading="loading" @click="reloadPurchaseViews">刷新</el-button>
          <el-button
            v-if="purchaseViewMode === 'timeline' || purchaseViewMode === 'sandbox'"
            size="small"
            @click="purchaseViewMode === 'sandbox' ? purchaseSandboxRef?.toggleChartFullscreen?.() : purchaseTimelineRef?.toggleChartFullscreen?.()"
          >全屏</el-button>
          <el-button size="small" type="primary" link @click="openHistNetwork">打开历程网</el-button>
          <el-dropdown
            v-if="purchaseViewMode === 'timeline'"
            trigger="click"
            :disabled="exporting"
            @command="(c: string) => onExport('purchase', c)"
          >
            <el-button size="small" :loading="exporting">
              导出
              <span class="caret">▾</span>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="html">导出交互图表 (HTML)</el-dropdown-item>
                <el-dropdown-item command="excel">导出 Excel 流水</el-dropdown-item>
                <el-dropdown-item command="pdf">导出 PDF 静态归档</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
        <PurchaseHistoryFreezeTimeline
          v-if="purchaseViewMode === 'timeline'"
          ref="purchaseTimelineRef"
          domain="purchase"
          layout-mode="flat"
          :events="purchaseNodes"
          :edges="purchaseEdges"
          :highlight-id="purchaseHighlightId"
          :loading="loading"
          empty-text="暂无采购历程时间点；请先关联采购过程或到修改态补录"
          @select="onPurchaseTimelineSelect"
          @open-doc="openDoc"
          @locate-slot="locateSlot"
          @locate-node="locatePurchaseNode"
        />
        <PurchaseHistorySandboxCanvas
          v-if="purchaseViewMode === 'sandbox'"
          ref="purchaseSandboxRef"
          :events="purchaseNodes"
          :edges="purchaseEdges"
          :highlight-id="purchaseHighlightId"
          @select="onTimelineSelect"
        />
        <div
          v-if="purchaseViewMode === 'sandbox'"
          class="slot-list"
        >
          <div class="slot-list__head">节点台份</div>
          <el-empty
            v-if="!selectedPurchaseNode"
            description="请选择时间轴节点，查看单据、明细和台份"
            :image-size="48"
          />
          <template v-else>
            <div class="slot-list__doc">
              <span>单据</span>
              <el-button
                v-if="canDrill(selectedPurchaseNode)"
                link
                type="primary"
                @click="openDoc(selectedPurchaseNode)"
              >
                {{ docCaption(selectedPurchaseNode) }}
              </el-button>
              <span v-else>{{ docCaption(selectedPurchaseNode) }}</span>
              <span class="muted">{{ selectedPurchaseNode.stageLabel || selectedPurchaseNode.stage || '' }}</span>
            </div>
            <el-table :data="selectedNodeItems" size="small" border empty-text="暂无明细">
              <el-table-column label="明细" min-width="180" show-overflow-tooltip>
                <template #default="{ row }">{{ itemCaption(row) }}</template>
              </el-table-column>
              <el-table-column label="台份编号" min-width="150" show-overflow-tooltip>
                <template #default="{ row }">{{ slotNos(row) }}</template>
              </el-table-column>
              <el-table-column label="台份状态" width="100">
                <template #default="{ row }">{{ slotStatus(row) }}</template>
              </el-table-column>
              <el-table-column label="序列号" min-width="120" show-overflow-tooltip>
                <template #default="{ row }">{{ slotSerial(row) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="140">
                <template #default="{ row }">
                  <el-button
                    v-if="firstSlotNo(row)"
                    link
                    type="primary"
                    @click="locateSlot(firstSlotNo(row), firstSlotChain(row))"
                  >
                    定位
                  </el-button>
                  <el-button
                    v-if="canDrill(selectedPurchaseNode)"
                    link
                    type="primary"
                    @click="openDoc(selectedPurchaseNode)"
                  >
                    查看
                  </el-button>
                  <span v-if="!firstSlotNo(row) && !canDrill(selectedPurchaseNode)" class="muted">—</span>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </div>
        <DevicePurchaseBranchViews
          v-if="purchaseViewMode === 'matrix' || purchaseViewMode === 'lattice'"
          ref="purchaseBranchRef"
          :device-id="deviceId"
          :mode="purchaseViewMode === 'lattice' ? 'lattice' : 'matrix'"
          :only-effective="showEffectivePurchaseOnly"
          :effective-chain-nos="[...effectiveChainNos]"
          @select-node="onBranchSelect"
          @open-chain="openHistChain"
        />
      </el-tab-pane>

      <el-tab-pane label="生命周期时间轴" name="hospital">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          class="swim-hint"
          title="院内过程：可用事件筛选；归属变更在调配中查看。挂起、继续仅维修过程显示。同一入库、出库、调拨会连线。"
        />
        <div class="swim-toolbar">
          <el-button size="small" :loading="loading" @click="load">刷新</el-button>
          <el-button size="small" @click="hospitalTimelineRef?.toggleChartFullscreen?.()">全屏</el-button>
          <el-dropdown trigger="click" :disabled="exporting" @command="(c: string) => onExport('hospital', c)">
            <el-button size="small" :loading="exporting">
              导出
              <span class="caret">▾</span>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="html">导出交互图表 (HTML)</el-dropdown-item>
                <el-dropdown-item command="excel">导出 Excel 流水</el-dropdown-item>
                <el-dropdown-item command="pdf">导出 PDF 静态归档</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
        <PurchaseHistoryFreezeTimeline
          ref="hospitalTimelineRef"
          domain="hospital"
          :device-id="deviceId"
          :events="hospitalNodes"
          :edges="hospitalEdges"
          :loading="loading"
          empty-text="暂无院内生命周期时间点"
          @select="onHospitalSelect"
        />
      </el-tab-pane>
    </el-tabs>

    <div v-if="links.length" class="links">
      <div class="links-title">已关联采购过程（只读）</div>
      <div v-for="l in links" :key="String(l.id)" class="link-row">
        <span>{{ l.chain_no }} · {{ l.chain_title || '' }}</span>
        <el-tag size="small" class="ml">{{ linkTypeLabel(l.link_type) }}</el-tag>
        <el-button link type="primary" size="small" @click="openDag(l)">查看招标轮次</el-button>
      </div>
    </div>

    <AppModal v-model="dagVisible" title="采购过程与招标轮次" size="lg">
      <PurchaseChainDagPanel
        v-if="dagChainId"
        :chain-id="dagChainId"
        :show-repack="false"
        :show-fork="false"
        @open-chain="(id) => (dagChainId = id)"
      />
    </AppModal>

    <LifecycleDocDrawer
      v-model="docVisible"
      :ref-table="docRefTable"
      :ref-id="docRefId"
      :biz-no="docBizNo"
      :config="docConfig"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import PurchaseChainDagPanel from '@/components/purchase/PurchaseChainDagPanel.vue'
import PurchaseHistoryFreezeTimeline from '@/components/purchase/PurchaseHistoryFreezeTimeline.vue'
import PurchaseHistorySandboxCanvas from '@/components/purchase/PurchaseHistorySandboxCanvas.vue'
import DevicePurchaseBranchViews from '@/components/purchase/DevicePurchaseBranchViews.vue'
import LifecycleDocDrawer, { type DrillConfig } from '@/components/asset/tabs/LifecycleDocDrawer.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { formatDisplayDateTime } from '@/utils/datetime'
import { openPurchaseFocus } from '@/utils/purchaseHistory'
import {
  effectivePurchaseChainNos,
  filterEffectivePurchaseNodes,
  filterLifecycleEdges,
  filterLifecycleNodes,
  persistShowEffectivePurchaseOnly,
  readShowEffectivePurchaseOnly,
  type LifecycleTimelineDomain
} from '@/utils/lifecycleTimelineDomain'
import { exportLifecycleExcel, exportLifecyclePdf } from '@/utils/lifecycleTimelineExport'
import {
  downloadInteractiveTimelineHtml,
  type TimelineExportSnapshot
} from '@/utils/lifecycleTimelineHtmlExport'

const props = withDefaults(
  defineProps<{ deviceId: string; readonly?: boolean }>(),
  { readonly: false }
)

const router = useRouter()
const loading = ref(false)
const exporting = ref(false)
const needsFormalLink = ref(false)
const discoveredChainNo = ref('')
const mainTab = ref('ledger')
const purchaseViewMode = ref<'timeline' | 'sandbox' | 'matrix' | 'lattice'>('timeline')
const purchaseHint = computed(() => {
  if (purchaseViewMode.value === 'timeline') {
    return '采购过程按本台台份与采购过程组装，时间只用于排布。单击节点只选中；点单号查看单据；悬停或单击连线看关系；空白处拖拽平移'
  }
  if (purchaseViewMode.value === 'sandbox') {
    return '采购过程按本台台份与采购过程组装，时间只用于排布。沙盘单击节点查看详情；拖空白处旋转，右键平移'
  }
  return '采购过程按本台台份与采购过程组装，时间只用于排布。单击节点查看详情'
})
const selectedPurchaseNode = ref<Record<string, unknown> | null>(null)
const purchaseHighlightId = ref('')
const purchaseBranchRef = ref<{ reload: () => Promise<void> } | null>(null)
const nodes = ref<Record<string, unknown>[]>([])
const lifecycleEdges = ref<Record<string, unknown>[]>([])
const links = ref<Record<string, unknown>[]>([])
const unitSlots = ref<Record<string, unknown>[]>([])
const showEffectivePurchaseOnly = ref(readShowEffectivePurchaseOnly())
const effectiveChainNos = computed(() => effectivePurchaseChainNos(unitSlots.value, props.deviceId))
const deviceCode = ref('')
const deviceName = ref('')
const dagVisible = ref(false)
const dagChainId = ref('')
const purchaseTimelineRef = ref<{
  getRootEl: () => HTMLElement | null
  getExportSnapshot: () => TimelineExportSnapshot
  toggleChartFullscreen: () => void
} | null>(null)
const purchaseSandboxRef = ref<{ toggleChartFullscreen: () => void } | null>(null)
const hospitalTimelineRef = ref<{
  getRootEl: () => HTMLElement | null
  getExportSnapshot: () => TimelineExportSnapshot
  toggleChartFullscreen: () => void
} | null>(null)

const docVisible = ref(false)
const docRefTable = ref('')
const docRefId = ref('')
const docBizNo = ref('')
const docConfig = ref<DrillConfig | null>(null)

const purchaseNodes = computed(() =>
  filterEffectivePurchaseNodes(
    filterLifecycleNodes(nodes.value, 'purchase'),
    unitSlots.value,
    props.deviceId,
    showEffectivePurchaseOnly.value
  )
)
const hospitalNodes = computed(() => filterLifecycleNodes(nodes.value, 'hospital'))
const purchaseEdges = computed(() => filterLifecycleEdges(lifecycleEdges.value, purchaseNodes.value))
const hospitalEdges = computed(() => filterLifecycleEdges(lifecycleEdges.value, hospitalNodes.value))

/** AST-LC-UX-02：富只读下钻配置 */
/** 议价与招标同表 purchase_plan_item，按 stage 分流 */
const BARGAIN_DRILL: DrillConfig = {
  title: '议价',
  url: '/purchase/project/approved-items/{id}/bargain',
  fields: [
    { prop: 'order_no', label: '订单号' },
    { prop: 'plan_code', label: '计划编码' },
    { prop: 'device_name', label: '设备名称' },
    { prop: 'bargain_meeting_location', label: '会议地点' },
    { prop: 'bargain_meeting_time', label: '会议时间' },
    { prop: 'bargain_meeting_conclusion', label: '会议结论' },
    { prop: 'bargain_review_result', label: '议价审核', dictType: 'bargain_review_result' },
    { prop: 'bargain_review_comment', label: '审核意见' },
    { prop: 'bargain_reviewed_at', label: '审核时间' },
    { prop: 'bargain_reviewed_by_name', label: '审核人' }
  ],
  tables: [
    {
      key: 'suppliers',
      title: '议价供应商',
      columns: [
        { prop: 'supplier_name', label: '供应商', minWidth: 140 },
        { prop: 'contact_name', label: '联系人' },
        { prop: 'contact_phone', label: '电话' },
        { prop: 'brand_model', label: '品牌型号', minWidth: 120 },
        { prop: 'quoted_price', label: '报价' },
        { prop: 'remark', label: '备注' }
      ]
    }
  ],
  fileEntityType: 'purchase_bargain'
}

const DRILL_BY_TABLE: Record<string, DrillConfig> = {
  purchase_plan_item: {
    kind: 'bidding',
    title: '招标',
    url: '/purchase/bidding/approved-items/{id}/detail',
    fields: [
      { prop: 'bidding_no', label: '招标单号' },
      { prop: 'plan_code', label: '计划编码' },
      { prop: 'device_name', label: '设备名称' },
      { prop: 'specification', label: '规格型号' },
      { prop: 'brand_intent', label: '意向品牌' },
      { prop: 'quantity', label: '数量' },
      { prop: 'total_price', label: '预算金额' },
      { prop: 'bidding_review_result', label: '招标结果', dictType: 'bidding_review_result' },
      { prop: 'bidding_review_comment', label: '审核意见' },
      { prop: 'bidding_reviewed_at', label: '审核时间' },
      { prop: 'bidding_reviewed_by_name', label: '审核人' }
    ],
    tables: [
      {
        key: 'suppliers',
        title: '供应商信息',
        columns: [
          { prop: 'supplier_name', label: '供应商', minWidth: 140 },
          { prop: 'contact_person', label: '联系人' },
          { prop: 'contact_phone', label: '电话' },
          { prop: 'brand', label: '品牌' },
          { prop: 'specification', label: '规格型号', minWidth: 120 },
          { prop: 'final_amount', label: '最终金额' },
          { prop: 'warranty_period', label: '质保期' },
          { prop: 'is_winner', label: '中标' }
        ]
      }
    ],
    fileEntityType: 'purchase_bidding'
  },
  purchase_plan: {
    title: '采购申请',
    url: '/purchase/plan/{id}',
    fields: [
      { prop: 'plan_code', label: '计划编码' },
      { prop: 'device_name', label: '设备名称' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'applicant_name', label: '申请人' },
      { prop: 'total_budget', label: '总预算' },
      { prop: 'justification', label: '申请理由' },
      { prop: 'approved_by_name', label: '批准人' },
      { prop: 'approved_at', label: '批准时间' },
      { prop: 'remark', label: '备注' }
    ],
    tables: [
      {
        key: 'items',
        title: '申请明细',
        columns: [
          { prop: 'device_name', label: '设备名称', minWidth: 140 },
          { prop: 'specification', label: '规格' },
          { prop: 'brand_intent', label: '品牌' },
          { prop: 'quantity', label: '数量' },
          { prop: 'estimated_price', label: '单价' },
          { prop: 'total_price', label: '金额' },
          { prop: 'bidding_no', label: '招标单号' },
          { prop: 'bidding_review_result', label: '招标结果', dictType: 'bidding_review_result' }
        ]
      }
    ],
    fileEntityType: 'purchase_plan',
    auditEntityType: 'purchase_plan',
    auditTitle: '整单审核进程',
    auditHeaderOnly: true
  },
  purchase_package: {
    title: '组包',
    url: '/purchase/package/{id}',
    fields: [
      { prop: 'package_no', label: '组包单号' },
      { prop: 'chain_no', label: '采购过程编号' },
      { prop: 'title', label: '标题' },
      { prop: 'package_lock_status', label: '锁定', dictType: 'package_lock_status' },
      { prop: 'self_check_status', label: '自查', dictType: 'self_check_status' },
      { prop: 'suspend_status', label: '挂起', dictType: 'suspend_status' },
      { prop: 'void_status', label: '作废', dictType: 'void_status' },
      { prop: 'created_at', label: '创建时间' }
    ],
    tables: [
      {
        key: 'items',
        title: '组包明细',
        columns: [
          { prop: 'device_name', label: '设备名称', minWidth: 140 },
          { prop: 'quantity', label: '数量' },
          { prop: 'plan_code', label: '申请编码' }
        ]
      }
    ],
    fileEntityType: 'purchase_package'
  },
  purchase_bid: {
    title: '标包/采购方式',
    url: '/purchase/bid/{id}',
    fields: [
      { prop: 'bid_no', label: '标包号' },
      { prop: 'package_no', label: '组包号' },
      { prop: 'chain_no', label: '采购过程编号' },
      { prop: 'title', label: '标题' },
      { prop: 'purchase_method', label: '采购方式', dictType: 'purchase_method' },
      { prop: 'self_check_status', label: '自查', dictType: 'self_check_status' },
      { prop: 'bid_publish_status', label: '发布', dictType: 'bid_publish_status' },
      { prop: 'bid_exec_status', label: '执行', dictType: 'bid_exec_status' },
      { prop: 'attempt_no', label: '轮次' },
      { prop: 'suspend_status', label: '挂起', dictType: 'suspend_status' },
      { prop: 'void_status', label: '作废', dictType: 'void_status' },
      { prop: 'remark', label: '备注' }
    ],
    fileEntityType: 'purchase_bid'
  },
  purchase_front_stage: {
    title: '招标前阶段',
    url: '/purchase/front-stage/{id}',
    fields: [
      { prop: 'stage_no', label: '单号' },
      { prop: 'stage', label: '阶段', dictType: 'lifecycle_stage' },
      { prop: 'result', label: '结果', dictType: 'lifecycle_result' },
      { prop: 'title', label: '标题' },
      { prop: 'remark', label: '备注' },
      { prop: 'occurred_at', label: '发生时间' }
    ],
    fileEntityType: 'purchase_front_stage'
  },
  /* TRACE-LINK：单计划采购项目（标包替身，非 BID-PACK 多申请组包） */
  purchase_project: {
    title: '采购项目',
    url: '/purchase/project/{id}',
    fields: [
      { prop: 'project_code', label: '项目编号' },
      { prop: 'project_name', label: '项目名称' },
      { prop: 'status', label: '状态', dictType: 'project_status' },
      { prop: 'approval_status', label: '审批', dictType: 'approval_status' },
      { prop: 'purchase_method', label: '采购方式', dictType: 'purchase_method' },
      { prop: 'total_amount', label: '金额' },
      { prop: 'bid_open_date', label: '开标日' },
      { prop: 'award_date', label: '定标日' },
      { prop: 'business_chain_no', label: '采购过程编号' }
    ],
    fileEntityType: 'purchase_project'
  },
  contract_payment: {
    title: '合同付款',
    url: '/purchase/contract/payments/{id}',
    fields: [
      { prop: 'payment_no', label: '付款单号' },
      { prop: 'contract_code', label: '合同编号' },
      { prop: 'payment_stage', label: '付款阶段', dictType: 'payment_stage' },
      { prop: 'payment_amount', label: '金额' },
      { prop: 'payment_ratio', label: '比例%' },
      { prop: 'status', label: '付款状态', dictType: 'payment_status' },
      { prop: 'confirm_status', label: '确认', dictType: 'payment_confirm_status' },
      { prop: 'approval_status', label: '审批', dictType: 'approval_status' },
      { prop: 'payment_date', label: '计划日期' },
      { prop: 'actual_payment_date', label: '实付日期' },
      { prop: 'remark', label: '备注' }
    ]
  },
  purchase_pre_device: {
    title: '预台账',
    url: '/purchase/pre-device/{id}',
    fields: [
      { prop: 'pre_no', label: '预台账号' },
      { prop: 'device_name', label: '设备名称' },
      { prop: 'status', label: '状态', dictType: 'pre_device_status' },
      { prop: 'chain_no', label: '采购过程编号' },
      { prop: 'converted_at', label: '转正时间' },
      { prop: 'remark', label: '备注' }
    ]
  },
  purchase_contract: {
    title: '采购合同',
    url: '/purchase/contract/{id}',
    fields: [
      { prop: 'contract_code', label: '合同编号' },
      { prop: 'contract_name', label: '合同名称' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'sign_date', label: '签订日期' },
      { prop: 'contract_amount', label: '合同金额' },
      { prop: 'paid_amount', label: '已付金额' },
      { prop: 'payment_progress', label: '付款进度%' },
      { prop: 'remark', label: '备注' }
    ],
    tables: [
      {
        key: 'items',
        title: '合同设备明细',
        columns: [
          { prop: 'device_name', label: '设备名称', minWidth: 140 },
          { prop: 'specification', label: '规格' },
          { prop: 'brand', label: '品牌' },
          { prop: 'quantity', label: '数量' },
          { prop: 'unit_price', label: '单价' },
          { prop: 'amount', label: '金额' }
        ]
      },
      {
        key: 'payments',
        title: '付款计划',
        columns: [
          { prop: 'payment_stage', label: '付款节点' },
          { prop: 'payment_no', label: '付款编号' },
          { prop: 'payment_ratio', label: '比例%' },
          { prop: 'payment_amount', label: '金额' },
          { prop: 'payment_date', label: '计划日期' },
          { prop: 'status', label: '状态', dictType: 'payment_status' },
          { prop: 'confirm_status', label: '确认', dictType: 'confirm_status' }
        ]
      }
    ],
    fileEntityType: 'purchase_contract'
  },
  purchase_acceptance: {
    title: '验收单',
    url: '/purchase/acceptance/{id}',
    fields: [
      { prop: 'acceptance_no', label: '验收单号' },
      { prop: 'acceptance_result', label: '整单结果', dictType: 'acceptance_result' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'acceptance_date', label: '验收日期' },
      { prop: 'remark', label: '备注' }
    ],
    tables: [
      {
        key: 'devices',
        title: '验收设备明细',
        columns: [
          { prop: 'device_name', label: '设备名称', minWidth: 140 },
          { prop: 'specification', label: '规格' },
          { prop: 'brand', label: '品牌' },
          { prop: 'quantity', label: '数量' },
          { prop: 'line_accept_result', label: '行结果', dictType: 'line_accept_result' },
          { prop: 'line_accept_reason', label: '原因', minWidth: 120 }
        ]
      },
      {
        key: 'items',
        title: '验收清单',
        columns: [
          { prop: 'item_name', label: '检查项', minWidth: 140 },
          { prop: 'check_standard', label: '标准', minWidth: 160 },
          { prop: 'check_result', label: '结果', dictType: 'acceptance_check_result' },
          { prop: 'remark', label: '备注' }
        ]
      },
      {
        key: 'members',
        title: '验收成员',
        columns: [
          { prop: 'member_role', label: '角色' },
          { prop: 'member_name', label: '成员' },
          { prop: 'acceptance_content', label: '内容', minWidth: 160 },
          { prop: 'acceptance_result', label: '结果', dictType: 'acceptance_result' }
        ]
      }
    ],
    fileEntityType: 'purchase_acceptance',
    auditEntityType: 'purchase_acceptance',
    auditTitle: '整单审核进程',
    auditHeaderOnly: true
  },
  device_entry: {
    title: '入库单',
    url: '/asset/entry/{id}',
    fields: [
      { prop: 'entry_no', label: '入库单号' },
      { prop: 'status', label: '状态', dictType: 'entry_status' },
      { prop: 'entry_date', label: '入库日期' },
      { prop: 'entry_type', label: '类型', dictType: 'entry_type' },
      { prop: 'remark', label: '备注' }
    ],
    tables: [
      {
        key: 'items',
        title: '入库明细',
        columns: [
          { prop: 'device_code', label: '设备编码' },
          { prop: 'device_name', label: '设备名称', minWidth: 140 },
          { prop: 'quantity', label: '数量' },
          { prop: 'remark', label: '备注' }
        ]
      }
    ],
    fileEntityType: 'device_entry'
  },
  device_outbound: {
    title: '出库单',
    url: '/asset/outbound/{id}',
    fields: [
      { prop: 'outbound_no', label: '出库单号' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'status', label: '状态' },
      { prop: 'outbound_date', label: '出库日期' },
      { prop: 'purpose', label: '用途' },
      { prop: 'receiver_name', label: '领用人' },
      { prop: 'remark', label: '备注' }
    ],
    tables: [
      {
        key: 'items',
        title: '出库明细',
        columns: [
          { prop: 'device_code', label: '设备编码' },
          { prop: 'device_name', label: '设备名称', minWidth: 140 },
          { prop: 'quantity', label: '数量' }
        ]
      }
    ],
    fileEntityType: 'device_outbound'
  },
  repair_workorder: {
    title: '维修工单',
    url: '/repair/workorder/{id}',
    fields: [
      { prop: 'wo_no', label: '工单号' },
      { prop: 'status', label: '状态', dictType: 'wo_status' },
      { prop: 'repair_sub_status', label: '子状态', dictType: 'repair_sub_status' },
      { prop: 'urgency_level', label: '紧急度', dictType: 'urgency_level' },
      { prop: 'fault_description', label: '故障描述' },
      { prop: 'solution_description', label: '处理措施' },
      { prop: 'labor_cost', label: '人工费' },
      { prop: 'parts_cost', label: '配件费' },
      { prop: 'total_cost', label: '合计' },
      { prop: 'verify_result', label: '验收结果' },
      { prop: 'verify_comment', label: '验收意见' },
      { prop: 'report_time', label: '报修时间' },
      { prop: 'repair_end_time', label: '完工时间' }
    ]
  },
  repair_high_apply: {
    title: '高额维修申请',
    url: '/repair/high-apply/{id}',
    fields: [
      { prop: 'apply_no', label: '申请单号' },
      { prop: 'status', label: '状态' },
      { prop: 'estimated_amount', label: '预估金额' },
      { prop: 'purchase_method', label: '拟采购方式' },
      { prop: 'economy_assess', label: '经济性评估' },
      { prop: 'wo_no', label: '关联工单' },
      { prop: 'confirmed_at', label: '确认时间' }
    ]
  },
  maintenance_execution: {
    title: '保养执行单',
    url: '/maintain/execution/{id}',
    fields: [
      { prop: 'execution_no', label: '执行单号' },
      { prop: 'plan_no', label: '计划单号' },
      { prop: 'status', label: '状态', dictType: 'maintain_exec_status' },
      { prop: 'executor_name', label: '执行人' },
      { prop: 'execute_start_time', label: '开始时间' },
      { prop: 'execute_end_time', label: '结束时间' },
      { prop: 'remark', label: '备注' }
    ],
    tables: [
      {
        key: 'items',
        title: '执行明细',
        columns: [
          { prop: 'device_code', label: '设备编码' },
          { prop: 'device_name', label: '设备名称' },
          { prop: 'overall_result', label: '结果' },
          { prop: 'issues_found', label: '发现问题', minWidth: 160 },
          { prop: 'remark', label: '备注' }
        ]
      }
    ]
  },
  inspection_execution: {
    title: '巡检执行单',
    url: '/inspect/execution/{id}',
    fields: [
      { prop: 'execution_no', label: '执行单号' },
      { prop: 'plan_no', label: '计划单号' },
      { prop: 'status', label: '状态', dictType: 'inspect_exec_status' },
      { prop: 'executor_name', label: '执行人' },
      { prop: 'execute_start_time', label: '开始时间' },
      { prop: 'remark', label: '备注' }
    ],
    tables: [
      {
        key: 'items',
        title: '执行明细',
        columns: [
          { prop: 'device_code', label: '设备编码' },
          { prop: 'device_name', label: '设备名称' },
          { prop: 'overall_result', label: '结果' },
          { prop: 'issues_found', label: '发现问题', minWidth: 160 }
        ]
      }
    ]
  },
  pm_execution: {
    title: 'PM 执行单',
    url: '/pm/execution/{id}',
    fields: [
      { prop: 'execution_no', label: '执行单号' },
      { prop: 'plan_no', label: '计划单号' },
      { prop: 'status', label: '状态', dictType: 'pm_exec_status' },
      { prop: 'executor_name', label: '执行人' },
      { prop: 'execute_start_time', label: '开始时间' },
      { prop: 'remark', label: '备注' }
    ],
    tables: [
      {
        key: 'items',
        title: '执行明细',
        columns: [
          { prop: 'device_code', label: '设备编码' },
          { prop: 'device_name', label: '设备名称' },
          { prop: 'overall_result', label: '结果' },
          { prop: 'issues_found', label: '发现问题', minWidth: 160 }
        ]
      }
    ]
  },
  metrology_execution: {
    title: '计量执行单',
    url: '/metrology/query/{id}',
    fields: [
      { prop: 'execution_no', label: '执行单号' },
      { prop: 'status', label: '状态', dictType: 'metrology_exec_status' },
      { prop: 'execute_start_time', label: '开始时间' },
      { prop: 'remark', label: '备注' }
    ],
    tables: [
      {
        key: 'items',
        title: '执行明细',
        columns: [
          { prop: 'device_code', label: '设备编码' },
          { prop: 'device_name', label: '设备名称' },
          { prop: 'overall_result', label: '结果' },
          { prop: 'certificate_no', label: '证书号' },
          { prop: 'remark', label: '备注' }
        ]
      }
    ]
  },
  inventory_check: {
    title: '盘点单',
    url: '/asset/inventory/{id}',
    fields: [
      { prop: 'check_no', label: '盘点单号' },
      { prop: 'check_name', label: '名称' },
      { prop: 'status', label: '状态', dictType: 'check_status' },
      { prop: 'check_type', label: '类型', dictType: 'check_type' },
      { prop: 'remark', label: '备注' }
    ]
  },
  shared_device_loan: {
    title: '借调单',
    url: '/shared/loan/{id}',
    fields: [
      { prop: 'loan_no', label: '借调单号' },
      { prop: 'status', label: '状态', dictType: 'loan_status' },
      { prop: 'from_dept_name', label: '借出科室' },
      { prop: 'to_dept_name', label: '借入科室' },
      { prop: 'approved_at', label: '审核通过' },
      { prop: 'billing_start_at', label: '计费起' },
      { prop: 'billing_end_at', label: '计费止' },
      { prop: 'loan_time', label: '借出时间' },
      { prop: 'loan_start', label: '计划开始' },
      { prop: 'loan_end', label: '计划结束' }
    ]
  },
  shared_device_return: {
    title: '归还单',
    url: '/shared/return/{id}',
    fields: [
      { prop: 'return_no', label: '归还单号' },
      { prop: 'status', label: '状态', dictType: 'return_status' },
      { prop: 'return_date', label: '归还日' },
      { prop: 'approved_at', label: '审核通过' },
      { prop: 'condition_desc', label: '状况说明' }
    ]
  },
  adverse_event: {
    title: '不良事件',
    url: '/qc/adverse/{id}',
    fields: [
      { prop: 'event_no', label: '事件单号' },
      { prop: 'status', label: '状态', dictType: 'adverse_status' },
      { prop: 'event_type', label: '类型' },
      { prop: 'severity_level', label: '严重程度' },
      { prop: 'event_description', label: '描述' },
      { prop: 'cause_analysis', label: '原因分析' },
      { prop: 'handle_measures', label: '处理措施' },
      { prop: 'report_time', label: '报告时间' }
    ]
  },
  device_scrap: {
    title: '报废单',
    url: '/asset/scrap/{id}',
    fields: [
      { prop: 'scrap_no', label: '报废单号' },
      { prop: 'status', label: '状态', dictType: 'scrap_status' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'scrap_date', label: '报废日期' },
      { prop: 'remark', label: '备注' }
    ]
  },
  asset_transfer: {
    title: '调拨单',
    url: '/asset/transfer/{id}',
    fields: [
      { prop: 'transfer_no', label: '调拨单号' },
      { prop: 'transfer_type', label: '类型', dictType: 'transfer_type' },
      { prop: 'status', label: '状态', dictType: 'transfer_status' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'transfer_date', label: '调拨日期' },
      { prop: 'reason', label: '原因' }
    ]
  },
  device_ownership_period: {
    title: '归属变更',
    url: '/asset/ownership-period/detail/{id}',
    fields: [
      { prop: 'owner_type', label: '归属类型', dictType: 'owner_type' },
      { prop: 'dept_name', label: '科室' },
      { prop: 'warehouse_name', label: '库房' },
      { prop: 'effective_from', label: '生效起' },
      { prop: 'effective_to', label: '生效止' },
      { prop: 'source_biz_no', label: '来源单号' },
      { prop: 'source_biz_type', label: '来源类型', dictType: 'ownership_source_biz_type' },
      { prop: 'change_reason', label: '变更原因', dictType: 'ownership_change_reason' },
      { prop: 'confirm_status', label: '确认状态', dictType: 'confirm_status' }
    ]
  },
  device_return: {
    title: '退库单',
    url: '/asset/return/{id}',
    fields: [
      { prop: 'return_no', label: '退库单号' },
      { prop: 'status', label: '状态', dictType: 'return_status' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'return_date', label: '退库日期' },
      { prop: 'reason', label: '原因' }
    ]
  },
  device_goods_return: {
    title: '退货单',
    url: '/asset/goods-return/{id}',
    fields: [
      { prop: 'return_no', label: '退货单号' },
      { prop: 'status', label: '状态', dictType: 'goods_return_status' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'return_date', label: '退货日期' },
      { prop: 'reason', label: '原因' }
    ]
  },
  purchase_biz_chain: {
    title: '采购过程',
    url: '/purchase/biz-chain/{id}',
    fields: [
      { prop: 'chain_no', label: '采购过程编号' },
      { prop: 'title', label: '标题' },
      { prop: 'status', label: '状态', dictType: 'purchase_chain_status' },
      { prop: 'remark', label: '备注' }
    ]
  },
  purchase_biz_attempt: {
    title: '招标轮次',
    url: '/purchase/biz-chain/{id}',
    fields: [
      { prop: 'chain_no', label: '采购过程编号' },
      { prop: 'title', label: '标题' },
      { prop: 'status', label: '状态', dictType: 'purchase_attempt_status' }
    ]
  }
}

function openDag(row: Record<string, unknown>) {
  dagChainId.value = String(row.chain_id || '')
  dagVisible.value = !!dagChainId.value
}

function formatTime(v: unknown) {
  if (v == null || v === '') return '—'
  return formatDisplayDateTime(v)
}

function linkTypeLabel(v: unknown) {
  return resolveCodedLabel({ dictType: 'lifecycle_link_type', value: v }) || '—'
}

function displayResult(row: Record<string, unknown>) {
  const r = row.result
  const fromResult = resolveCodedLabel({ dictType: 'lifecycle_result', value: r })
  if (fromResult && !String(fromResult).startsWith('未知(') && fromResult !== '—') return fromResult
  const fromLink = resolveCodedLabel({ dictType: 'lifecycle_link_type', value: r })
  if (fromLink && !String(fromLink).startsWith('未知(') && fromLink !== '—') return fromLink
  const label = row.resultLabel
  if (label != null && String(label) !== '' && /[\u4e00-\u9fff]/.test(String(label))) {
    return String(label)
  }
  return resolveCodedLabel({ value: r }) || '—'
}

function rewriteLifecycleNode(n: Record<string, unknown>) {
  const title = String(n.title || '')
  if (title.startsWith('关联采购链 ')) n.title = `已关联采购过程 ${title.slice('关联采购链 '.length)}`
  if (title.startsWith('合同链号可投影但未正式关联')) {
    n.title = title.replace('合同链号可投影但未正式关联', '已发现尚未确认关联')
  }
  if (n.stageLabel === '关联采购链') n.stageLabel = '关联采购过程'
  if (n.resultLabel === '入库正式关联') n.resultLabel = '入库时已关联'
  if (n.resultLabel === '可投影未正式关联') n.resultLabel = '已发现尚未确认关联'
  return n
}

function resultTag(result: unknown) {
  const r = String(result ?? '')
  if (['passed', 'completed', 'approved', 'verified', 'returned', 'formal'].includes(r)) return 'success'
  if (['failed_bid', 'rejected', 'cancelled', 'closed', 'repacked'].includes(r)) return 'danger'
  return 'info'
}

function isInterrupt(result: unknown) {
  return ['failed_bid', 'rejected', 'cancelled', 'repacked'].includes(String(result ?? ''))
}

function drillTable(row: Record<string, unknown>) {
  const origin = String(row.originTable || row.origin_table || '')
  if (origin && origin !== 'sys_doc_change_log') return origin
  return String(row.refTable ?? '')
}

function drillId(row: Record<string, unknown>) {
  const origin = String(row.originTable || row.origin_table || '')
  if (origin && origin !== 'sys_doc_change_log' && row.originId != null && row.originId !== '') {
    return row.originId
  }
  return row.refId
}

function resolveDrill(row: Record<string, unknown>): DrillConfig | undefined {
  const table = drillTable(row)
  const stage = String(row.stage ?? '')
  if (table === 'purchase_plan_item' && stage === 'bargain') return BARGAIN_DRILL
  return DRILL_BY_TABLE[table]
}

function canDrill(row: Record<string, unknown>) {
  const table = drillTable(row)
  const id = drillId(row)
  if (table === 'purchase_biz_attempt') return false
  return !!resolveDrill(row) && id != null && id !== ''
}

function openDoc(row: Record<string, unknown>) {
  const table = drillTable(row)
  const cfg = resolveDrill(row)
  const id = drillId(row)
  if (!cfg || id == null || id === '') {
    ElMessage.info('该节点暂无详情')
    return
  }
  if (table === 'purchase_biz_attempt') {
    const chain = links.value.find((l) => String(l.chain_no) === String(row.chainNo || row.bizNo))
    if (chain?.chain_id) {
      openDag(chain)
      return
    }
    ElMessage.info('请从「已关联采购过程」查看招标轮次')
    return
  }
  docRefTable.value = table
  docRefId.value = String(id)
  docBizNo.value = row.bizNo ? String(row.bizNo) : ''
  docConfig.value = cfg
  docVisible.value = true
}

async function load() {
  if (!props.deviceId) return
  loading.value = true
  try {
    const { data } = await http.get(`/asset/device/${props.deviceId}/lifecycle`)
    const payload = data.data ?? {}
    nodes.value = Array.isArray(payload.nodes)
      ? (payload.nodes as Record<string, unknown>[]).map((n) => rewriteLifecycleNode({ ...n }))
      : []
    lifecycleEdges.value = Array.isArray(payload.edges) ? payload.edges : []
    links.value = Array.isArray(payload.links) ? payload.links : []
    unitSlots.value = Array.isArray(payload.unit_slots) ? payload.unit_slots : []
    selectedPurchaseNode.value = null
    purchaseHighlightId.value = ''
    needsFormalLink.value = !!payload.needs_formal_link
    discoveredChainNo.value = payload.discovered_chain_no ? String(payload.discovered_chain_no) : ''
    deviceCode.value = payload.device_code ? String(payload.device_code) : ''
    deviceName.value = payload.device_name ? String(payload.device_name) : ''
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载生命周期失败')
  } finally {
    loading.value = false
  }
}

/** AST-LC-TIMELINE-01：沙盘节点点击 → 有单据则下钻，否则打开历程网 */
function onTimelineSelect(row: Record<string, unknown>) {
  selectedPurchaseNode.value = row
  purchaseHighlightId.value = String(row.nodeKey || '')
  if (canDrill(row)) {
    openDoc(row)
    return
  }
  if (row.chainNo || links.value.length) {
    openHistNetwork()
  }
}

/** AST-LC-PUR-INTERACT-01：采购时间轴单击只选中，打开单据另走入口 */
function onPurchaseTimelineSelect(row: Record<string, unknown>) {
  selectedPurchaseNode.value = row
  purchaseHighlightId.value = String(row.nodeKey || '')
}

function locatePurchaseNode(nodeKey: string) {
  if (!nodeKey) return
  const hit = purchaseNodes.value.find((n) => String(n.nodeKey || '') === nodeKey)
  if (!hit) return
  selectedPurchaseNode.value = hit
  purchaseHighlightId.value = nodeKey
}

const selectedNodeItems = computed(() => {
  const items = selectedPurchaseNode.value?.items
  return Array.isArray(items) ? (items as Record<string, unknown>[]) : []
})

function docCaption(row: Record<string, unknown>) {
  const no = String(row.bizNo || '').trim()
  const title = String(row.title || '').trim()
  if (no && title && !title.includes(no)) return `${no} ${title}`
  return no || title || '—'
}

function itemCaption(row: Record<string, unknown>) {
  const no = String(row.item_no || '').trim()
  const name = String(row.item_name || '').trim()
  if (no && name) return `${no} ${name}`
  return no || name || '—'
}

function itemSlots(row: Record<string, unknown>) {
  return Array.isArray(row.slots) ? (row.slots as Record<string, unknown>[]) : []
}

function firstSlotNo(row: Record<string, unknown>) {
  const hit = itemSlots(row)[0]
  return hit?.slot_no ? String(hit.slot_no) : ''
}

function firstSlotChain(row: Record<string, unknown>) {
  const hit = itemSlots(row)[0]
  return hit?.chain_no ? String(hit.chain_no) : ''
}

function slotNos(row: Record<string, unknown>) {
  const nos = itemSlots(row).map((s) => String(s.slot_no || '')).filter(Boolean)
  return nos.length ? nos.join('、') : '—'
}

function slotStatus(row: Record<string, unknown>) {
  const hit = itemSlots(row)[0]
  if (!hit) return '—'
  return (
    String(hit.status_label || '') ||
    resolveCodedLabel({ dictType: 'purchase_unit_slot_status', value: hit.status }) ||
    '—'
  )
}

function slotSerial(row: Record<string, unknown>) {
  const sns = itemSlots(row).map((s) => String(s.serial_number || '')).filter(Boolean)
  return sns.length ? sns.join('、') : '—'
}

function locateSlot(slotNo: string, chainNo = '') {
  if (!slotNo) return
  const hits = purchaseNodes.value.filter((n) => {
    const sameSlot = String(n.slotNo || n.slot_no || '') === slotNo
    const sameChain = !chainNo || String(n.chainNo || n.chain_no || '') === chainNo
    return sameSlot && sameChain
  })
  const fallback = hits.length
    ? hits
    : purchaseNodes.value.filter((n) => String(n.slotNo || n.slot_no || '') === slotNo)
  if (!fallback.length) {
    ElMessage.info('本轴暂无该台份对应节点')
    return
  }
  const current = selectedPurchaseNode.value
  const currentSlot = current ? String(current.slotNo || current.slot_no || '') : ''
  const hit =
    current && currentSlot === slotNo
      ? current
      : fallback[fallback.length - 1]
  selectedPurchaseNode.value = hit
  purchaseHighlightId.value = String(hit.nodeKey || '')
}

/** 院内轴：仅下钻单据，不跳历程网 */
function onHospitalSelect(row: Record<string, unknown>) {
  if (canDrill(row)) openDoc(row)
}

function openHistNetwork() {
  if (!props.deviceId) return
  void openPurchaseFocus({
    nodeType: 'device',
    nodeId: `device:${props.deviceId}`,
    prefer: 'network'
  })
}

function reloadPurchaseViews() {
  void load()
  if (purchaseViewMode.value === 'matrix' || purchaseViewMode.value === 'lattice') {
    void purchaseBranchRef.value?.reload()
  }
}

function openHistChain(chainId: string) {
  if (!chainId) return
  void router.push({ path: '/purchase/history/chain', query: { chainId } })
}

function onBranchSelect(nodeId: string, nodeType: string, raw?: Record<string, unknown>) {
  const table = String(raw?.doc_type || raw?.table || '')
  const id = raw?.doc_id || (nodeId.startsWith('doc:') ? nodeId.split(':').slice(2).join(':') : raw?.id)
  if (table && id && resolveDrill({ refTable: table, stage: raw?.stage })) {
    openDoc({
      refTable: table,
      refId: id,
      bizNo: raw?.doc_no || raw?.label,
      stage: raw?.stage
    })
    return
  }
  if (nodeId.startsWith('doc:')) {
    const parts = nodeId.split(':')
    if (parts.length >= 3 && resolveDrill({ refTable: parts[1], stage: raw?.stage })) {
      openDoc({
        refTable: parts[1],
        refId: parts.slice(2).join(':'),
        bizNo: raw?.doc_no || raw?.label,
        stage: raw?.stage
      })
      return
    }
  }
  if (nodeType === 'chain') {
    const cid = String(raw?.chain_id || (nodeId.startsWith('chain:') ? nodeId.slice(6) : ''))
    if (cid) {
      openHistChain(cid)
      return
    }
  }
  ElMessage.info('该对象暂无单据详情')
}

async function onExport(domain: LifecycleTimelineDomain, cmd: string) {
  const list = domain === 'hospital' ? hospitalNodes.value : purchaseNodes.value
  if (!list.length) {
    ElMessage.warning('暂无事件可导出')
    return
  }
  exporting.value = true
  try {
    const meta = {
      deviceCode: deviceCode.value,
      deviceName: deviceName.value,
      domain,
      nodes: list
    }
    const ref = domain === 'hospital' ? hospitalTimelineRef.value : purchaseTimelineRef.value
    if (cmd === 'html') {
      const snapshot = ref?.getExportSnapshot?.()
      if (!snapshot?.points?.length) {
        ElMessage.warning('图表尚未就绪，请稍后再试')
        return
      }
      downloadInteractiveTimelineHtml({ ...meta, snapshot })
      ElMessage.success('已导出交互图表 HTML（可用浏览器打开拖拽查看）')
      return
    }
    if (cmd === 'excel') {
      exportLifecycleExcel(meta)
      ElMessage.success('已导出 Excel')
      return
    }
    await exportLifecyclePdf({
      ...meta,
      captureEl: ref?.getRootEl?.() || null
    })
    ElMessage.success('已导出 PDF 静态归档')
  } catch (e) {
    console.error(e)
    ElMessage.error('导出失败')
  } finally {
    exporting.value = false
  }
}

watch(
  () => props.deviceId,
  () => load()
)

onMounted(load)
</script>

<style scoped>
.lifecycle-panel {
  padding: 4px 0 12px;
}
.toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}
.formal-hint {
  margin-bottom: 10px;
}
.lc-tabs :deep(.el-tabs__header) {
  margin-bottom: 12px;
}
.swim-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
  align-items: center;
}
.slot-list {
  margin-top: 12px;
}
.slot-list__head {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}
.slot-list__doc {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 8px;
  font-size: 13px;
}
.slot-list .muted {
  color: var(--el-text-color-secondary);
}
.caret {
  margin-left: 4px;
  font-size: 10px;
  opacity: 0.7;
}
.muted {
  color: var(--el-text-color-secondary);
}
.links {
  margin-top: 16px;
  padding-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
}
.links-title {
  font-size: 13px;
  color: var(--el-text-color-secondary);
  margin-bottom: 8px;
}
.link-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  margin-bottom: 6px;
}
.ml {
  margin-left: 4px;
}
.swim-hint {
  margin-bottom: 10px;
}
</style>
