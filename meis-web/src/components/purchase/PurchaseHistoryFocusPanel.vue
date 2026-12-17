<template>
  <div class="focus-panel" v-loading="loading">
    <div class="focus-head">
      <div>
        <div class="title">关联接续链 · 聚焦</div>
        <div v-if="focusMeta" class="muted">
          {{ typeLabel(focusMeta.node_type) }}
          <template v-if="focusMeta.table"> · {{ focusMeta.table }}</template>
          <template v-if="highlightId"> · {{ shortId(highlightId) }}</template>
        </div>
      </div>
      <el-button v-if="highlightId" size="small" @click="emit('clear')">清除聚焦</el-button>
    </div>

    <el-empty v-if="!loading && !hasData" description="点击图中任意对象查看全关联链与泳道" />

    <template v-if="hasData">
      <div v-if="relatedChains.length" class="section">
        <div class="section-title">关联历程链（{{ relatedChains.length }}）</div>
        <div class="chain-list">
          <el-tag
            v-for="c in relatedChains"
            :key="String(c.chain_id)"
            class="chain-tag"
            effect="plain"
            @click="emit('open-chain', String(c.chain_id))"
          >
            {{ c.chain_no || shortId(String(c.chain_id)) }}
            <span class="muted"> · {{ c.current_stage_label || c.current_stage || '—' }}</span>
          </el-tag>
        </div>
      </div>

      <el-tabs v-model="tab" class="tabs">
        <el-tab-pane label="泳道投影" name="swim">
          <PurchaseHistorySwimlane
            :swimlanes="swimlanes"
            :highlight-node-id="highlightId"
            @open-chain="(id) => emit('open-chain', id)"
            @select-node="onSelectCard"
          />
        </el-tab-pane>
        <el-tab-pane label="路径 / 分析" name="path">
          <div v-if="pathHint.length" class="muted path">{{ pathHint.join(' → ') }}</div>
          <el-descriptions v-if="analysis" :column="2" size="small" border class="mt">
            <el-descriptions-item label="节点">{{ analysis.node_count }}</el-descriptions-item>
            <el-descriptions-item label="边">{{ analysis.edge_count }}</el-descriptions-item>
            <el-descriptions-item label="连通分量">{{ analysis.components }}</el-descriptions-item>
            <el-descriptions-item label="设备">{{ analysis.device_count }}</el-descriptions-item>
          </el-descriptions>
        </el-tab-pane>
      </el-tabs>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import PurchaseHistorySwimlane from '@/components/purchase/PurchaseHistorySwimlane.vue'
import type { SwimLane } from '@/components/purchase/PurchaseHistorySwimlane.vue'

const props = defineProps<{
  nodeType?: string
  nodeId?: string
}>()

const emit = defineEmits<{
  (e: 'loaded', payload: Record<string, unknown>): void
  (e: 'clear'): void
  (e: 'open-chain', chainId: string): void
  (e: 'select-node', nodeId: string, nodeType: string): void
}>()

const loading = ref(false)
const tab = ref('swim')
const payload = ref<Record<string, unknown> | null>(null)

const focusMeta = computed(() => (payload.value?.focus as Record<string, unknown>) || null)
const relatedChains = computed(
  () => (payload.value?.related_chains as Record<string, unknown>[]) || []
)
const swimlanes = computed(() => (payload.value?.swimlanes as SwimLane[]) || [])
const pathHint = computed(() => (payload.value?.path_hint as string[]) || [])
const analysis = computed(() => (payload.value?.analysis as Record<string, unknown>) || null)
const highlightId = computed(() =>
  String(payload.value?.highlight_node_id || focusMeta.value?.node_id || props.nodeId || '')
)
const hasData = computed(
  () =>
    !!payload.value &&
    (relatedChains.value.length > 0 ||
      swimlanes.value.length > 0 ||
      ((payload.value.nodes as unknown[]) || []).length > 0)
)

watch(
  () => [props.nodeType, props.nodeId] as const,
  ([nt, nid]) => {
    if (nid) void loadFocus(nt, nid)
    else payload.value = null
  },
  { immediate: true }
)

function inferTypeFromId(nodeId: string): string | undefined {
  if (nodeId.startsWith('attempt:')) return 'attempt'
  if (nodeId.startsWith('chain:')) return 'chain'
  if (nodeId.startsWith('device:')) return 'device'
  if (nodeId.startsWith('event:')) return 'event'
  if (nodeId.startsWith('doc_item:')) return 'doc_item'
  if (nodeId.startsWith('split_line:')) return 'split_line'
  if (nodeId.startsWith('party_')) return nodeId.split(':')[0]
  if (nodeId.startsWith('doc:')) return 'doc'
  return undefined
}

async function loadFocus(nodeType?: string, nodeId?: string) {
  if (!nodeId) return
  // 复合 nodeId 已自带类型；无 type 时从 id 推断，避免 attempt:uuid 等被拒
  const resolvedType = nodeType || inferTypeFromId(nodeId)
  if (!resolvedType && !nodeId.includes(':')) {
    ElMessage.warning('请指定 nodeType+nodeId 或复合 nodeId')
    return
  }
  loading.value = true
  try {
    const { data } = await http.get('/purchase/history/focus', {
      params: {
        nodeType: resolvedType || undefined,
        nodeId
      }
    })
    payload.value = (data?.data ?? data) as Record<string, unknown>
    emit('loaded', payload.value)
  } catch (e: unknown) {
    payload.value = null
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载聚焦视图失败')
  } finally {
    loading.value = false
  }
}

function onSelectCard(nodeId: string, nodeType: string) {
  emit('select-node', nodeId, nodeType)
}

function typeLabel(t: unknown) {
  const m: Record<string, string> = {
    doc: '单据',
    doc_item: '明细',
    split_line: '拆分行',
    device: '台账',
    chain: '业务链',
    attempt: 'Attempt',
    event: '事件',
    party_person: '人员',
    party_supplier: '供应商',
    party_manufacturer: '厂家'
  }
  return m[String(t || '')] || String(t || '对象')
}

function shortId(id: string) {
  if (id.length <= 24) return id
  const parts = id.split(':')
  const last = parts[parts.length - 1] || id
  return parts.length > 1
    ? `${parts.slice(0, -1).join(':')}:${last.slice(0, 8)}…`
    : `${id.slice(0, 12)}…`
}

defineExpose({ reload: () => loadFocus(props.nodeType, props.nodeId), payload })
</script>

<style scoped>
.focus-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 8px;
  margin-bottom: 8px;
}
.title {
  font-weight: 600;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.section {
  margin-bottom: 8px;
}
.section-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 6px;
}
.chain-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.chain-tag {
  cursor: pointer;
}
.tabs {
  margin-top: 4px;
}
.path {
  word-break: break-all;
  line-height: 1.5;
}
.mt {
  margin-top: 8px;
}
</style>
