<template>
  <AppModal v-model="visible" title="选择采购计划" size="lg" @close="onClose">
    <el-form :inline="true" class="filter-form" @submit.prevent="load">
      <el-form-item label="关键词">
        <el-input
          v-model="keyword"
          clearable
          placeholder="计划编号/科室/申请人"
          @keyup.enter="load"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="load">查询</el-button>
        <el-button @click="onReset">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table
      v-loading="loading"
      :data="rows"
      row-key="id"
      highlight-current-row
      max-height="420"
      @row-click="onRowClick"
      @row-dblclick="confirmRow"
    >
      <el-table-column width="48">
        <template #default="{ row }">
          <el-radio :model-value="selectedId" :value="String(row.id)" @change="selectRow(row)" />
        </template>
      </el-table-column>
      <el-table-column prop="plan_code" label="计划编号" min-width="130" />
      <el-table-column prop="dept_name" label="科室" min-width="120" show-overflow-tooltip />
      <el-table-column prop="applicant_name" label="申请人" width="100" />
      <el-table-column prop="approval_status" label="审批" width="100">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'approval_status', value: row.approval_status }) }}
        </template>
      </el-table-column>
      <el-table-column prop="total_budget" label="预算" width="100" />
    </el-table>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :disabled="!selected" @click="confirmRow(selected!)">确认</el-button>
    </template>
  </AppModal>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const props = defineProps<{ modelValue: boolean }>()
const emit = defineEmits<{
  'update:modelValue': [v: boolean]
  confirm: [plan: Record<string, unknown>]
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const loading = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const selected = ref<Record<string, unknown> | null>(null)
const selectedId = computed(() => (selected.value?.id ? String(selected.value.id) : ''))
const keyword = ref('')

async function load() {
  loading.value = true
  try {
    const params: Record<string, string | number> = { page: 1, size: 100 }
    if (keyword.value.trim()) params.keyword = keyword.value.trim()
    const { data } = await http.get('/purchase/plan/page', { params })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '加载计划失败')
      rows.value = []
      return
    }
    rows.value = (data.data?.records ?? []) as Record<string, unknown>[]
  } finally {
    loading.value = false
  }
}

function selectRow(row: Record<string, unknown>) {
  selected.value = row
}
function onRowClick(row: Record<string, unknown>) {
  selectRow(row)
}
function confirmRow(row: Record<string, unknown>) {
  emit('confirm', row)
  visible.value = false
}
function onReset() {
  keyword.value = ''
  load()
}
function onClose() {
  selected.value = null
}

watch(
  () => props.modelValue,
  (v) => {
    if (v) {
      selected.value = null
      load()
    }
  }
)
</script>
