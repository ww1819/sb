<template>
  <div class="branch-views" v-loading="loading">
    <el-alert
      v-if="mode === 'lattice'"
      type="warning"
      :closable="false"
      show-icon
      class="mb"
      title="立体探索（实验）：用三维方式查看本设备关联的采购分支和链路。拖拽旋转，点击对象可看详情。"
    />
    <el-empty v-if="!loading && !swimlanes.length && !nodes.length" description="本设备暂无关联采购过程" />
    <template v-else>
      <div v-if="relatedChains.length" class="chain-row">
        <span class="muted">关联采购过程</span>
        <el-tag
          v-for="c in relatedChains"
          :key="String(c.chain_id)"
          class="chain-tag"
          effect="plain"
          @click="emit('open-chain', String(c.chain_id))"
        >
          {{ c.chain_no || '未编号采购过程' }}
          <span class="muted"> · {{ c.current_stage_label || c.current_stage || '—' }}</span>
        </el-tag>
      </div>
      <PurchaseHistorySwimlane
        v-if="mode === 'matrix'"
        :swimlanes="swimlanes"
        :highlight-node-id="highlightId"
        empty-text="本设备暂无过程对照"
        @open-chain="(id) => emit('open-chain', id)"
        @select-node="onSelect"
      />
      <PurchaseHistoryLatticeCanvas
        v-else
        :nodes="nodes"
        :edges="edges"
        :highlight-id="highlightId"
        @select-node="onSelect"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import PurchaseHistorySwimlane, { type SwimLane } from '@/components/purchase/PurchaseHistorySwimlane.vue'
import PurchaseHistoryLatticeCanvas from '@/components/purchase/PurchaseHistoryLatticeCanvas.vue'
import { filterEffectiveChainRows } from '@/utils/lifecycleTimelineDomain'

const props = withDefaults(
  defineProps<{
    deviceId: string
    mode: 'matrix' | 'lattice'
    onlyEffective?: boolean
    effectiveChainNos?: string[]
  }>(),
  {
    onlyEffective: false,
    effectiveChainNos: () => []
  }
)

const emit = defineEmits<{
  (e: 'select-node', nodeId: string, nodeType: string, raw?: Record<string, unknown>): void
  (e: 'open-chain', chainId: string): void
}>()

const loading = ref(false)
const payload = ref<Record<string, unknown> | null>(null)
const highlightId = ref('')

const effectiveSet = computed(() => new Set((props.effectiveChainNos || []).filter(Boolean)))
const swimlanes = computed(() =>
  filterEffectiveChainRows(
    ((payload.value?.swimlanes as SwimLane[]) || []) as Record<string, unknown>[],
    effectiveSet.value,
    !!props.onlyEffective
  ) as SwimLane[]
)
const nodes = computed(() =>
  filterEffectiveChainRows(
    (payload.value?.nodes as Record<string, unknown>[]) || [],
    effectiveSet.value,
    !!props.onlyEffective
  )
)
const edges = computed(() => {
  const allowed = new Set(nodes.value.map((n) => String(n.id || '')))
  return ((payload.value?.edges as Record<string, unknown>[]) || []).filter(
    (e) => allowed.has(String(e.from || '')) && allowed.has(String(e.to || ''))
  )
})
const relatedChains = computed(() =>
  filterEffectiveChainRows(
    (payload.value?.related_chains as Record<string, unknown>[]) || [],
    effectiveSet.value,
    !!props.onlyEffective
  )
)

async function load() {
  if (!props.deviceId) return
  loading.value = true
  try {
    const { data } = await http.get('/purchase/history/focus', {
      params: { nodeType: 'device', nodeId: `device:${props.deviceId}` }
    })
    payload.value = (data?.data ?? data) as Record<string, unknown>
    highlightId.value = String(payload.value?.highlight_node_id || `device:${props.deviceId}`)
  } catch (e: unknown) {
    payload.value = null
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载过程对照失败')
  } finally {
    loading.value = false
  }
}

function onSelect(nodeId: string, nodeType: string) {
  highlightId.value = nodeId
  const raw = nodes.value.find((n) => String(n.id) === nodeId)
  emit('select-node', nodeId, nodeType, raw)
}

watch(
  () => props.deviceId,
  () => load(),
  { immediate: true }
)

defineExpose({ reload: load })
</script>

<style scoped>
.mb {
  margin-bottom: 12px;
}
.chain-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
}
.chain-tag {
  cursor: pointer;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
