<template>
  <MasterDetailPage
    ref="pageRef"
    :config="config"
    save-url="/purchase/plan"
    business-type="purchase_plan"
  >
    <template #actions-after>
      <el-button @click="printPlan">打印</el-button>
      <el-button type="primary" plain @click="exportWord">导出 Word</el-button>
      <el-button @click="openExtras">签字件 / 审核进程</el-button>
    </template>
  </MasterDetailPage>

  <el-drawer v-model="extrasVisible" title="申请单附件与审核进程" size="520px" destroy-on-close>
    <template v-if="activeId">
      <h4 class="extras-title">签字 / 扫描件附件</h4>
      <BizDocFilesPanel entity-type="purchase_plan" :entity-id="activeId" :biz-no="activeNo" />
      <h4 class="extras-title">手工审核进程</h4>
      <BizManualAuditPanel entity-type="purchase_plan" :entity-id="activeId" :biz-no="activeNo" />
    </template>
    <el-empty v-else description="请先勾选一条申请单" />
  </el-drawer>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import MasterDetailPage from '@/components/MasterDetailPage.vue'
import BizDocFilesPanel from '@/components/biz/BizDocFilesPanel.vue'
import BizManualAuditPanel from '@/components/biz/BizManualAuditPanel.vue'
import { getPageConfig } from '@/config/pageRegistry'
import { printPlanDoc } from '@/utils/printDoc'
import http from '@/api/http'
import { downloadApiFile } from '@/utils/fileDownload'

const config = getPageConfig('/purchase/apply')!
const pageRef = ref<InstanceType<typeof MasterDetailPage>>()
const extrasVisible = ref(false)
const activeId = ref('')
const activeNo = ref('')

function currentRow() {
  return pageRef.value?.resolveTargetRow?.() as Record<string, unknown> | undefined
}

async function printPlan() {
  const row = currentRow()
  if (!row?.id) {
    ElMessage.warning('请先勾选一条单据')
    return
  }
  const { data } = await http.get(`/purchase/plan/${row.id}`)
  if (data.code !== 0 || !data.data) return
  printPlanDoc(data.data)
}

async function exportWord() {
  const row = currentRow()
  if (!row?.id) {
    ElMessage.warning('请先勾选一条单据')
    return
  }
  try {
    await downloadApiFile(`/purchase/plan/${row.id}/export-word`, `采购申请_${row.plan_no || row.id}.docx`)
    ElMessage.success('已导出 Word')
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '导出失败')
  }
}

function openExtras() {
  const row = currentRow()
  if (!row?.id) {
    ElMessage.warning('请先勾选一条单据')
    return
  }
  activeId.value = String(row.id)
  activeNo.value = String(row.plan_no || '')
  extrasVisible.value = true
}
</script>

<style scoped>
.extras-title {
  margin: 12px 0 8px;
  font-size: 14px;
}
</style>
