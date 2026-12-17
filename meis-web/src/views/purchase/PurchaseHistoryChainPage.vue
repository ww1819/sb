<template>
  <div class="hist-chain page-view--scroll">
    <el-card shadow="never">
      <el-form inline @submit.prevent="loadByKeyword">
        <el-form-item label="链号 / 关键词">
          <el-input v-model="keyword" clearable placeholder="chain_no 或检索后选链" style="width: 280px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="loadByKeyword">打开历程链</el-button>
          <el-button @click="goNetwork">历程网</el-button>
          <el-button link type="primary" @click="goLattice">立体探索</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-empty v-if="!loading && !view" description="请输入链号或从业务单据「历程」进入" />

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
          <span>接续脊 · {{ chainNo }}</span>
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
                <el-tag size="small" effect="plain">{{ d.status_code || '—' }}</el-tag>
              </div>
            </template>
            <div v-else class="muted">缺失</div>
          </div>
        </div>
      </el-card>

      <el-card v-if="gaps.length" shadow="never" class="mb">
        <template #header>可补下游（H2）</template>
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
        <template #header>平面泳道投影</template>
        <PurchaseHistorySwimlane
          :swimlanes="swimlanes"
          :highlight-node-id="highlight"
          @open-chain="onOpenChain"
          @select-node="onSwimSelect"
        />
      </el-card>

      <el-card shadow="never" class="mb">
        <template #header>Attempt / DAG</template>
        <PurchaseChainDagPanel v-if="chainId" :chain-id="chainId" @open-chain="onOpenChain" />
      </el-card>

      <el-card v-if="analysis" shadow="never">
        <template #header>图分析</template>
        <el-descriptions :column="4" size="small" border>
          <el-descriptions-item label="节点">{{ analysis.node_count }}</el-descriptions-item>
          <el-descriptions-item label="边">{{ analysis.edge_count }}</el-descriptions-item>
          <el-descriptions-item label="连通分量">{{ analysis.components }}</el-descriptions-item>
          <el-descriptions-item label="设备">{{ analysis.device_count }}</el-descriptions-item>
        </el-descriptions>
        <div v-if="analysis.orphan_hint" class="muted mt">{{ analysis.orphan_hint }}</div>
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
import type { SwimLane } from '@/components/purchase/PurchaseHistorySwimlane.vue'

const route = useRoute()
const router = useRouter()
const keyword = ref('')
const loading = ref(false)
const chainId = ref('')
const view = ref<Record<string, unknown> | null>(null)
const highlight = ref('')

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
  return String(c?.chain_no || chainId.value || '')
})

function isHighlight(id: unknown) {
  return highlight.value && String(id) === highlight.value
}

async function loadChain(id: string) {
  if (!id) return
  loading.value = true
  try {
    const { data } = await http.get(`/purchase/history/chain/${id}`, {
      params: { highlightNodeId: highlight.value || undefined }
    })
    view.value = (data?.data ?? data) as Record<string, unknown>
    chainId.value = id
  } catch (e: unknown) {
    view.value = null
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载历程链失败')
  } finally {
    loading.value = false
  }
}

async function loadByKeyword() {
  const kw = keyword.value.trim()
  if (!kw) {
    ElMessage.warning('请输入链号')
    return
  }
  // 若像 UUID 直接当 chainId
  if (/^[0-9a-fA-F-]{36}$/.test(kw)) {
    await loadChain(kw)
    return
  }
  try {
    const { data } = await http.get('/purchase/biz-chain/page', {
      params: { page: 1, size: 5, keyword: kw }
    })
    const records = (data?.data?.records ?? data?.data ?? []) as Record<string, unknown>[]
    if (!records.length) {
      ElMessage.warning('未找到业务链')
      return
    }
    await loadChain(String(records[0].id))
  } catch {
    ElMessage.error('检索业务链失败')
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
      `${row.action_label || '补录'}：将跳转到对应功能。补录确认锁定见 PUR-BACKFILL-01（H2）。是否继续？`,
      '补下游',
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
      chainId.value = String(q.chainId)
      highlight.value = q.highlight ? String(q.highlight) : ''
      void loadChain(chainId.value)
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
