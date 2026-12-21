<template>
  <WorkflowCrudPage
    ref="pageRef"
    :config="config"
    save-url="/asset/scrap"
    business-type="device_scrap"
    :can-edit="canEditScrap"
    :can-delete="canEditScrap"
  >
    <template #toolbar-extra="{ form, reload, editorMode }">
      <el-button
        v-if="editorMode !== 'view' && form?.id && (form.status === 'draft' || form.status === 'rejected')"
        @click="evaluate(form, reload)"
      >
        评估
      </el-button>
      <el-button
        v-if="editorMode !== 'view' && form?.id && form.status === 'approved'"
        type="warning"
        @click="dispose(form, reload)"
      >
        处置归档
      </el-button>
    </template>
    <template #row-actions="{ row }">
      <el-button
        v-if="row.status === 'approved'"
        link
        type="warning"
        @click.stop="dispose(row, () => pageRef?.load())"
      >
        处置归档
      </el-button>
    </template>
  </WorkflowCrudPage>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import http from '@/api/http'
import WorkflowCrudPage from '@/components/WorkflowCrudPage.vue'
import { getPageConfig } from '@/config/pageRegistry'

const route = useRoute()
const path = computed(() => '/' + String(route.params.module) + '/' + String(route.params.page))
const config = computed(() => getPageConfig(path.value)!)
const pageRef = ref<InstanceType<typeof WorkflowCrudPage> | null>(null)

function canEditScrap(row: Record<string, unknown>) {
  const st = String(row.status ?? '')
  return st === 'draft' || st === 'rejected'
}

async function evaluate(form: Record<string, unknown>, reload?: () => void) {
  await http.post(`/asset/scrap/${form.id}/evaluate`, {
    evaluator_id: form.evaluator_id,
    evaluation_result: form.evaluation_result,
    residual_value: form.residual_value
  })
  reload?.()
}

async function dispose(form: Record<string, unknown>, reload?: () => void) {
  await http.post(`/asset/scrap/${form.id}/dispose`, {
    disposal_method: form.disposal_method,
    disposal_destination: form.disposal_destination,
    disposal_proof_url: form.disposal_proof_url,
    disposal_date: form.disposal_date
  })
  reload?.()
}
</script>
