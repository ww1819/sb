<template>
  <div v-loading="loading" class="dag-panel">
    <div v-if="!dag" class="empty">暂无 DAG 数据</div>
    <template v-else>
      <div class="meta">
        <span>链 {{ chainNo }}</span>
        <el-tag size="small" class="ml">{{ statusLabel }}</el-tag>
        <el-tag v-if="dag.has_interrupt" size="small" type="danger" class="ml">
          含中断 {{ dag.interrupt_count ?? 0 }}
          <template v-if="dag.last_interrupt_label"> · {{ dag.last_interrupt_label }}</template>
        </el-tag>
        <span class="muted">关联设备 {{ dag.device_link_count ?? 0 }}</span>
        <el-button
          v-if="showRepack && chainOpen"
          size="small"
          type="warning"
          :loading="repacking"
          @click="doRepack"
        >
          重新组包
        </el-button>
        <el-button
          v-if="showFork && chainOpen"
          size="small"
          :loading="forking"
          @click="doFork"
        >
          流标/未通过再招
        </el-button>
      </div>

      <div class="section-title">尝试节点</div>
      <el-timeline>
        <el-timeline-item
          v-for="a in attempts"
          :key="String(a.id)"
          :type="attemptType(a)"
          :timestamp="`第${a.attempt_no}次`"
          placement="top"
        >
          <div class="attempt-card">
            <div>
              {{ a.fork_reason_label || a.fork_reason || '—' }}
              ·
              <el-tag size="small" :type="resultTag(a.result)">
                {{ a.result_label || a.result || '—' }}
              </el-tag>
              <el-tag v-if="a.interrupted" size="small" type="danger" class="ml">中断</el-tag>
              <el-tag size="small" class="ml" effect="plain">{{ a.status_label || statusText(a.status) }}</el-tag>
            </div>
            <div v-if="a.remark" class="muted">{{ a.remark }}</div>
          </div>
        </el-timeline-item>
      </el-timeline>

      <div v-if="edges.length" class="section-title">边关系</div>
      <el-table v-if="edges.length" :data="edges" size="small" max-height="200">
        <el-table-column prop="from" label="从" min-width="140" show-overflow-tooltip />
        <el-table-column prop="to" label="到" min-width="140" show-overflow-tooltip />
        <el-table-column prop="type" label="类型" width="100">
          <template #default="{ row }">{{ edgeLabel(row.type) }}</template>
        </el-table-column>
      </el-table>

      <div v-if="childChains.length" class="section-title">重组衍生链</div>
      <div v-for="c in childChains" :key="String(c.id)" class="child-row">
        <el-button link type="primary" @click="emit('open-chain', String(c.id))">
          {{ c.chain_no }}
        </el-button>
        <span class="muted">{{ c.title }}</span>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'

const props = withDefaults(
  defineProps<{
    chainId: string
    showRepack?: boolean
    showFork?: boolean
  }>(),
  { showRepack: true, showFork: true }
)

const emit = defineEmits<{
  (e: 'open-chain', id: string): void
  (e: 'updated'): void
}>()

const loading = ref(false)
const repacking = ref(false)
const forking = ref(false)
const dag = ref<Record<string, unknown> | null>(null)

const attempts = computed(() => {
  const list = dag.value?.attempts
  return Array.isArray(list) ? (list as Record<string, unknown>[]) : []
})
const edges = computed(() => {
  const list = dag.value?.edges
  return Array.isArray(list) ? (list as Record<string, unknown>[]) : []
})
const childChains = computed(() => {
  const list = dag.value?.child_chains
  return Array.isArray(list) ? (list as Record<string, unknown>[]) : []
})
const chainObj = computed(() => (dag.value?.chain as Record<string, unknown> | undefined) ?? null)
const chainNo = computed(() => String(chainObj.value?.chain_no || ''))
const chainOpen = computed(() => String(chainObj.value?.status || '') === 'open')
const statusLabel = computed(() => {
  const c = chainObj.value
  if (!c) return '—'
  return String(c.status_label || chainStatusText(c.status))
})

function edgeLabel(t: unknown) {
  const m: Record<string, string> = { contains: '包含', fork: '折返/分叉', repack: '重新组包' }
  return m[String(t)] || String(t)
}

function statusText(v: unknown) {
  const m: Record<string, string> = { open: '进行中', closed: '已关闭' }
  return m[String(v)] || String(v || '—')
}

function chainStatusText(v: unknown) {
  const m: Record<string, string> = { open: '进行中', closed: '已关闭', cancelled: '已取消' }
  return m[String(v)] || String(v || '—')
}

function resultTag(result: unknown) {
  const r = String(result ?? '')
  if (r === 'passed' || r === 'completed') return 'success'
  if (r === 'failed_bid' || r === 'rejected' || r === 'cancelled' || r === 'repacked') return 'danger'
  return 'info'
}

function attemptType(a: Record<string, unknown>) {
  const r = String(a.result ?? '')
  if (r === 'passed' || r === 'completed') return 'success'
  if (r === 'failed_bid' || r === 'rejected' || r === 'repacked') return 'danger'
  return 'primary'
}

async function load() {
  if (!props.chainId) {
    dag.value = null
    return
  }
  loading.value = true
  try {
    const { data } = await http.get(`/purchase/biz-chain/${props.chainId}/dag`)
    dag.value = data.data ?? null
  } catch (e: unknown) {
    dag.value = null
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载 DAG 失败')
  } finally {
    loading.value = false
  }
}

async function doFork() {
  try {
    await ElMessageBox.confirm('关闭当前开放 Attempt 并开启新 Attempt（流标/未通过再招）？', '再招', {
      type: 'warning'
    })
  } catch {
    return
  }
  forking.value = true
  try {
    await http.post(`/purchase/biz-chain/${props.chainId}/attempts`, {
      fork_reason: 'rebidding',
      close_result: 'failed_bid',
      client: 'web'
    })
    ElMessage.success('已开新 Attempt')
    await load()
    emit('updated')
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '再招失败')
  } finally {
    forking.value = false
  }
}

async function doRepack() {
  try {
    await ElMessageBox.confirm(
      '重新组包将关闭本链并创建新 Chain（原链只读保留）。确认？',
      '重新组包',
      { type: 'warning' }
    )
  } catch {
    return
  }
  repacking.value = true
  try {
    const { data } = await http.post(`/purchase/biz-chain/${props.chainId}/repack`, { client: 'web' })
    ElMessage.success(`已创建新链 ${data.data?.chain_no || ''}`)
    await load()
    emit('updated')
    if (data.data?.id) emit('open-chain', String(data.data.id))
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '重新组包失败')
  } finally {
    repacking.value = false
  }
}

watch(
  () => props.chainId,
  () => load(),
  { immediate: true }
)

defineExpose({ load })
</script>

<style scoped>
.dag-panel {
  min-height: 80px;
}
.meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}
.section-title {
  margin: 12px 0 8px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.attempt-card {
  line-height: 1.5;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.ml {
  margin-left: 4px;
}
.child-row {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 4px;
}
.empty {
  color: var(--el-text-color-placeholder);
  padding: 16px 0;
}
</style>
