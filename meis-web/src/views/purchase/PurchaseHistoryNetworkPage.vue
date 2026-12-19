<template>
  <div class="hist-net page-view--scroll">
    <el-card shadow="never">
      <el-form inline @submit.prevent="reload">
        <el-form-item label="采购过程编号">
          <el-input v-model="chainQuery" clearable style="width: 280px" placeholder="过程编号、台份编号、序列号或资产编码" />
        </el-form-item>
        <el-form-item label="设备">
          <el-input v-model="deviceQuery" clearable style="width: 280px" placeholder="可选，资产编码" />
        </el-form-item>
        <el-form-item label="查看方式">
          <el-select v-model="projection" style="width: 120px">
            <el-option label="按采购过程" value="chain" />
            <el-option label="按设备" value="device" />
            <el-option label="按阶段" value="stage" />
          </el-select>
        </el-form-item>
        <el-form-item label="图层">
          <el-checkbox v-model="showEvents">事件</el-checkbox>
          <el-checkbox v-model="showParties">参与方</el-checkbox>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="reload">加载历程网</el-button>
          <el-button @click="goChain">历程链</el-button>
          <el-button link type="primary" @click="goLattice">立体探索</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-tabs v-model="mainTab" class="mt">
      <el-tab-pane label="关联图" name="graph">
        <div class="layout">
          <el-card shadow="never" class="chart-card">
            <div ref="chartRef" class="chart" v-loading="loading" />
          </el-card>
          <el-card shadow="never" class="side-card">
            <template #header>选中 / 聚焦</template>
            <el-empty v-if="!selected && !focusNodeId" description="点击图中对象展开关联过程" />
            <el-descriptions v-if="selected" :column="1" size="small" border>
              <el-descriptions-item label="类型">{{ typeLabel(selected.node_type) }}</el-descriptions-item>
              <el-descriptions-item label="标签">{{ historyNodeLabel(selected) }}</el-descriptions-item>
              <el-descriptions-item v-if="selected.doc_no" label="单号">{{ selected.doc_no }}</el-descriptions-item>
              <el-descriptions-item v-if="selected.stage_label || selected.stage" label="阶段">{{ selected.stage_label || selected.stage }}</el-descriptions-item>
            </el-descriptions>
            <div v-if="pathHint.length" class="path">
              <div class="path-title">最短关联路径</div>
              <div class="muted">{{ pathHint.join(' → ') }}</div>
            </div>
            <div v-if="gaps.length" class="gaps">
              <div class="path-title">待补环节</div>
              <div v-for="g in gaps" :key="String(g.stage)" class="gap-row">
                <span>{{ g.stage_label }}</span>
                <el-button size="small" link type="primary" @click="onGap(g)">{{ g.action_label }}</el-button>
              </div>
            </div>
            <el-descriptions v-if="analysis" class="mt" :column="1" size="small" border title="关联情况">
              <el-descriptions-item label="独立块">{{ analysis.components }}</el-descriptions-item>
              <el-descriptions-item label="对象/关联">
                {{ analysis.node_count }} / {{ analysis.edge_count }}
              </el-descriptions-item>
            </el-descriptions>
            <div v-if="analysis?.orphan_hint" class="muted mt">{{ historyOrphanHint(analysis.orphan_hint) }}</div>
          </el-card>
        </div>
      </el-tab-pane>
      <el-tab-pane label="过程对照" name="swim">
        <el-card shadow="never">
          <PurchaseHistorySwimlane
            :swimlanes="activeSwimlanes"
            :highlight-node-id="highlightNodeId"
            :loading="loading || focusLoading"
            @open-chain="goChainById"
            @select-node="onSwimSelect"
          />
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-card v-if="focusNodeId" shadow="never" class="mt">
      <PurchaseHistoryFocusPanel
        :node-id="focusNodeId"
        :node-type="focusNodeType"
        @loaded="onFocusLoaded"
        @clear="clearFocus"
        @open-chain="goChainById"
        @select-node="onSwimSelect"
      />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as echarts from 'echarts'
import http from '@/api/http'
import PurchaseHistoryFocusPanel from '@/components/purchase/PurchaseHistoryFocusPanel.vue'
import PurchaseHistorySwimlane from '@/components/purchase/PurchaseHistorySwimlane.vue'
import type { SwimLane } from '@/components/purchase/PurchaseHistorySwimlane.vue'
import { historyNodeLabel, historyOrphanHint, resolveBizChainId, resolveDeviceId } from '@/utils/purchaseHistory'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const focusLoading = ref(false)
const chainQuery = ref('')
const deviceQuery = ref('')
const chainId = ref('')
const deviceId = ref('')
const projection = ref('chain')
const showEvents = ref(false)
const showParties = ref(false)
const mainTab = ref('graph')
const chartRef = ref<HTMLDivElement | null>(null)
let chart: echarts.ECharts | null = null
const graph = ref<Record<string, unknown> | null>(null)
const selected = ref<Record<string, unknown> | null>(null)
const focusNodeId = ref('')
const focusNodeType = ref('')
const focusPayload = ref<Record<string, unknown> | null>(null)

const gaps = computed(() => (graph.value?.gaps as Record<string, unknown>[]) || [])
const analysis = computed(() => {
  if (focusPayload.value?.analysis) return focusPayload.value.analysis as Record<string, unknown>
  return (graph.value?.analysis as Record<string, unknown>) || null
})
const pathHint = computed(() => {
  if (focusPayload.value?.path_hint) return (focusPayload.value.path_hint as string[]) || []
  return (graph.value?.path_hint as string[]) || []
})
const highlightNodeId = computed(() =>
  String(focusPayload.value?.highlight_node_id || graph.value?.highlight_node_id || focusNodeId.value || '')
)
const activeSwimlanes = computed(() => {
  if (focusPayload.value?.swimlanes) return focusPayload.value.swimlanes as SwimLane[]
  return (graph.value?.swimlanes as SwimLane[]) || []
})

const categoryMap: Record<string, number> = {
  chain: 0,
  attempt: 1,
  doc: 2,
  doc_item: 3,
  split_line: 4,
  device: 5,
  event: 6,
  party_person: 7,
  party_supplier: 8,
  party_manufacturer: 9
}

function isPartyType(nt: string) {
  return nt.startsWith('party_')
}

function filterGraphNodes(list: Record<string, unknown>[]) {
  return list.filter((n) => {
    const nt = String(n.node_type || '')
    if (nt === 'event' && !showEvents.value) return false
    if (isPartyType(nt) && !showParties.value) return false
    return true
  })
}

async function reload() {
  const qChain = (chainQuery.value || chainId.value).trim()
  const qDevice = (deviceQuery.value || deviceId.value).trim()
  if (!qChain && !qDevice) {
    ElMessage.warning('请填写采购过程编号或设备')
    return
  }
  loading.value = true
  try {
    let resolvedChain = ''
    let resolvedDevice = ''
    if (qChain) {
      resolvedChain = (await resolveBizChainId(qChain)) || ''
      if (!resolvedChain) {
        ElMessage.warning('未找到采购过程')
        return
      }
    }
    if (qDevice) {
      resolvedDevice = (await resolveDeviceId(qDevice)) || ''
      if (!resolvedDevice) {
        ElMessage.warning('未找到设备')
        return
      }
    }
    chainId.value = resolvedChain
    deviceId.value = resolvedDevice
    const { data } = await http.get('/purchase/history/network', {
      params: {
        chainId: chainId.value || undefined,
        deviceId: deviceId.value || undefined,
        projection: projection.value,
        detail: showEvents.value || showParties.value ? 'full' : 'skeleton'
      }
    })
    graph.value = (data?.data ?? data) as Record<string, unknown>
    if (graph.value?.anchor_chain_id) chainId.value = String(graph.value.anchor_chain_id)
    const lanes = (graph.value?.swimlanes as SwimLane[]) || []
    const chain = (graph.value?.chain as Record<string, unknown>) || {}
    const shownNo = chain.chain_no || lanes[0]?.chain_no
    if (shownNo) chainQuery.value = String(shownNo)
    if (resolvedDevice) {
      try {
        const det = await http.get(`/asset/device/${resolvedDevice}/detail`)
        const row = (det.data?.data ?? det.data) as Record<string, unknown>
        if (row?.device_code) deviceQuery.value = String(row.device_code)
      } catch {
        // 详情失败时保留用户输入
      }
    }
    await nextTick()
    renderChart()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载历程网失败')
  } finally {
    loading.value = false
  }
}

function renderChart() {
  if (!chartRef.value || !graph.value) return
  if (!chart) chart = echarts.init(chartRef.value)
  const sourceNodes = filterGraphNodes(
    focusPayload.value?.nodes && (focusPayload.value.nodes as unknown[]).length
      ? (focusPayload.value.nodes as Record<string, unknown>[])
      : ((graph.value.nodes as Record<string, unknown>[]) || [])
  )
  const allowed = new Set(sourceNodes.map((n) => String(n.id)))
  const sourceEdges = (
    focusPayload.value?.edges && (focusPayload.value.edges as unknown[]).length
      ? (focusPayload.value.edges as Record<string, unknown>[])
      : ((graph.value.edges as Record<string, unknown>[]) || [])
  ).filter((e) => allowed.has(String(e.from)) && allowed.has(String(e.to)))
  const hl = highlightNodeId.value
  const nodes = sourceNodes.map((n) => {
    const nt = String(n.node_type || '')
    return {
      id: String(n.id),
      name: historyNodeLabel(n) === '—' ? typeLabel(n.node_type) : historyNodeLabel(n),
      category: categoryMap[nt] ?? 2,
      symbolSize: String(n.id) === hl ? 30 : nt === 'event' || isPartyType(nt) ? 12 : 18,
      itemStyle: String(n.id) === hl ? { borderColor: '#409eff', borderWidth: 3 } : undefined,
      raw: n
    }
  })
  const links = sourceEdges.map((e) => ({
    source: String(e.from),
    target: String(e.to),
    label: { show: false },
    edgeType: e.edge_type || e.type
  }))
  chart.setOption({
    tooltip: {
      formatter: (p: { data?: { name?: string; raw?: Record<string, unknown> } }) => {
        const r = p.data?.raw
        if (!r) return p.data?.name || ''
        return `${typeLabel(r.node_type)}<br/>${historyNodeLabel(r)}<br/>${r.doc_no || ''}`
      }
    },
    legend: [
      {
        data: ['采购过程', '招标轮次', '单据', '明细', '拆分行', '设备', '事件', '人员', '供应商', '厂家']
      }
    ],
    series: [
      {
        type: 'graph',
        layout: 'force',
        roam: true,
        categories: [
          { name: '采购过程' },
          { name: '招标轮次' },
          { name: '单据' },
          { name: '明细' },
          { name: '拆分行' },
          { name: '设备' },
          { name: '事件' },
          { name: '人员' },
          { name: '供应商' },
          { name: '厂家' }
        ],
        data: nodes,
        links,
        label: { show: true, position: 'right', fontSize: 11 },
        force: { repulsion: 180, edgeLength: [60, 140] },
        lineStyle: { color: 'source', curveness: 0.1 },
        emphasis: { focus: 'adjacency' }
      }
    ]
  })
  chart.off('click')
  chart.on('click', (params) => {
    const data = params.data as { raw?: Record<string, unknown>; id?: string } | undefined
    if (!data?.raw) return
    selected.value = data.raw
    const nid = String(data.raw.id || data.id || '')
    const nt = String(data.raw.node_type || 'doc')
    if (nid) {
      focusNodeId.value = nid
      focusNodeType.value = nt
      mainTab.value = 'swim'
    }
  })
}

function onFocusLoaded(p: Record<string, unknown>) {
  focusPayload.value = p
  focusLoading.value = false
  const hl = String(p.highlight_node_id || focusNodeId.value || '')
  if (hl.startsWith('event:')) showEvents.value = true
  if (hl.startsWith('party_')) showParties.value = true
  void nextTick(() => renderChart())
}

function clearFocus() {
  focusNodeId.value = ''
  focusNodeType.value = ''
  focusPayload.value = null
  void nextTick(() => renderChart())
}

function onSwimSelect(nodeId: string, nodeType: string) {
  focusNodeId.value = nodeId
  focusNodeType.value = nodeType
  selected.value = { id: nodeId, node_type: nodeType, label: typeLabel(nodeType) }
}

function typeLabel(t: unknown) {
  const m: Record<string, string> = {
    chain: '采购过程',
    attempt: '招标轮次',
    doc: '单据',
    doc_item: '明细',
    split_line: '拆分行',
    device: '台账',
    slot: '台份',
    event: '事件',
    party_person: '人员',
    party_supplier: '供应商',
    party_manufacturer: '厂家'
  }
  return m[String(t || '')] || '对象'
}

watch([showEvents, showParties], () => {
  if (chainId.value || deviceId.value) void reload()
  else if (graph.value) renderChart()
})

function goChain() {
  if (!chainId.value) return
  void router.push({ path: '/purchase/history/chain', query: { chainId: chainId.value } })
}

function goChainById(id: string) {
  void router.push({ path: '/purchase/history/chain', query: { chainId: id } })
}

function goLattice() {
  if (!chainId.value) return
  void router.push({
    path: '/purchase/history/lattice',
    query: {
      chainId: chainId.value,
      focus: focusNodeId.value || undefined,
      focusType: focusNodeType.value || undefined
    }
  })
}

async function onGap(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm(`${row.action_label}：将跳转到对应功能补录。确认后不可改删。是否继续？`, '补录后续环节', {
      type: 'info'
    })
  } catch {
    return
  }
  const map: Record<string, string> = {
    create_package: '/purchase/package',
    create_bid: '/purchase/bid',
    create_contract: '/purchase/contract',
    create_acceptance: '/purchase/acceptance',
    create_pre_device: '/purchase/pre-device',
    create_entry: '/asset/entry'
  }
  void router.push({
    path: map[String(row.action)] || '/purchase/history/chain',
    query: { fromHistory: '1', chainId: chainId.value, gapStage: String(row.stage || '') }
  })
}

watch(
  () => route.query,
  (q) => {
    if (q.chainId) {
      chainQuery.value = String(q.chainId)
      chainId.value = String(q.chainId)
    }
    if (q.deviceId) {
      deviceQuery.value = String(q.deviceId)
      deviceId.value = String(q.deviceId)
    }
    if (q.focus) {
      const fid = String(q.focus)
      focusNodeId.value = fid
      focusNodeType.value = q.focusType
        ? String(q.focusType)
        : fid.startsWith('attempt:')
          ? 'attempt'
          : fid.startsWith('chain:')
            ? 'chain'
            : fid.startsWith('device:')
              ? 'device'
              : fid.startsWith('event:')
                ? 'event'
                : fid.startsWith('doc_item:')
                  ? 'doc_item'
                  : fid.startsWith('split_line:')
                    ? 'split_line'
                    : fid.startsWith('party_')
                      ? fid.split(':')[0]
                      : fid.startsWith('doc:')
                        ? 'doc'
                        : ''
      mainTab.value = 'swim'
      if (!deviceId.value && fid.startsWith('device:')) {
        deviceId.value = fid.slice('device:'.length)
        deviceQuery.value = deviceId.value
      }
    }
    if (q.chainId || q.deviceId || deviceId.value) void reload()
  },
  { immediate: true }
)

onMounted(() => {
  window.addEventListener('resize', onResize)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  chart?.dispose()
  chart = null
})
function onResize() {
  chart?.resize()
}
</script>

<style scoped>
.mt {
  margin-top: 12px;
}
.layout {
  display: grid;
  grid-template-columns: 1fr 300px;
  gap: 12px;
  min-height: 520px;
}
.chart {
  height: 560px;
  width: 100%;
}
.path-title {
  margin-top: 12px;
  font-weight: 600;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  word-break: break-all;
}
.gap-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 4px;
}
@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
