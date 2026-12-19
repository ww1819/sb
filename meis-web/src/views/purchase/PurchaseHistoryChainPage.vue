<template>
  <div class="hist-chain page-view--scroll">
    <el-card shadow="never">
      <el-form inline @submit.prevent="loadByKeyword">
        <el-form-item label="采购过程编号">
          <el-input v-model="keyword" clearable placeholder="过程编号、台份编号、序列号或资产编码" style="width: 320px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="loadByKeyword">打开历程链</el-button>
          <el-button @click="goNetwork">历程网</el-button>
          <el-button link type="primary" @click="goLattice">立体探索</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-empty v-if="!loading && !view" description="请输入采购过程编号，或从业务单据「历程」进入" />

    <template v-if="view">
      <el-alert
        :title="`当前进度：${view.current_stage_label || '—'}`"
        type="info"
        show-icon
        :closable="false"
        class="mb"
      />

      <el-card shadow="never" class="mb">
        <template #header>
          <span>采购过程进度 · {{ chainNo }}</span>
          <el-tag v-if="view.has_interrupt" size="small" type="danger" style="margin-left: 8px">含中断</el-tag>
        </template>
        <div class="spine">
          <div
            v-for="slot in spine"
            :key="String(slot.stage)"
            class="spine-slot"
            :class="{ present: slot.present, gap: !slot.present }"
          >
            <div class="spine-title">{{ slot.stage_label }}</div>
            <template v-if="slot.present">
              <div v-for="d in slot.docs || []" :key="String(d.node_id)" class="spine-doc">
                <el-button
                  link
                  type="primary"
                  :class="{ hl: isHighlight(d.node_id) }"
                  @click="focusNode(String(d.node_id))"
                >
                  {{ d.doc_no || d.label }}
                </el-button>
                <el-tag size="small" effect="plain">{{ historyStatusLabel(slot.stage, d.status_code, d.status_label) }}</el-tag>
              </div>
            </template>
            <div v-else class="muted">缺失</div>
          </div>
        </div>
      </el-card>

      <el-card v-if="gaps.length" shadow="never" class="mb">
        <template #header>还可补录的后续环节</template>
        <el-table :data="gaps" size="small">
          <el-table-column prop="stage_label" label="阶段" width="120" />
          <el-table-column prop="hint" label="说明" min-width="200" show-overflow-tooltip />
          <el-table-column label="动作" width="200">
            <template #default="{ row }">
              <el-button size="small" type="primary" plain @click="onGapAction(row)">
                {{ row.action_label }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-card shadow="never" class="mb">
        <template #header>台份矩阵</template>
        <el-table
          :data="matrixRows"
          size="small"
          border
          highlight-current-row
          empty-text="尚未生成台份"
          @row-click="onMatrixRow"
        >
          <el-table-column prop="slot_no" label="台份编号" min-width="140" />
          <el-table-column prop="intended_name" label="意向设备" min-width="110" show-overflow-tooltip />
          <el-table-column label="状态" width="88">
            <template #default="{ row }">{{ row.status_label || '—' }}</template>
          </el-table-column>
          <el-table-column
            v-for="col in matrixColumns"
            :key="String(col.stage)"
            :label="String(col.stage_label || col.stage)"
            min-width="120"
            show-overflow-tooltip
          >
            <template #default="{ row }">{{ cellText(row, String(col.stage)) }}</template>
          </el-table-column>
        </el-table>
        <p v-if="matrixTruncated" class="muted mt">台份较多，仅展示前 100 台。请用台份编号检索单台。</p>
      </el-card>

      <el-card v-if="expand" shadow="never" class="mb">
        <template #header>本台历程 · {{ expandSlotNo }}</template>
        <el-descriptions :column="2" size="small" border>
          <el-descriptions-item label="状态">{{ expandSlot.status_label || '—' }}</el-descriptions-item>
          <el-descriptions-item label="绑定设备">{{ expandBind }}</el-descriptions-item>
          <el-descriptions-item label="序列号">{{ expandSlot.serial_number || '—' }}</el-descriptions-item>
          <el-descriptions-item label="预台账">{{ expandSlot.pre_no || '—' }}</el-descriptions-item>
          <el-descriptions-item v-if="expandOriginNo" label="来源台份">{{ expandOriginNo }}</el-descriptions-item>
          <el-descriptions-item v-if="expandSupersededNo" label="折返后新台份">{{ expandSupersededNo }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="expandStages" size="small" border class="mt">
          <el-table-column prop="stage_label" label="阶段" width="120" />
          <el-table-column prop="cell" label="落点" min-width="200" show-overflow-tooltip />
        </el-table>
      </el-card>

      <el-card shadow="never" class="mb">
        <template #header>台份</template>
        <PurchaseUnitSlotPanel :chain-id="chainId" :plan-id="planId" readonly />
      </el-card>

      <el-card shadow="never" class="mb">
        <template #header>过程对照</template>
        <PurchaseHistorySwimlane
          :swimlanes="swimlanes"
          :highlight-node-id="highlight"
          @open-chain="onOpenChain"
          @select-node="onSwimSelect"
        />
      </el-card>

      <el-card shadow="never" class="mb">
        <template #header>招标轮次</template>
        <PurchaseChainDagPanel v-if="chainId" :chain-id="chainId" @open-chain="onOpenChain" />
      </el-card>

      <el-card v-if="analysis" shadow="never">
        <template #header>关联情况</template>
        <el-descriptions :column="4" size="small" border>
          <el-descriptions-item label="对象">{{ analysis.node_count }}</el-descriptions-item>
          <el-descriptions-item label="关联">{{ analysis.edge_count }}</el-descriptions-item>
          <el-descriptions-item label="独立块">{{ analysis.components }}</el-descriptions-item>
          <el-descriptions-item label="设备">{{ analysis.device_count }}</el-descriptions-item>
        </el-descriptions>
        <div v-if="analysis?.orphan_hint" class="muted mt">{{ historyOrphanHint(analysis.orphan_hint) }}</div>
      </el-card>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import PurchaseChainDagPanel from '@/components/purchase/PurchaseChainDagPanel.vue'
import PurchaseHistorySwimlane from '@/components/purchase/PurchaseHistorySwimlane.vue'
import PurchaseUnitSlotPanel from '@/components/purchase/PurchaseUnitSlotPanel.vue'
import type { SwimLane } from '@/components/purchase/PurchaseHistorySwimlane.vue'
import { historyOrphanHint, historyStatusLabel, locatePurchaseHistory } from '@/utils/purchaseHistory'

const route = useRoute()
const router = useRouter()
const keyword = ref('')
const loading = ref(false)
const chainId = ref('')
const view = ref<Record<string, unknown> | null>(null)
const highlight = ref('')
const pendingExpandSlotId = ref('')
const matrixRows = ref<Record<string, unknown>[]>([])
const matrixColumns = ref<Record<string, unknown>[]>([])
const matrixTruncated = ref(false)
const expand = ref<Record<string, unknown> | null>(null)
const expandSlot = computed(() => (expand.value?.slot as Record<string, unknown>) || {})
const expandSlotNo = computed(() => String(expandSlot.value.slot_no || '—'))
const expandBind = computed(() => {
  const code = String(expandSlot.value.device_code || '').trim()
  const name = String(expandSlot.value.device_name || '').trim()
  const lab = `${code} ${name}`.trim()
  return lab || '—'
})
const expandStages = computed(() => {
  const cells = (expand.value?.cells as Record<string, unknown>) || {}
  return matrixColumns.value.map((col) => ({
    stage_label: col.stage_label || col.stage,
    cell: cells[String(col.stage)] || '—'
  }))
})
const expandOriginNo = computed(() => {
  const origin = (expand.value?.origin_slot as Record<string, unknown>) || null
  return origin?.slot_no ? String(origin.slot_no) : ''
})
const expandSupersededNo = computed(() => {
  const next = (expand.value?.superseded_by_slot as Record<string, unknown>) || null
  return next?.slot_no ? String(next.slot_no) : ''
})

function cellText(row: Record<string, unknown>, stage: string) {
  const cells = (row.cells as Record<string, unknown>) || {}
  return cells[stage] == null ? '—' : String(cells[stage])
}

type SpineSlot = {
  stage?: string
  stage_label?: string
  present?: boolean
  docs?: Record<string, unknown>[]
}
const spine = computed(() => (view.value?.spine as SpineSlot[]) || [])
const gaps = computed(() => (view.value?.gaps as Record<string, unknown>[]) || [])
const analysis = computed(() => (view.value?.analysis as Record<string, unknown>) || null)
const swimlanes = computed(() => (view.value?.swimlanes as SwimLane[]) || [])
const chainNo = computed(() => {
  const c = view.value?.chain as Record<string, unknown> | undefined
  return String(c?.chain_no || keyword.value || '—')
})
const planId = computed(() => {
  const c = view.value?.chain as Record<string, unknown> | undefined
  return c?.plan_id ? String(c.plan_id) : ''
})

function isHighlight(id: unknown) {
  return highlight.value && String(id) === highlight.value
}

async function loadChain(id: string) {
  if (!id) return
  loading.value = true
  try {
    const { data } = await http.get(`/purchase/history/chain/${id}`, {
      params: { highlightNodeId: highlight.value || undefined, detail: 'skeleton' }
    })
    view.value = (data?.data ?? data) as Record<string, unknown>
    chainId.value = id
    await loadMatrix(id)
    if (pendingExpandSlotId.value) {
      const sid = pendingExpandSlotId.value
      pendingExpandSlotId.value = ''
      await onMatrixRow({ slot_id: sid })
    }
  } catch (e: unknown) {
    view.value = null
    matrixRows.value = []
    expand.value = null
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载历程链失败')
  } finally {
    loading.value = false
  }
}

async function loadMatrix(id: string) {
  try {
    const { data } = await http.get(`/purchase/history/chain/${id}/matrix`)
    const body = (data?.data ?? data) as Record<string, unknown>
    matrixRows.value = (body.rows as Record<string, unknown>[]) || []
    matrixColumns.value = (body.columns as Record<string, unknown>[]) || []
    matrixTruncated.value = Boolean(body.truncated)
    expand.value = null
  } catch {
    matrixRows.value = []
    matrixColumns.value = []
    matrixTruncated.value = false
  }
}

async function onMatrixRow(row: Record<string, unknown>) {
  const slotId = row.slot_id ? String(row.slot_id) : ''
  if (!slotId) return
  try {
    const { data } = await http.get(`/purchase/history/slot/${slotId}`)
    expand.value = (data?.data ?? data) as Record<string, unknown>
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载本台历程失败')
  }
}

async function loadByKeyword() {
  const kw = keyword.value.trim()
  if (!kw) {
    ElMessage.warning('请输入采购过程编号')
    return
  }
  try {
    const hit = await locatePurchaseHistory(kw)
    if (!hit?.chainId) {
      ElMessage.warning('未找到采购过程')
      return
    }
    pendingExpandSlotId.value = hit.autoExpandSlotId
    await loadChain(hit.chainId)
  } catch {
    ElMessage.error('检索采购过程失败')
  }
}

function onOpenChain(id: string) {
  void loadChain(id)
}

function focusNode(id: string) {
  highlight.value = id
  void router.push({
    path: '/purchase/history/network',
    query: { chainId: chainId.value, focus: id, focusType: 'doc' }
  })
}

function onSwimSelect(nodeId: string, nodeType: string) {
  highlight.value = nodeId
  void router.push({
    path: '/purchase/history/network',
    query: { chainId: chainId.value, focus: nodeId, focusType: nodeType }
  })
}

function goNetwork() {
  if (!chainId.value) {
    ElMessage.warning('请先打开一条历程链')
    return
  }
  void router.push({ path: '/purchase/history/network', query: { chainId: chainId.value } })
}

function goLattice() {
  if (!chainId.value) {
    ElMessage.warning('请先打开一条历程链')
    return
  }
  void router.push({ path: '/purchase/history/lattice', query: { chainId: chainId.value } })
}

async function onGapAction(row: Record<string, unknown>) {
  const action = String(row.action || '')
  const routes: Record<string, string> = {
    create_package: '/purchase/package',
    create_bid: '/purchase/bid',
    create_contract: '/purchase/contract',
    create_acceptance: '/purchase/acceptance',
    create_pre_device: '/purchase/pre-device',
    create_entry: '/asset/entry',
    backfill: '/purchase/history/network'
  }
  const path = routes[action] || '/purchase/history/network'
  try {
    await ElMessageBox.confirm(
      `${row.action_label || '补录'}：将跳转到对应功能。补录确认后不可改删。是否继续？`,
      '补录后续环节',
      { type: 'info' }
    )
  } catch {
    return
  }
  void router.push({
    path,
    query: { fromHistory: '1', chainId: chainId.value, gapStage: String(row.stage || '') }
  })
}

watch(
  () => route.query,
  (q) => {
    if (q.chainId) {
      highlight.value = q.highlight ? String(q.highlight) : ''
      const raw = String(q.chainId)
      if (/^[0-9a-fA-F-]{36}$/.test(raw)) {
        chainId.value = raw
        void loadChain(raw)
      } else {
        keyword.value = raw
        void loadByKeyword()
      }
    }
  },
  { immediate: true }
)

onMounted(() => {
  if (route.query.chainId) return
  // 兼容旧追溯页：无参数时留空
})
</script>

<style scoped>
.mb {
  margin-bottom: 12px;
}
.mt {
  margin-top: 8px;
}
.spine {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  padding-bottom: 4px;
}
.spine-slot {
  min-width: 140px;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  padding: 8px;
  background: var(--el-fill-color-blank);
}
.spine-slot.present {
  border-color: var(--el-color-primary-light-5);
}
.spine-slot.gap {
  opacity: 0.75;
  border-style: dashed;
}
.spine-title {
  font-weight: 600;
  margin-bottom: 6px;
}
.spine-doc {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-bottom: 4px;
}
.spine-doc .hl {
  font-weight: 700;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
