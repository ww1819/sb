<template>
  <div class="swim-wrap" v-loading="loading">
    <el-empty v-if="!lanes.length" :description="emptyText" />
    <div v-else class="swim-scroll">
      <div class="swim-head" :style="gridStyle">
        <div class="lane-label-col">采购过程</div>
        <div
          v-for="st in stageHeaders"
          :key="st.code"
          class="stage-col head"
        >
          {{ st.label }}
        </div>
      </div>
      <div
        v-for="lane in lanes"
        :key="String(lane.lane_id)"
        class="swim-row"
        :style="gridStyle"
      >
        <div class="lane-label-col">
          <div class="lane-title">{{ lane.lane_label || lane.chain_no || '—' }}</div>
          <el-button
            v-if="lane.chain_id"
            link
            type="primary"
            size="small"
            @click="emit('open-chain', String(lane.chain_id))"
          >
            打开历程链
          </el-button>
        </div>
        <div
          v-for="col in laneColumns(lane)"
          :key="`${lane.lane_id}-${col.stage}`"
          class="stage-col"
          :class="{ empty: col.empty }"
        >
          <button
            v-for="card in col.cards || []"
            :key="String(card.node_id)"
            type="button"
            class="card"
            :class="[
              `nt-${card.node_type || 'doc'}`,
              { hl: isHighlight(card.node_id) }
            ]"
            @click="emit('select-node', String(card.node_id), String(card.node_type || 'doc'))"
          >
            <span class="card-type">{{ typeLabel(card.node_type) }}</span>
            <span class="card-main">{{ cardMain(card) }}</span>
            <span v-if="showCardStatus(card)" class="card-status">{{ cardStatus(card, col.stage) }}</span>
          </button>
          <div v-if="col.empty" class="gap-empty">暂无</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { historyEventLabel, historyStatusLabel } from '@/utils/purchaseHistory'

export type SwimCard = {
  node_id?: string
  node_type?: string
  label?: string
  doc_no?: string
  status_code?: string
}
export type SwimColumn = {
  stage?: string
  stage_label?: string
  empty?: boolean
  cards?: SwimCard[]
}
export type SwimLane = {
  lane_id?: string
  lane_label?: string
  chain_id?: string
  chain_no?: string
  columns?: SwimColumn[]
}

const props = withDefaults(
  defineProps<{
    swimlanes?: SwimLane[] | null
    highlightNodeId?: string
    loading?: boolean
    emptyText?: string
  }>(),
  {
    swimlanes: () => [],
    highlightNodeId: '',
    loading: false,
    emptyText: '暂无过程对照'
  }
)

const emit = defineEmits<{
  (e: 'open-chain', chainId: string): void
  (e: 'select-node', nodeId: string, nodeType: string): void
}>()

const lanes = computed(() => props.swimlanes || [])

const gridStyle = computed(() => ({
  gridTemplateColumns: `160px repeat(${Math.max(stageHeaders.value.length, 1)}, minmax(120px, 1fr))`
}))

const stageHeaders = computed(() => {
  const first = lanes.value[0]
  if (!first?.columns?.length) {
    return [
      { code: 'apply', label: '申请' },
      { code: 'package', label: '组包' },
      { code: 'bid', label: '招标' },
      { code: 'contract', label: '合同' },
      { code: 'acceptance', label: '验收' },
      { code: 'pre_ledger', label: '预台账' },
      { code: 'entry', label: '入库/台账' }
    ]
  }
  return first.columns.map((c) => ({
    code: String(c.stage || ''),
    label: String(c.stage_label || c.stage || '')
  }))
})

function laneColumns(lane: SwimLane): SwimColumn[] {
  const cols = lane.columns || []
  if (cols.length) return cols
  return stageHeaders.value.map((st) => ({
    stage: st.code,
    stage_label: st.label,
    empty: true,
    cards: []
  }))
}

function isHighlight(id: unknown) {
  return !!props.highlightNodeId && String(id) === props.highlightNodeId
}

function cardMain(card: SwimCard) {
  if (card.doc_no) return String(card.doc_no)
  if (String(card.node_type || '') === 'event') {
    return historyEventLabel(card.status_code, card.label)
  }
  const lab = String(card.label || '').trim()
  return lab || '—'
}

function cardStatus(card: SwimCard, stage: unknown) {
  if (String(card.node_type || '') === 'event') {
    return historyEventLabel(card.status_code, card.label)
  }
  return historyStatusLabel(stage, card.status_code)
}

function showCardStatus(card: SwimCard) {
  if (!card.status_code) return false
  if (String(card.node_type || '') === 'event') return false
  return true
}

function typeLabel(t: unknown) {
  const m: Record<string, string> = {
    doc: '单据',
    doc_item: '明细',
    split_line: '拆分行',
    device: '台账',
    slot: '台份',
    pre_device: '预台账',
    chain: '采购过程',
    attempt: '招标轮次',
    event: '事件',
    party_person: '人员',
    party_supplier: '供应商',
    party_manufacturer: '厂家'
  }
  return m[String(t || '')] || '对象'
}
</script>

<style scoped>
.swim-scroll {
  overflow-x: auto;
  padding-bottom: 8px;
}
.swim-head,
.swim-row {
  display: grid;
  gap: 6px;
  min-width: 1080px;
  align-items: stretch;
}
.swim-head {
  margin-bottom: 6px;
}
.lane-label-col {
  padding: 8px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
  font-size: 12px;
}
.lane-title {
  font-weight: 600;
  word-break: break-all;
}
.stage-col {
  min-height: 88px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  padding: 6px;
  background: var(--el-bg-color);
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.stage-col.head {
  min-height: auto;
  font-weight: 600;
  font-size: 12px;
  text-align: center;
  background: var(--el-fill-color-blank);
}
.stage-col.empty {
  background: repeating-linear-gradient(
    -45deg,
    var(--el-fill-color-blank),
    var(--el-fill-color-blank) 6px,
    var(--el-fill-color-light) 6px,
    var(--el-fill-color-light) 12px
  );
  opacity: 0.85;
}
.gap-empty {
  color: var(--el-text-color-secondary);
  text-align: center;
  margin: auto;
  font-size: 12px;
  padding: 12px 4px;
}
.card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  width: 100%;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  padding: 4px 6px;
  background: #fff;
  cursor: pointer;
  text-align: left;
  font: inherit;
}
.card:hover {
  border-color: var(--el-color-primary-light-3);
}
.card.hl {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5);
  font-weight: 600;
}
.card.nt-doc_item {
  border-left: 3px solid #909399;
}
.card.nt-split_line {
  border-left: 3px solid #e6a23c;
}
.card.nt-device {
  border-left: 3px solid #f56c6c;
}
.card.nt-doc {
  border-left: 3px solid #409eff;
}
.card.nt-event {
  border-left: 3px solid #67c23a;
  background: #f0f9eb;
}
.card.nt-party_person,
.card.nt-party_supplier,
.card.nt-party_manufacturer {
  border-left: 3px solid #9b59b6;
}
.card-type {
  font-size: 10px;
  color: var(--el-text-color-secondary);
}
.card-main {
  font-size: 12px;
  word-break: break-all;
}
.card-status {
  font-size: 10px;
  color: var(--el-text-color-secondary);
}
</style>
