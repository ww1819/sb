<template>
  <div class="front-stage-page">
    <el-card shadow="never" class="toolbar">
      <el-form inline @submit.prevent="load">
        <el-form-item label="关键词">
          <el-input v-model="keyword" clearable placeholder="单号/计划/摘要" style="width: 200px" />
        </el-form-item>
        <el-form-item label="阶段">
          <el-select v-model="stage" clearable placeholder="全部" style="width: 140px">
            <el-option v-for="s in stages" :key="s" :label="stageLabel(s)" :value="s" />
          </el-select>
        </el-form-item>
        <el-form-item label="结果">
          <el-select v-model="result" clearable placeholder="全部" style="width: 120px">
            <el-option label="草稿" value="draft" />
            <el-option label="进行中" value="in_progress" />
            <el-option label="通过" value="passed" />
            <el-option label="未通过" value="rejected" />
            <el-option label="已取消" value="cancelled" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="load">查询</el-button>
          <el-button type="success" @click="openForm()">新建</el-button>
        </el-form-item>
      </el-form>
      <p class="hint">招标前阶段挂采购计划与业务链，投影至台账生命周期；不强制阶段顺序。</p>
    </el-card>

    <el-table v-loading="loading" :data="rows" size="small" stripe>
      <el-table-column prop="stage_no" label="单号" min-width="130" />
      <el-table-column label="阶段" width="110">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'lifecycle_stage', value: row.stage }) }}
        </template>
      </el-table-column>
      <el-table-column prop="plan_code" label="计划编号" min-width="120" />
      <el-table-column prop="title" label="标题" min-width="140" show-overflow-tooltip />
      <el-table-column prop="estimated_amount" label="预算金额" width="110" />
      <el-table-column label="结果" width="90">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'lifecycle_result', value: row.result }) }}
        </template>
      </el-table-column>
      <el-table-column prop="applicant_name" label="责任人" width="90" />
      <el-table-column prop="occurred_at" label="发生时间" min-width="150" />
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openForm(row)">修改</el-button>
          <el-button
            v-if="editable(row)"
            link
            type="success"
            @click="decide(row, 'pass')"
          >通过</el-button>
          <el-button
            v-if="editable(row)"
            link
            type="warning"
            @click="decide(row, 'reject')"
          >驳回</el-button>
          <el-button
            v-if="editable(row)"
            link
            type="danger"
            @click="remove(row)"
          >删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <AppModal v-model="formVisible" :title="form.id ? '编辑招标前阶段' : '新建招标前阶段'" size="md">
      <el-form label-width="100px">
        <el-form-item label="阶段" required>
          <el-select v-model="form.stage" style="width: 100%">
            <el-option v-for="s in stages" :key="s" :label="stageLabel(s)" :value="s" />
          </el-select>
        </el-form-item>
        <el-form-item label="采购计划" required>
          <div class="plan-pick">
            <el-input
              :model-value="form.plan_label || form.plan_id"
              readonly
              placeholder="点击选择计划"
            />
            <el-button @click="planPickerVisible = true">选择</el-button>
          </div>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="form.title" />
        </el-form-item>
        <el-form-item label="摘要">
          <el-input v-model="form.summary" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="预算金额">
          <el-input-number v-model="form.estimated_amount" :min="0" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="附件">
          <FileUploadField v-model="form.attachment_url" placeholder="上传论证/调研附件" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </AppModal>

    <PurchasePlanPicker v-model="planPickerVisible" @confirm="onPlanPicked" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import FileUploadField from '@/components/form/FileUploadField.vue'
import PurchasePlanPicker from '@/components/purchase/PurchasePlanPicker.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const stages = ['demand_research', 'engineer_review', 'argumentation', 'demand_submit', 'meeting'] as const
function stageLabel(s: string) {
  return resolveCodedLabel({ dictType: 'lifecycle_stage', value: s })
}

const loading = ref(false)
const saving = ref(false)
const keyword = ref('')
const stage = ref('')
const result = ref('')
const rows = ref<Record<string, unknown>[]>([])
const formVisible = ref(false)
const planPickerVisible = ref(false)
const form = reactive({
  id: '',
  stage: 'demand_research',
  plan_id: '',
  plan_label: '',
  title: '',
  summary: '',
  estimated_amount: undefined as number | undefined,
  attachment_url: '',
  remark: ''
})

function editable(row: Record<string, unknown>) {
  return row.result === 'draft' || row.result === 'in_progress'
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/purchase/front-stage/page', {
      params: {
        page: 1,
        size: 50,
        keyword: keyword.value || undefined,
        stage: stage.value || undefined,
        result: result.value || undefined
      }
    })
    rows.value = data.data?.records ?? []
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

function openForm(row?: Record<string, unknown>) {
  form.id = row?.id ? String(row.id) : ''
  form.stage = row?.stage ? String(row.stage) : 'demand_research'
  form.plan_id = row?.plan_id ? String(row.plan_id) : ''
  form.plan_label = row?.plan_code ? String(row.plan_code) : ''
  form.title = row?.title ? String(row.title) : ''
  form.summary = row?.summary ? String(row.summary) : ''
  form.estimated_amount = row?.estimated_amount != null && row.estimated_amount !== ''
    ? Number(row.estimated_amount)
    : undefined
  form.attachment_url = row?.attachment_url ? String(row.attachment_url) : ''
  form.remark = row?.remark ? String(row.remark) : ''
  formVisible.value = true
}

function onPlanPicked(plan: Record<string, unknown>) {
  form.plan_id = String(plan.id || '')
  form.plan_label = String(plan.plan_code || plan.id || '')
}

async function save() {
  if (!form.plan_id.trim()) {
    ElMessage.warning('请填写计划 ID')
    return
  }
  saving.value = true
  try {
    await http.post('/purchase/front-stage', {
      id: form.id || undefined,
      stage: form.stage,
      plan_id: form.plan_id.trim(),
      title: form.title || undefined,
      summary: form.summary || undefined,
      estimated_amount: form.estimated_amount,
      attachment_url: form.attachment_url || undefined,
      remark: form.remark || undefined,
      client: 'web'
    })
    ElMessage.success('已保存')
    formVisible.value = false
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function decide(row: Record<string, unknown>, action: 'pass' | 'reject') {
  try {
    await ElMessageBox.confirm(
      action === 'pass' ? '确认标记为通过？' : '确认标记为未通过？',
      '裁定',
      { type: action === 'pass' ? 'success' : 'warning' }
    )
  } catch {
    return
  }
  try {
    await http.post(`/purchase/front-stage/${row.id}/${action}`, { client: 'web' })
    ElMessage.success('已更新')
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '操作失败')
  }
}

async function remove(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('仅草稿/进行中可删。确认删除？', '删除', { type: 'warning' })
  } catch {
    return
  }
  try {
    await http.delete(`/purchase/front-stage/${row.id}`, { data: { client: 'web' } })
    ElMessage.success('已删除')
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '删除失败')
  }
}

onMounted(load)
</script>

<style scoped>
.front-stage-page {
  padding: 12px;
  min-width: 0;
}
.toolbar {
  margin-bottom: 12px;
}
.toolbar :deep(.el-form-item) {
  margin-bottom: 8px;
}
.hint {
  margin: 8px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.4;
}
.plan-pick {
  display: flex;
  gap: 8px;
  width: 100%;
  min-width: 0;
}
.plan-pick .el-input {
  flex: 1;
  min-width: 0;
}
.front-stage-page :deep(.el-table) {
  width: 100%;
}
</style>
