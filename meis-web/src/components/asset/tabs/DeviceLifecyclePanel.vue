<template>
  <div class="lifecycle-panel">
    <div class="toolbar">
      <el-button size="small" :loading="loading" @click="load">刷新</el-button>
      <el-button v-if="!readonly" size="small" type="primary" @click="openLink">关联采购过程</el-button>
    </div>

    <el-table v-loading="loading" :data="nodes" size="small" empty-text="暂无生命周期节点" max-height="520">
      <el-table-column prop="occurred_at" label="时间" min-width="150">
        <template #default="{ row }">{{ formatTime(row.occurred_at) }}</template>
      </el-table-column>
      <el-table-column prop="stageLabel" label="阶段" width="110" />
      <el-table-column prop="resultLabel" label="结果" width="150">
        <template #default="{ row }">
          <el-tag size="small" :type="resultTag(row.result)">{{ displayResult(row) }}</el-tag>
          <el-tag v-if="isInterrupt(row.result)" size="small" type="danger" class="ml">中断</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="摘要" min-width="180" show-overflow-tooltip />
      <el-table-column prop="bizNo" label="单号" min-width="130" show-overflow-tooltip>
        <template #default="{ row }">
          <el-button
            v-if="canDrill(row)"
            link
            type="primary"
            @click="openDoc(row)"
          >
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

    <AppModal v-model="docVisible" :title="docTitle" size="lg">
      <div v-loading="docLoading" class="doc-drill">
        <el-descriptions v-if="docDetail" :column="2" border size="small">
          <el-descriptions-item
            v-for="f in docFields"
            :key="f.prop"
            :label="f.label"
          >
            <StatusTag
              v-if="f.dictType && docDetail[f.prop] != null && docDetail[f.prop] !== ''"
              :value="docDetail[f.prop]"
              :prop="f.prop"
              :dict-type="f.dictType"
            />
            <template v-else>{{ formatDocCell(f.prop, docDetail[f.prop]) }}</template>
          </el-descriptions-item>
        </el-descriptions>
        <PageEmpty v-else-if="!docLoading" description="暂无单据详情" :image-size="64" />
      </div>
      <template #footer>
        <el-button type="primary" @click="docVisible = false">关闭</el-button>
      </template>
    </AppModal>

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
import StatusTag from '@/components/table/StatusTag.vue'
import PurchaseChainDagPanel from '@/components/purchase/PurchaseChainDagPanel.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/datetime'

const props = withDefaults(
  defineProps<{ deviceId: string; readonly?: boolean }>(),
  { readonly: false }
)

const loading = ref(false)
const linking = ref(false)
const chainLoading = ref(false)
const nodes = ref<Record<string, unknown>[]>([])
const links = ref<Record<string, unknown>[]>([])
const linkVisible = ref(false)
const dagVisible = ref(false)
const dagChainId = ref('')
const chainOptions = ref<Record<string, unknown>[]>([])
const linkForm = reactive({ chain_id: '', remark: '' })

const docVisible = ref(false)
const docLoading = ref(false)
const docDetail = ref<Record<string, unknown> | null>(null)
const docRow = ref<Record<string, unknown> | null>(null)

/** AST-LC-UX-01：refTable → 详情 API（网关去 /api 前缀由 http 基址处理） */
const DRILL_BY_TABLE: Record<string, { url: string; title: string; fields: { prop: string; label: string; dictType?: string }[] }> = {
  repair_workorder: {
    url: '/repair/workorder/{id}',
    title: '维修工单',
    fields: [
      { prop: 'wo_no', label: '工单号' },
      { prop: 'status', label: '状态', dictType: 'wo_status' },
      { prop: 'fault_description', label: '故障描述' },
      { prop: 'assigned_user_name', label: '工程师' },
      { prop: 'report_time', label: '报修时间' }
    ]
  },
  maintenance_execution: {
    url: '/maintain/execution/{id}',
    title: '保养执行单',
    fields: [
      { prop: 'execution_no', label: '执行单号' },
      { prop: 'plan_no', label: '计划单号' },
      { prop: 'status', label: '状态', dictType: 'maintain_exec_status' },
      { prop: 'execute_start_time', label: '开始时间' },
      { prop: 'remark', label: '备注' }
    ]
  },
  inspection_execution: {
    url: '/inspect/execution/{id}',
    title: '巡检执行单',
    fields: [
      { prop: 'execution_no', label: '执行单号' },
      { prop: 'plan_no', label: '计划单号' },
      { prop: 'status', label: '状态', dictType: 'inspect_exec_status' },
      { prop: 'execute_start_time', label: '开始时间' },
      { prop: 'remark', label: '备注' }
    ]
  },
  pm_execution: {
    url: '/pm/execution/{id}',
    title: 'PM 执行单',
    fields: [
      { prop: 'execution_no', label: '执行单号' },
      { prop: 'plan_no', label: '计划单号' },
      { prop: 'status', label: '状态', dictType: 'pm_exec_status' },
      { prop: 'execute_start_time', label: '开始时间' },
      { prop: 'remark', label: '备注' }
    ]
  },
  metrology_execution: {
    url: '/metrology/query/{id}',
    title: '计量执行单',
    fields: [
      { prop: 'execution_no', label: '执行单号' },
      { prop: 'status', label: '状态', dictType: 'metrology_exec_status' },
      { prop: 'execute_start_time', label: '开始时间' },
      { prop: 'remark', label: '备注' }
    ]
  },
  inventory_check: {
    url: '/asset/inventory/{id}',
    title: '盘点单',
    fields: [
      { prop: 'check_no', label: '盘点单号' },
      { prop: 'check_name', label: '名称' },
      { prop: 'status', label: '状态', dictType: 'check_status' },
      { prop: 'check_type', label: '类型', dictType: 'check_type' },
      { prop: 'remark', label: '备注' }
    ]
  },
  shared_device_loan: {
    url: '/shared/loan/{id}',
    title: '借调单',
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
    url: '/qc/adverse/{id}',
    title: '不良事件',
    fields: [
      { prop: 'event_no', label: '事件单号' },
      { prop: 'status', label: '状态', dictType: 'adverse_status' },
      { prop: 'event_type', label: '类型' },
      { prop: 'severity_level', label: '严重程度' },
      { prop: 'event_description', label: '描述' },
      { prop: 'report_time', label: '报告时间' }
    ]
  },
  device_outbound: {
    url: '/asset/outbound/{id}',
    title: '出库单',
    fields: [
      { prop: 'outbound_no', label: '出库单号' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'outbound_date', label: '出库日期' },
      { prop: 'remark', label: '备注' }
    ]
  },
  device_scrap: {
    url: '/asset/scrap/{id}',
    title: '报废单',
    fields: [
      { prop: 'scrap_no', label: '报废单号' },
      { prop: 'status', label: '状态', dictType: 'scrap_status' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'scrap_date', label: '报废日期' },
      { prop: 'remark', label: '备注' }
    ]
  },
  device_entry: {
    url: '/asset/entry/{id}',
    title: '入库单',
    fields: [
      { prop: 'entry_no', label: '入库单号' },
      { prop: 'status', label: '状态' },
      { prop: 'entry_date', label: '入库日期' },
      { prop: 'remark', label: '备注' }
    ]
  },
  purchase_contract: {
    url: '/purchase/contract/{id}',
    title: '采购合同',
    fields: [
      { prop: 'contract_code', label: '合同编号' },
      { prop: 'contract_name', label: '合同名称' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'sign_date', label: '签订日期' },
      { prop: 'total_amount', label: '金额' }
    ]
  },
  purchase_acceptance: {
    url: '/purchase/acceptance/{id}',
    title: '验收单',
    fields: [
      { prop: 'acceptance_no', label: '验收单号' },
      { prop: 'acceptance_status', label: '状态' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'remark', label: '备注' }
    ]
  },
  purchase_front_stage: {
    url: '/purchase/front-stage/{id}',
    title: '招标前阶段',
    fields: [
      { prop: 'stage_no', label: '单号' },
      { prop: 'stage', label: '阶段' },
      { prop: 'result', label: '结果', dictType: 'lifecycle_result' },
      { prop: 'title', label: '标题' },
      { prop: 'remark', label: '备注' }
    ]
  },
  purchase_plan: {
    url: '/purchase/plan/{id}',
    title: '采购计划',
    fields: [
      { prop: 'plan_no', label: '计划单号' },
      { prop: 'plan_code', label: '计划编码' },
      { prop: 'plan_name', label: '计划名称' },
      { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
      { prop: 'applicant_name', label: '申请人' }
    ]
  },
  purchase_biz_chain: {
    url: '/purchase/biz-chain/{id}',
    title: '采购业务链',
    fields: [
      { prop: 'chain_no', label: '链编号' },
      { prop: 'title', label: '标题' },
      { prop: 'status', label: '状态' },
      { prop: 'remark', label: '备注' }
    ]
  },
  purchase_biz_attempt: {
    url: '/purchase/biz-chain/{id}',
    title: '采购尝试',
    fields: [
      { prop: 'chain_no', label: '链编号' },
      { prop: 'title', label: '标题' },
      { prop: 'status', label: '状态' }
    ]
  }
}

const docTitle = computed(() => {
  const row = docRow.value
  const table = String(row?.refTable ?? '')
  const cfg = DRILL_BY_TABLE[table]
  const no = row?.bizNo ? String(row.bizNo) : ''
  return cfg ? `${cfg.title}${no ? ' ' + no : ''}` : `单据${no ? ' ' + no : ''}`
})

const docFields = computed(() => {
  const table = String(docRow.value?.refTable ?? '')
  return DRILL_BY_TABLE[table]?.fields ?? [
    { prop: 'id', label: 'ID' },
    { prop: 'remark', label: '备注' }
  ]
})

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

function isInterrupt(result: unknown) {
  return ['failed_bid', 'rejected', 'cancelled', 'repacked'].includes(String(result ?? ''))
}

function canDrill(row: Record<string, unknown>) {
  const table = String(row.refTable ?? '')
  const id = row.refId
  return !!DRILL_BY_TABLE[table] && id != null && id !== ''
}

function formatDocCell(prop: string, value: unknown) {
  if (value == null || value === '') return '—'
  const p = prop.toLowerCase()
  if (p.endsWith('_at') || p.endsWith('_time') || p === 'report_time') return formatDisplayDateTime(value)
  if (p.endsWith('_date') || p === 'loan_start' || p === 'loan_end') return formatDisplayDate(value)
  return String(value)
}

async function openDoc(row: Record<string, unknown>) {
  const table = String(row.refTable ?? '')
  const cfg = DRILL_BY_TABLE[table]
  const id = row.refId
  if (!cfg || id == null || id === '') {
    ElMessage.info('该节点暂无详情')
    return
  }
  // attempt 行 refId 为 attempt，详情走 chain：若有 chainNo 可先按链打开
  let url = cfg.url.split('{id}').join(String(id))
  if (table === 'purchase_biz_attempt') {
    const chain = links.value.find((l) => String(l.chain_no) === String(row.chainNo || row.bizNo))
    if (chain?.chain_id) {
      url = `/purchase/biz-chain/${chain.chain_id}`
    } else {
      ElMessage.info('请从「已关联业务链」查看 DAG')
      return
    }
  }
  docRow.value = row
  docVisible.value = true
  docLoading.value = true
  docDetail.value = null
  try {
    const { data } = await http.get(url)
    docDetail.value = (data.data as Record<string, unknown>) ?? null
    if (!docDetail.value || !Object.keys(docDetail.value).length) {
      ElMessage.warning('未找到单据详情')
    }
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载单据失败')
  } finally {
    docLoading.value = false
  }
}

async function load() {
  if (!props.deviceId) return
  loading.value = true
  try {
    const { data } = await http.get(`/asset/device/${props.deviceId}/lifecycle`)
    const payload = data.data ?? {}
    nodes.value = Array.isArray(payload.nodes) ? payload.nodes : []
    links.value = Array.isArray(payload.links) ? payload.links : []
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载生命周期失败')
  } finally {
    loading.value = false
  }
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

onMounted(load)
</script>

<style scoped>
.lifecycle-panel {
  padding: 4px 0 12px;
}
.toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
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
  align-items: center;
  gap: 8px;
  font-size: 13px;
  margin-bottom: 6px;
}
.ml {
  margin-left: 4px;
}
.doc-drill {
  min-height: 120px;
}
</style>
