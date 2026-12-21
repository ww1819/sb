<template>
  <WorkflowCrudPage
    ref="pageRef"
    :config="config"
    save-url="/asset/scrap"
    business-type="device_scrap"
    hide-add
    force-view-mode
    :approval-on-view="false"
    :can-edit="() => false"
    :can-delete="() => false"
  >
    <template #extra-columns>
      <el-table-column label="审核" width="72" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="canReview(row)"
            link
            type="success"
            @click.stop="pageRef?.openReview(row)"
          >
            审核
          </el-button>
        </template>
      </el-table-column>
    </template>
  </WorkflowCrudPage>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import WorkflowCrudPage from '@/components/WorkflowCrudPage.vue'
import { getPageConfig } from '@/config/pageRegistry'

const config = computed(() => getPageConfig('/warehouse/scrap-review')!)
const pageRef = ref<InstanceType<typeof WorkflowCrudPage> | null>(null)

function canReview(row: Record<string, unknown>) {
  const st = String(row.approval_status ?? row.status ?? '')
  return st === 'pending' || st === 'submitted'
}
</script>
