<template>
  <el-drawer
    v-model="visible"
    :title="title"
    direction="rtl"
    size="420px"
    append-to-body
    destroy-on-close
  >
    <div v-loading="loading" class="progress-body">
      <el-alert
        v-if="instanceStatusLabel"
        :title="`审批状态：${instanceStatusLabel}`"
        :type="instanceAlertType"
        show-icon
        :closable="false"
        class="status-alert"
      />
      <el-empty
        v-if="!loading && !nodes.length"
        :description="isManual ? '暂无审核进程' : '暂无审批流程节点，请先配置审批流'"
      />
      <el-timeline v-else>
        <el-timeline-item
          v-for="n in nodes"
          :key="String(n.id ?? n.node_order)"
          :type="timelineType(n.node_status)"
          :hollow="n.node_status === 'waiting' || n.node_status === 'pending_submit'"
          :timestamp="formatTime(n.acted_at)"
          placement="top"
        >
          <div class="node-card">
            <div class="node-title">
              <span class="name">{{ n.node_name || `节点 ${n.node_order}` }}</span>
              <el-tag size="small" :type="tagType(n.node_status)">{{ n.node_status_label }}</el-tag>
            </div>
            <!-- 系统流才展示工作组码；手工链只展示审核人（PLT-APPLY-UI-05） -->
            <div v-if="!isManual && n.approver_role" class="meta">审批工作组：{{ n.approver_role }}</div>
            <div v-if="n.approver_name" class="meta">{{ isManual ? '审核人' : '处理人' }}：{{ n.approver_name }}</div>
            <div v-if="n.action" class="meta">动作：{{ actionLabel(n.action) }}</div>
            <div v-if="n.comment" class="comment">{{ n.comment }}</div>
          </div>
        </el-timeline-item>
      </el-timeline>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import http from '@/api/http'

/** 走系统审批流模板的单据；申请类手工会签见 MANUAL_PROGRESS_TYPES */
const MANUAL_PROGRESS_TYPES = new Set(['purchase_plan', 'repair_high_apply'])

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    businessType: string
    businessId?: string | null
    title?: string
    /**
     * system=sys_approval_* 模板；manual=biz_manual_audit_process 真实链；
     * auto=按 businessType 判断（申请单走手工）
     */
    source?: 'system' | 'manual' | 'auto'
    /** 单据审批状态（手工模式用于顶栏，可选） */
    documentStatus?: string | null
  }>(),
  { source: 'auto', documentStatus: null }
)
const emit = defineEmits<{ 'update:modelValue': [v: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const loading = ref(false)
const nodes = ref<Record<string, unknown>[]>([])
const instance = ref<Record<string, unknown> | null>(null)

const title = computed(() => props.title || '审批进度')

const isManual = computed(() => {
  if (props.source === 'manual') return true
  if (props.source === 'system') return false
  return MANUAL_PROGRESS_TYPES.has(props.businessType)
})

const instanceStatusLabel = computed(() => {
  if (isManual.value) {
    const s = props.documentStatus
    if (s != null && s !== '') {
      const map: Record<string, string> = {
        pending: '审批中',
        approved: '已通过',
        rejected: '已驳回',
        withdrawn: '已撤回',
        draft: '草稿',
        confirmed: '已确认'
      }
      return map[String(s)] ?? String(s)
    }
    if (!nodes.value.length) return ''
    const allConfirmed = nodes.value.every((n) => n.node_status === 'approved')
    return allConfirmed ? '审核进程已确认' : '审核进程进行中'
  }
  const s = instance.value?.status
  if (s == null || s === '') return nodes.value.length ? '未提交审批' : ''
  const map: Record<string, string> = {
    pending: '审批中',
    approved: '已通过',
    rejected: '已驳回',
    withdrawn: '已撤回',
    draft: '草稿'
  }
  return map[String(s)] ?? String(s)
})

const instanceAlertType = computed(() => {
  const label = instanceStatusLabel.value
  if (label.includes('通过') || label.includes('已确认')) return 'success'
  if (label.includes('驳回')) return 'error'
  if (label.includes('中')) return 'warning'
  return 'info'
})

function timelineType(status: unknown): '' | 'primary' | 'success' | 'warning' | 'danger' | 'info' {
  switch (String(status)) {
    case 'approved':
      return 'success'
    case 'current':
      return 'primary'
    case 'rejected':
      return 'danger'
    case 'waiting':
    case 'pending_submit':
      return 'info'
    default:
      return 'info'
  }
}

function tagType(status: unknown): '' | 'success' | 'warning' | 'danger' | 'info' {
  switch (String(status)) {
    case 'approved':
      return 'success'
    case 'current':
      return 'warning'
    case 'rejected':
      return 'danger'
    default:
      return 'info'
  }
}

function actionLabel(action: unknown) {
  const a = String(action ?? '')
  if (a === 'approve') return '通过'
  if (a === 'reject') return '驳回'
  return a
}

function formatTime(v: unknown) {
  return v ? String(v).replace('T', ' ').slice(0, 19) : ''
}

function manualResultLabel(v: unknown) {
  const s = String(v ?? 'passed')
  if (s === 'rejected') return '不通过'
  if (s === 'record_only') return '仅记录'
  return '通过'
}

function mapManualRows(rows: Record<string, unknown>[]): Record<string, unknown>[] {
  return rows.map((r, i) => {
    const confirmed = String(r.confirm_status ?? '') === 'confirmed'
    const result = String(r.audit_result ?? 'passed')
    const resultLabel = manualResultLabel(result)
    let nodeStatus = confirmed ? 'approved' : 'current'
    let statusLabel = confirmed ? `已确认·${resultLabel}` : `草稿·${resultLabel}`
    if (confirmed && result === 'rejected') {
      nodeStatus = 'rejected'
      statusLabel = `已确认·不通过`
    }
    return {
      id: r.id,
      node_order: i + 1,
      node_name: r.audit_level || `第 ${i + 1} 级`,
      approver_name: r.auditor_name,
      acted_at: r.signed_at,
      comment: r.opinion,
      node_status: nodeStatus,
      node_status_label: statusLabel
    }
  })
}

async function loadSystem() {
  const { data } = await http.get('/system/approval/business/progress', {
    params: { businessType: props.businessType, businessId: props.businessId }
  })
  const payload = (data.data ?? {}) as Record<string, unknown>
  instance.value = (payload.instance as Record<string, unknown>) ?? null
  nodes.value = (payload.nodes as Record<string, unknown>[]) ?? []
}

async function loadManual() {
  instance.value = null
  const { data } = await http.get('/system/biz-manual-audit', {
    params: { entity_type: props.businessType, entity_id: props.businessId }
  })
  const raw = data.data ?? []
  const rows = Array.isArray(raw) ? (raw as Record<string, unknown>[]) : []
  // 后端已按 signed_at / created_at 升序，与「审核进程」表一致
  nodes.value = mapManualRows(rows)
}

async function load() {
  if (!props.businessId || !props.businessType) {
    nodes.value = []
    instance.value = null
    return
  }
  loading.value = true
  try {
    if (isManual.value) await loadManual()
    else await loadSystem()
  } finally {
    loading.value = false
  }
}

watch(
  () => [props.modelValue, props.businessId, props.businessType, props.source] as const,
  ([open]) => {
    if (open) void load()
  }
)
</script>

<style scoped>
.progress-body {
  min-height: 160px;
  padding: 0 4px 12px;
}
.status-alert {
  margin-bottom: 16px;
}
.node-card {
  padding-right: 8px;
}
.node-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}
.node-title .name {
  font-weight: 600;
  color: var(--meis-text-primary, #303133);
}
.meta {
  font-size: 13px;
  color: var(--meis-text-secondary, #606266);
  line-height: 1.6;
}
.comment {
  margin-top: 4px;
  font-size: 13px;
  color: var(--meis-text-regular, #606266);
}
</style>
