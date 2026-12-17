<template>
  <div class="lifecycle-panel">
    <div class="toolbar">
      <el-button size="small" :loading="loading" @click="load">刷新</el-button>
      <el-button v-if="!readonly" size="small" type="primary" @click="openLink">关联采购过程</el-button>
      <el-button size="small" @click="openHistNetwork">打开历程网</el-button>
      <el-button size="small" type="warning" plain @click="openHistBackfill">补采购历程</el-button>
    </div>
    <el-alert
      v-if="needsFormalLink"
      type="warning"
      :closable="false"
      show-icon
      class="formal-hint"
      title="合同链号可投影但未正式关联"
      :description="discoveredChainNo ? `发现链号 ${discoveredChainNo}；请入库完成或手工「关联采购过程」，查看态不会自动 formal。` : '请入库完成或手工关联采购过程；查看态不会自动 formal。'"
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
          <el-table-column label="尝试" width="70">
            <template #default="{ row }">{{ row.attemptNo != null ? `第${row.attemptNo}次` : '—' }}</template>
          </el-table-column>
          <el-table-column label="关联方式" width="110">
            <template #default="{ row }">{{ linkTypeLabel(row.linkType) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="阶段历程" name="flow">
        <div v-loading="loading" class="flow-board">
          <PageEmpty v-if="!flowLanes.length && !loading" description="暂无流程节点" :image-size="64" />
          <div v-for="lane in flowLanes" :key="lane.key" class="flow-lane">
            <div class="flow-lane__head">
              <div class="flow-lane__title">
                <span>{{ lane.title }}</span>
                <el-tag v-if="lane.attemptNo != null" size="small" class="ml">第{{ lane.attemptNo }}次</el-tag>
                <el-tag v-if="lane.interrupted" size="small" type="danger" class="ml">含中断</el-tag>
              </div>
              <el-button
                v-if="lane.chainId"
                link
                type="primary"
                size="small"
                @click="openDag({ chain_id: lane.chainId })"
              >
                查看 DAG
              </el-button>
            </div>
            <el-timeline class="flow-lane__timeline">
              <el-timeline-item
                v-for="(n, idx) in lane.nodes"
                :key="String(n.refId || n.bizNo || idx)"
                :type="timelineType(n.result)"
                :timestamp="formatTime(n.occurred_at)"
                placement="top"
              >
                <div class="flow-node">
                  <div class="flow-node__main">
                    <span class="flow-node__stage">{{ n.stageLabel || '节点' }}</span>
                    <el-tag size="small" :type="resultTag(n.result)">{{ displayResult(n) }}</el-tag>
                    <el-tag v-if="isInterrupt(n.result)" size="small" type="danger" class="ml">中断</el-tag>
                  </div>
                  <div class="flow-node__title">{{ n.title || '—' }}</div>
                  <div class="flow-node__meta">
                    <el-button v-if="canDrill(n)" link type="primary" @click="openDoc(n)">
                      {{ n.bizNo || '查看单据' }}
                    </el-button>
                    <span v-else class="muted">{{ n.bizNo || '—' }}</span>
                    <span v-if="n.linkType" class="muted ml">{{ linkTypeLabel(n.linkType) }}</span>
                  </div>
                  <div v-if="isInterrupt(n.result) && lane.nextAttemptHint" class="flow-node__fork">
                    → {{ lane.nextAttemptHint }}
                  </div>
                </div>
              </el-timeline-item>
            </el-timeline>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="历程泳道" name="swim">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          class="swim-hint"
          title="与历程网同源：阶段列 × 业务链行（对齐 purchase-process-network.html 冻结泳道示意）"
        />
        <div class="swim-toolbar">
          <el-button size="small" :loading="swimLoading" @click="loadSwim">刷新泳道</el-button>
          <el-button size="small" type="primary" link @click="openHistNetwork">打开历程网</el-button>
        </div>
        <PurchaseHistorySwimlane
          :swimlanes="swimlanes"
          :highlight-node-id="swimHighlight"
          :loading="swimLoading"
          empty-text="暂无泳道数据；请先关联采购业务链或点「打开历程网」补链路"
          @open-chain="(id) => openDag({ chain_id: id })"
          @select-node="onSwimSelect"
        />
      </el-tab-pane>
    </el-tabs>

    <div v-if="links.length" class="links">
      <div class="links-title">已关联业务链</div>
      <div v-for="l in links" :key="String(l.id)" class="link-row">
        <span>{{ l.chain_no }} · {{ l.chain_title || '' }}</span>
        <el-tag size="small" class="ml">{{ linkTypeLabel(l.link_type) }}</el-tag>
        <el-button link type="primary" size="small" @click="openDag(l)">查看 DAG</el-button>
        <el-button
          v-if="!readonly && l.link_type === 'backfill'"
          link
          type="danger"
          size="small"
          @click="unlink(l)"
        >
          解除
        </el-button>
      </div>
    </div>

    <AppModal v-model="dagVisible" title="采购链 DAG" size="lg">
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

    <AppModal v-model="linkVisible" title="关联采购业务链" size="sm">
      <el-form label-width="96px">
        <el-form-item label="业务链" required>
          <el-select
            v-model="linkForm.chain_id"
            filterable
            remote
            clearable
            placeholder="搜索链编号/标题"
            :remote-method="searchChains"
            :loading="chainLoading"
            style="width: 100%"
          >
            <el-option
              v-for="c in chainOptions"
              :key="String(c.id)"
              :label="`${c.chain_no} ${c.title || ''}`"
              :value="String(c.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="linkForm.remark" type="textarea" :rows="2" maxlength="200" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="linkVisible = false">取消</el-button>
        <el-button type="primary" :loading="linking" @click="submitLink">确定</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import PurchaseChainDagPanel from '@/components/purchase/PurchaseChainDagPanel.vue'
import PurchaseHistorySwimlane from '@/components/purchase/PurchaseHistorySwimlane.vue'
import type { SwimLane } from '@/components/purchase/PurchaseHistorySwimlane.vue'
import LifecycleDocDrawer, { type DrillConfig } from '@/components/asset/tabs/LifecycleDocDrawer.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { openPurchaseFocus } from '@/utils/purchaseHistory'

const props = withDefaults(
  defineProps<{ deviceId: string; readonly?: boolean }>(),
  { readonly: false }
)

const loading = ref(false)
const swimLoading = ref(false)
const needsFormalLink = ref(false)
const discoveredChainNo = ref('')
const linking = ref(false)
const chainLoading = ref(false)
const mainTab = ref('ledger')
const nodes = ref<Record<string, unknown>[]>([])
const links = ref<Record<string, unknown>[]>([])
const swimlanes = ref<SwimLane[]>([])
const swimHighlight = ref('')
const linkVisible = ref(false)
const dagVisible = ref(false)
const dagChainId = ref('')
const chainOptions = ref<Record<string, unknown>[]>([])
const linkForm = reactive({ chain_id: '', remark: '' })

const docVisible = ref(false)
const docRefTable = ref('')
const docRefId = ref('')
const docBizNo = ref('')
const docConfig = ref<DrillConfig | null>(null)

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
      { prop: 'business_chain_no', label: '业务链编号' }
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
      { prop: 'chain_no', label: '业务链编号' },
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
      { prop: 'entry_type', label: '类型' },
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
      { prop: 'loan_start', label: '开始' },
      { prop: 'loan_end', label: '结束' }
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
  purchase_biz_chain: {
    title: '采购业务链',
    url: '/purchase/biz-chain/{id}',
    fields: [
      { prop: 'chain_no', label: '链编号' },
      { prop: 'title', label: '标题' },
      { prop: 'status', label: '状态', dictType: 'purchase_chain_status' },
      { prop: 'remark', label: '备注' }
    ]
  },
  purchase_biz_attempt: {
    title: '采购尝试',
    url: '/purchase/biz-chain/{id}',
    fields: [
      { prop: 'chain_no', label: '链编号' },
      { prop: 'title', label: '标题' },
      { prop: 'status', label: '状态', dictType: 'purchase_attempt_status' }
    ]
  }
}

type FlowLane = {
  key: string
  title: string
  attemptNo: number | null
  chainId: string
  interrupted: boolean
  nextAttemptHint: string
  nodes: Record<string, unknown>[]
}

const flowLanes = computed<FlowLane[]>(() => {
  const groups = new Map<string, Record<string, unknown>[]>()
  for (const n of nodes.value) {
    const chain = String(n.chainNo || n.chain_no || '')
    const att = n.attemptNo != null ? String(n.attemptNo) : 'x'
    const key = `${chain}::${att}`
    if (!groups.has(key)) groups.set(key, [])
    groups.get(key)!.push(n)
  }
  const lanes: FlowLane[] = []
  const sortedKeys = [...groups.keys()].sort((a, b) => {
    const [ca, aa] = a.split('::')
    const [cb, bb] = b.split('::')
    if (ca !== cb) return ca.localeCompare(cb)
    const na = Number(aa)
    const nb = Number(bb)
    if (Number.isFinite(na) && Number.isFinite(nb)) return na - nb
    return aa.localeCompare(bb)
  })
  for (let i = 0; i < sortedKeys.length; i++) {
    const key = sortedKeys[i]
    const list = [...(groups.get(key) || [])].sort((x, y) =>
      String(x.occurred_at || '').localeCompare(String(y.occurred_at || ''))
    )
    const sample = list[0] || {}
    const attemptNo = sample.attemptNo != null ? Number(sample.attemptNo) : null
    const chainNo = String(sample.chainNo || sample.chain_no || '')
    const chainId = resolveChainId(chainNo)
    const interrupted = list.some((n) => isInterrupt(n.result))
    let nextAttemptHint = ''
    if (interrupted && i + 1 < sortedKeys.length) {
      const next = sortedKeys[i + 1]
      const nextAtt = next.split('::')[1]
      const nextNo = Number(nextAtt)
      nextAttemptHint = Number.isFinite(nextNo) ? `第 ${nextNo} 次尝试` : '后续尝试'
    }
    lanes.push({
      key,
      title: chainNo || '未关联链',
      attemptNo: Number.isFinite(attemptNo as number) ? attemptNo : null,
      chainId,
      interrupted,
      nextAttemptHint,
      nodes: list
    })
  }
  return lanes
})

function resolveChainId(chainNo: string) {
  if (!chainNo) return ''
  const hit = links.value.find((l) => String(l.chain_no) === chainNo)
  return hit?.chain_id ? String(hit.chain_id) : ''
}

function openDag(row: Record<string, unknown>) {
  dagChainId.value = String(row.chain_id || '')
  dagVisible.value = !!dagChainId.value
}

function formatTime(v: unknown) {
  if (v == null || v === '') return '—'
  return String(v).replace('T', ' ').slice(0, 19)
}

function linkTypeLabel(v: unknown) {
  return resolveCodedLabel({ dictType: 'lifecycle_link_type', value: v }) || '—'
}

function displayResult(row: Record<string, unknown>) {
  const label = row.resultLabel
  if (label != null && String(label) !== '' && /[\u4e00-\u9fff]/.test(String(label))) {
    return String(label)
  }
  const r = row.result
  return (
    resolveCodedLabel({ dictType: 'lifecycle_result', value: r }) ||
    resolveCodedLabel({ dictType: 'lifecycle_link_type', value: r }) ||
    resolveCodedLabel({ value: r }) ||
    '—'
  )
}

function resultTag(result: unknown) {
  const r = String(result ?? '')
  if (['passed', 'completed', 'approved', 'verified', 'returned', 'formal'].includes(r)) return 'success'
  if (['failed_bid', 'rejected', 'cancelled', 'closed', 'repacked'].includes(r)) return 'danger'
  return 'info'
}

function timelineType(result: unknown): 'primary' | 'success' | 'warning' | 'danger' | 'info' {
  const tag = resultTag(result)
  if (tag === 'success') return 'success'
  if (tag === 'danger') return 'danger'
  return 'primary'
}

function isInterrupt(result: unknown) {
  return ['failed_bid', 'rejected', 'cancelled', 'repacked'].includes(String(result ?? ''))
}

function resolveDrill(row: Record<string, unknown>): DrillConfig | undefined {
  const table = String(row.refTable ?? '')
  const stage = String(row.stage ?? '')
  if (table === 'purchase_plan_item' && stage === 'bargain') return BARGAIN_DRILL
  return DRILL_BY_TABLE[table]
}

function canDrill(row: Record<string, unknown>) {
  const table = String(row.refTable ?? '')
  const id = row.refId
  if (table === 'purchase_biz_attempt') return false
  return !!resolveDrill(row) && id != null && id !== ''
}

function openDoc(row: Record<string, unknown>) {
  const table = String(row.refTable ?? '')
  const cfg = resolveDrill(row)
  const id = row.refId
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
    ElMessage.info('请从「已关联业务链」查看 DAG')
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
    nodes.value = Array.isArray(payload.nodes) ? payload.nodes : []
    links.value = Array.isArray(payload.links) ? payload.links : []
    needsFormalLink.value = !!payload.needs_formal_link
    discoveredChainNo.value = payload.discovered_chain_no ? String(payload.discovered_chain_no) : ''
    if (mainTab.value === 'swim') await loadSwim()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载生命周期失败')
  } finally {
    loading.value = false
  }
}

/** AST-LC-SWIM-01：设备锚点聚焦 → 多链泳道（与历程网同源） */
async function loadSwim() {
  if (!props.deviceId) return
  swimLoading.value = true
  try {
    const { data } = await http.get('/purchase/history/focus', {
      params: {
        nodeType: 'device',
        nodeId: `device:${props.deviceId}`
      }
    })
    const body = (data?.data ?? data) as Record<string, unknown>
    swimlanes.value = (body.swimlanes as SwimLane[]) || []
    swimHighlight.value = String(body.highlight_node_id || `device:${props.deviceId}`)
  } catch (e: unknown) {
    swimlanes.value = []
    swimHighlight.value = ''
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载历程泳道失败')
  } finally {
    swimLoading.value = false
  }
}

function onSwimSelect(nodeId: string, nodeType: string) {
  swimHighlight.value = nodeId
  void openPurchaseFocus({
    nodeType: nodeType || 'doc',
    nodeId,
    prefer: 'network'
  })
}

async function searchChains(kw: string) {
  chainLoading.value = true
  try {
    const { data } = await http.get('/purchase/biz-chain/page', {
      params: { page: 1, size: 30, keyword: kw || undefined }
    })
    chainOptions.value = data.data?.records ?? []
  } finally {
    chainLoading.value = false
  }
}

function openHistNetwork() {
  if (!props.deviceId) return
  void openPurchaseFocus({
    nodeType: 'device',
    nodeId: `device:${props.deviceId}`,
    prefer: 'network'
  })
}

function openHistBackfill() {
  if (!props.deviceId) return
  void ElMessageBox.confirm(
    '将打开历程网并定位本设备；补录节点须三时戳确认锁定（PUR-BACKFILL-01 / HIST-NET H2）。是否继续？',
    '补采购历程',
    { type: 'info' }
  )
    .then(() =>
      openPurchaseFocus({
        nodeType: 'device',
        nodeId: `device:${props.deviceId}`,
        prefer: 'network'
      })
    )
    .catch(() => undefined)
}

function openLink() {
  linkForm.chain_id = ''
  linkForm.remark = ''
  linkVisible.value = true
  searchChains('')
}

async function submitLink() {
  if (!linkForm.chain_id) {
    ElMessage.warning('请选择业务链')
    return
  }
  linking.value = true
  try {
    await http.post(`/asset/device/${props.deviceId}/lifecycle/link`, {
      chain_id: linkForm.chain_id,
      remark: linkForm.remark || null,
      client: 'web'
    })
    ElMessage.success('已关联')
    linkVisible.value = false
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '关联失败')
  } finally {
    linking.value = false
  }
}

async function unlink(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认解除该事后补关联？', '提示', { type: 'warning' })
    await http.delete(`/asset/device/${props.deviceId}/lifecycle/link/${row.id}`, {
      data: { client: 'web' }
    })
    ElMessage.success('已解除')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '解除失败')
  }
}

watch(
  () => props.deviceId,
  () => load()
)

watch(mainTab, (tab) => {
  if (tab === 'swim' && !swimlanes.value.length) void loadSwim()
})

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
.flow-board {
  padding-right: 4px;
}
.flow-lane {
  margin-bottom: 18px;
  padding: 12px 14px 4px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-fill-color-blank);
}
.flow-lane__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}
.flow-lane__title {
  display: flex;
  align-items: center;
  font-size: 13px;
  font-weight: 600;
}
.flow-lane__timeline {
  padding-left: 4px;
}
.flow-node__main {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}
.flow-node__stage {
  font-weight: 600;
  font-size: 13px;
}
.flow-node__title {
  font-size: 13px;
  color: var(--el-text-color-regular);
  margin-bottom: 2px;
}
.flow-node__meta {
  display: flex;
  align-items: center;
  font-size: 12px;
}
.flow-node__fork {
  margin-top: 6px;
  font-size: 12px;
  color: var(--el-color-danger);
  border-left: 2px dashed var(--el-color-danger-light-5);
  padding-left: 8px;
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
.swim-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 10px;
}
</style>
