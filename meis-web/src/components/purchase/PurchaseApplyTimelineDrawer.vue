<template>
  <el-drawer
    v-model="visible"
    :title="title"
    direction="rtl"
    size="460px"
    append-to-body
    destroy-on-close
  >
    <div v-loading="loading" class="timeline-body">
      <el-alert
        v-if="summary?.flow_stage_label"
        :title="`当前进度：${summary.flow_stage_label}`"
        :type="alertType"
        show-icon
        :closable="false"
        class="status-alert"
      />
      <div v-if="summary" class="summary-meta">
        <span v-if="summary.plan_code">单号 {{ summary.plan_code }}</span>
        <span v-if="summary.purchase_phase_label">采购阶段 {{ summary.purchase_phase_label }}</span>
      </div>
      <el-empty v-if="!loading && !events.length" description="暂无历程记录" />
      <el-timeline v-else>
        <el-timeline-item
          v-for="e in events"
          :key="String(e.id)"
          :type="itemType(e.event_type)"
          :timestamp="formatTime(e.occurred_at)"
          placement="top"
        >
          <div class="node-card">
            <div class="node-title">
              <span class="name">{{ e.event_type_label || e.event_type }}</span>
              <el-tag v-if="e.synthesized" size="small" type="info">回补</el-tag>
            </div>
            <div v-if="e.operator_name" class="meta">操作人：{{ e.operator_name }}</div>
            <div v-if="e.client" class="meta">途径：{{ channelLabel(e.client) }}</div>
            <div v-if="e.remark" class="comment">{{ e.remark }}</div>
          </div>
        </el-timeline-item>
      </el-timeline>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import http from '@/api/http'
import { formatDisplayDateTime } from '@/utils/datetime'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    planId?: string | null
    title?: string
  }>(),
  { title: '申请历程' }
)
const emit = defineEmits<{ 'update:modelValue': [v: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const loading = ref(false)
const summary = ref<Record<string, unknown> | null>(null)
const events = ref<Record<string, unknown>[]>([])

const alertType = computed(() => {
  const s = String(summary.value?.flow_stage_label ?? '')
  if (s.includes('驳回') || s.includes('作废') || s.includes('中止')) return 'error'
  if (s.includes('挂起') || s.includes('待')) return 'warning'
  if (s.includes('通过') || s.includes('闭环')) return 'success'
  return 'info'
})

watch(
  () => [props.modelValue, props.planId] as const,
  ([open, id]) => {
    if (open && id) void load(id)
    if (!open) {
      summary.value = null
      events.value = []
    }
  }
)

async function load(id: string) {
  loading.value = true
  try {
    const { data } = await http.get(`/purchase/plan/${id}/timeline`)
    const body = (data.data as Record<string, unknown>) ?? {}
    summary.value = (body.summary as Record<string, unknown>) ?? null
    events.value = (body.events as Record<string, unknown>[]) ?? []
  } catch {
    summary.value = null
    events.value = []
  } finally {
    loading.value = false
  }
}

function formatTime(v: unknown) {
  return formatDisplayDateTime(v) || ''
}

function channelLabel(c: unknown) {
  const s = String(c ?? '')
  if (s === 'web') return 'Web'
  if (s === 'app') return 'App'
  if (s === 'mp') return '小程序'
  return s || '—'
}

function itemType(eventType: unknown): '' | 'primary' | 'success' | 'warning' | 'danger' | 'info' {
  const t = String(eventType ?? '')
  if (['reject', 'void', 'phase_aborted', 'return'].includes(t)) return 'danger'
  if (['suspend', 'withdraw'].includes(t)) return 'warning'
  if (['audit_complete', 'confirm', 'accept', 'phase_closed', 'phase_awarded', 'phase_contracted'].includes(t)) {
    return 'success'
  }
  if (t.startsWith('phase_')) return 'primary'
  return 'info'
}
</script>

<style scoped>
.timeline-body {
  padding: 0 4px 12px;
}
.status-alert {
  margin-bottom: 12px;
}
.summary-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 14px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.node-card {
  padding: 2px 0 6px;
}
.node-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}
.node-title .name {
  font-weight: 600;
}
.meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.5;
}
.comment {
  margin-top: 4px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  white-space: pre-wrap;
}
</style>
