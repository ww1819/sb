<template>
  <div class="purchase-trace page-view--scroll">
    <el-card shadow="never">
      <el-form inline @submit.prevent="search">
        <el-form-item label="追溯关键词">
          <el-input v-model="keyword" placeholder="计划/合同/业务链编号" clearable style="width:280px" />
        </el-form-item>
        <el-form-item label="中断">
          <el-checkbox v-model="interruptOnly">仅含中断（流标/未通过/取消/重组）</el-checkbox>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">查询全链路</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-empty v-if="searched && !chains.length && !dagChains.length" description="未找到匹配业务链" />

    <el-card v-if="dagChains.length" shadow="never" class="dag-card">
      <template #header>
        <span>采购链 DAG（Attempt / 重新组包）</span>
        <el-tag v-if="interruptOnly" size="small" type="danger" style="margin-left: 8px">仅中断</el-tag>
      </template>
      <el-tabs v-model="activeDagId">
        <el-tab-pane
          v-for="c in dagChains"
          :key="String(c.id)"
          :label="String(c.chain_no || c.id)"
          :name="String(c.id)"
        >
          <PurchaseChainDagPanel
            :chain-id="String(c.id)"
            @open-chain="onOpenChain"
            @updated="reloadDagList"
          />
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <div v-for="(chain, idx) in chains" :key="idx" class="chain-block">
      <el-card shadow="never">
        <template #header>
          <span>业务链：{{ chain.plan?.business_chain_no || chain.plan?.plan_code }}</span>
        </template>

        <el-descriptions :column="3" border size="small" title="采购计划">
          <el-descriptions-item label="计划编号">{{ chain.plan?.plan_code }}</el-descriptions-item>
          <el-descriptions-item label="审批状态">{{ label('approval_status', chain.plan?.approval_status) }}</el-descriptions-item>
          <el-descriptions-item label="预算">{{ chain.plan?.total_budget }}</el-descriptions-item>
        </el-descriptions>

        <h4 class="section-title">采购项目</h4>
        <el-table :data="chain.projects || []" size="small" stripe>
          <el-table-column prop="project_code" label="项目编号" />
          <el-table-column prop="project_name" label="项目名称" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">{{ label('project_status', row.status) }}</template>
          </el-table-column>
          <el-table-column prop="total_amount" label="金额" width="100" />
        </el-table>

        <h4 class="section-title">采购合同</h4>
        <el-table :data="chain.contracts || []" size="small" stripe>
          <el-table-column prop="contract_code" label="合同编号" />
          <el-table-column prop="contract_name" label="合同名称" />
          <el-table-column label="审批" width="90">
            <template #default="{ row }">{{ label('contract_approval_status', row.approval_status) }}</template>
          </el-table-column>
          <el-table-column prop="payment_progress" label="付款%" width="80" />
        </el-table>

        <h4 class="section-title">安装验收</h4>
        <el-table :data="chain.acceptances || []" size="small" stripe>
          <el-table-column prop="acceptance_no" label="验收单号" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">{{ label('acceptance_status', row.acceptance_status) }}</template>
          </el-table-column>
          <el-table-column label="审批" width="90">
            <template #default="{ row }">{{ label('acceptance_review_status', row.approval_status) }}</template>
          </el-table-column>
        </el-table>

        <h4 class="section-title">设备入库</h4>
        <el-table :data="chain.entries || []" size="small" stripe>
          <el-table-column prop="entry_no" label="入库单号" />
          <el-table-column prop="business_chain_no" label="业务链编号" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">{{ label('entry_status', row.status) }}</template>
          </el-table-column>
        </el-table>

        <h4 class="section-title">台账设备</h4>
        <el-table :data="chain.devices || []" size="small" stripe>
          <el-table-column prop="device_code" label="设备编码" />
          <el-table-column prop="device_name" label="设备名称" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">{{ label('device_status', row.device_status) }}</template>
          </el-table-column>
        </el-table>

        <h4 class="section-title">合同付款</h4>
        <el-table :data="chain.payments || []" size="small" stripe>
          <el-table-column prop="payment_no" label="付款单号" />
          <el-table-column label="阶段" width="90">
            <template #default="{ row }">{{ label('payment_stage', row.payment_stage) }}</template>
          </el-table-column>
          <el-table-column prop="payment_amount" label="金额" width="100" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">{{ label('payment_status', row.status) }}</template>
          </el-table-column>
        </el-table>
      </el-card>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import http from '@/api/http'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import PurchaseChainDagPanel from '@/components/purchase/PurchaseChainDagPanel.vue'

function label(dictType: string, value: unknown) {
  return resolveCodedLabel({ dictType, value })
}

interface PurchasePlanTrace {
  business_chain_no?: string
  plan_code?: string
  approval_status?: string
  total_budget?: number | string
}

interface PurchaseChain {
  plan?: PurchasePlanTrace
  projects?: Record<string, unknown>[]
  contracts?: Record<string, unknown>[]
  acceptances?: Record<string, unknown>[]
  entries?: Record<string, unknown>[]
  devices?: Record<string, unknown>[]
  payments?: Record<string, unknown>[]
}

const keyword = ref('')
const interruptOnly = ref(false)
const chains = ref<PurchaseChain[]>([])
const dagChains = ref<Record<string, unknown>[]>([])
const activeDagId = ref('')
const searched = ref(false)

function chainPageParams(kw: string) {
  const params: Record<string, unknown> = { page: 1, size: 20, keyword: kw || undefined }
  if (interruptOnly.value) params.interrupt_only = '1'
  return params
}

async function search() {
  if (!keyword.value.trim() && !interruptOnly.value) return
  searched.value = true
  const kw = keyword.value.trim()
  const tasks: Promise<{ data: { code?: number; data?: { chains?: PurchaseChain[]; records?: Record<string, unknown>[] } } }>[] = [
    http.get('/purchase/biz-chain/page', { params: chainPageParams(kw) })
  ]
  if (kw) {
    tasks.unshift(http.get('/purchase/trace', { params: { keyword: kw } }))
  }
  const results = await Promise.all(tasks)
  if (kw) {
    const traceRes = results[0]
    const chainRes = results[1]
    chains.value = traceRes.data.code === 0 ? (traceRes.data.data?.chains ?? []) : []
    dagChains.value = chainRes.data.data?.records ?? []
  } else {
    chains.value = []
    dagChains.value = results[0].data.data?.records ?? []
  }
  activeDagId.value = dagChains.value[0] ? String(dagChains.value[0].id) : ''
}

async function reloadDagList() {
  const { data } = await http.get('/purchase/biz-chain/page', {
    params: chainPageParams(keyword.value.trim())
  })
  dagChains.value = data.data?.records ?? []
}

function onOpenChain(id: string) {
  if (!dagChains.value.some((c) => String(c.id) === id)) {
    dagChains.value = [...dagChains.value, { id, chain_no: id }]
  }
  activeDagId.value = id
}
</script>

<style scoped>
.purchase-trace { padding: 8px; }
.chain-block { margin-top: 16px; }
.dag-card { margin-top: 16px; }
.section-title { margin: 16px 0 8px; font-size: 14px; color: var(--el-text-color-secondary); }
</style>
