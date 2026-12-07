<template>
  <div class="device-param-page">
    <el-card shadow="never" class="toolbar">
      <el-form inline @submit.prevent="load">
        <el-form-item label="关键词">
          <el-input v-model="keyword" clearable placeholder="单号/申请号/设备" style="width: 200px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="status" clearable placeholder="全部" style="width: 120px">
            <el-option
              v-for="s in statuses"
              :key="s"
              :label="resolveCodedLabel({ dictType: 'purchase_param_status', value: s })"
              :value="s"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="load">查询</el-button>
          <el-button type="primary" plain @click="openCreate">新建</el-button>
        </el-form-item>
      </el-form>
      <p class="hint">申请确认后临床填写技术参数；无院方 Word 时用内置标准行套打，可在「Word 套打模板」上传院方模板（业务类型=设备参数）。</p>
    </el-card>

    <el-table v-loading="loading" :data="rows" size="small" stripe border>
      <el-table-column prop="param_no" label="参数单号" min-width="140" />
      <el-table-column prop="plan_code" label="申请单号" min-width="130" />
      <el-table-column prop="device_name" label="设备名称" min-width="140" show-overflow-tooltip />
      <el-table-column prop="specification" label="规格型号" min-width="120" show-overflow-tooltip />
      <el-table-column prop="dept_name" label="科室" min-width="120" show-overflow-tooltip />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'purchase_param_status', value: row.status }) }}
        </template>
      </el-table-column>
      <el-table-column prop="submitted_by_name" label="提交人" width="100" />
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row, true)">查看</el-button>
          <el-button v-if="row.status === 'draft'" link type="primary" @click="openEdit(row, false)">编辑</el-button>
          <el-dropdown trigger="click" @command="(cmd: string) => onParamMore(cmd, row)">
            <el-button link type="primary">更多</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-if="row.status === 'draft'" command="submit">提交</el-dropdown-item>
                <el-dropdown-item v-if="row.status === 'submitted'" command="revert">撤回草稿</el-dropdown-item>
                <el-dropdown-item command="export">导出 Word</el-dropdown-item>
                <el-dropdown-item v-if="row.status === 'draft'" divided command="remove">删除</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
    </el-table>
    <div class="pager">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        :total="total"
        layout="total, sizes, prev, pager, next"
        :page-sizes="[20, 50, 100]"
        background
        @current-change="load"
        @size-change="onPageSizeChange"
      />
    </div>

    <AppModal
      v-model="visible"
      :title="readonly ? '查看设备参数' : form.id ? '编辑设备参数' : '新建设备参数'"
      size="lg"
    >
      <el-form label-width="100px" class="param-form">
        <el-form-item label="采购申请" required>
          <el-input
            v-model="form.plan_code"
            readonly
            placeholder="从已确认申请创建"
            style="width: calc(100% - 100px); margin-right: 8px"
          />
          <el-button v-if="!readonly && !form.id" @click="pickPlan">选择</el-button>
        </el-form-item>
        <el-form-item label="设备名称" required>
          <el-input v-model="form.device_name" :readonly="readonly" maxlength="200" />
        </el-form-item>
        <el-form-item label="规格型号">
          <el-input v-model="form.specification" :readonly="readonly" maxlength="200" />
        </el-form-item>
        <el-form-item label="科室">
          <el-input v-model="form.dept_name" readonly placeholder="随申请带出" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" :readonly="readonly" />
        </el-form-item>
        <el-form-item label="参数明细" required>
          <div class="items-wrap">
            <el-table :data="form.items" size="small" border>
              <el-table-column label="核心" width="60" align="center">
                <template #default="{ row }">
                  <el-checkbox v-model="row.is_core" :disabled="readonly" />
                </template>
              </el-table-column>
              <el-table-column label="参数名称" min-width="180">
                <template #default="{ row }">
                  <el-input v-model="row.param_name" :readonly="readonly" />
                </template>
              </el-table-column>
              <el-table-column label="要求 / 指标" min-width="220">
                <template #default="{ row }">
                  <el-input v-model="row.requirement" type="textarea" :rows="2" :readonly="readonly" />
                </template>
              </el-table-column>
              <el-table-column v-if="!readonly" label="操作" width="70" fixed="right">
                <template #default="{ $index }">
                  <el-button link type="danger" @click="form.items.splice($index, 1)">删</el-button>
                </template>
              </el-table-column>
            </el-table>
            <el-button v-if="!readonly" class="add-item" @click="addItem">添加参数行</el-button>
          </div>
        </el-form-item>
        <el-form-item v-if="form.id" label="附件">
          <BizDocFilesPanel
            entity-type="purchase_device_param"
            :entity-id="form.id"
            :readonly="readonly"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">关闭</el-button>
        <el-button v-if="!readonly" type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </AppModal>

    <AppModal v-model="planPickVisible" title="选择已确认采购申请" size="md">
      <el-input
        v-model="planKeyword"
        clearable
        placeholder="申请单号 / 设备"
        style="margin-bottom: 8px"
        @keyup.enter="loadPlans"
      />
      <el-button type="primary" size="small" :loading="planLoading" @click="loadPlans">查询</el-button>
      <el-table
        v-loading="planLoading"
        :data="planRows"
        size="small"
        highlight-current-row
        style="margin-top: 8px"
        @current-change="(r: Record<string, unknown> | null) => (pickedPlan = r)"
      >
        <el-table-column prop="plan_code" label="申请单号" width="140" />
        <el-table-column prop="device_name" label="设备" min-width="140" show-overflow-tooltip />
        <el-table-column prop="dept_name" label="科室" min-width="100" show-overflow-tooltip />
      </el-table>
      <template #footer>
        <el-button @click="planPickVisible = false">取消</el-button>
        <el-button type="primary" @click="confirmPickPlan">确定</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import BizDocFilesPanel from '@/components/biz/BizDocFilesPanel.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { downloadApiFile } from '@/utils/fileDownload'

const statuses = ['draft', 'submitted'] as const
const route = useRoute()
const loading = ref(false)
const saving = ref(false)
const keyword = ref('')
const status = ref('')
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const pageSize = ref(50)
const total = ref(0)
const visible = ref(false)
const readonly = ref(false)
const planPickVisible = ref(false)
const planLoading = ref(false)
const planKeyword = ref('')
const planRows = ref<Record<string, unknown>[]>([])
const pickedPlan = ref<Record<string, unknown> | null>(null)
const pendingPlanId = ref('')

type ItemRow = { param_name: string; requirement: string; is_core: boolean }

const form = reactive({
  id: '',
  plan_id: '',
  plan_code: '',
  device_name: '',
  specification: '',
  dept_id: '',
  dept_name: '',
  remark: '',
  items: [] as ItemRow[]
})

function resetForm() {
  form.id = ''
  form.plan_id = ''
  form.plan_code = ''
  form.device_name = ''
  form.specification = ''
  form.dept_id = ''
  form.dept_name = ''
  form.remark = ''
  form.items = []
}

function onPageSizeChange() {
  page.value = 1
  void load()
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/purchase/device-param/page', {
      params: {
        page: page.value,
        size: pageSize.value,
        keyword: keyword.value || undefined,
        status: status.value || undefined,
        planId: pendingPlanId.value || undefined
      }
    })
    rows.value = data.data?.records ?? []
    total.value = Number(data.data?.total ?? rows.value.length)
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

function addItem() {
  form.items.push({ param_name: '', requirement: '', is_core: false })
}

const DEFAULT_PARAM_NAMES: Array<{ param_name: string; is_core: boolean }> = [
  { param_name: '基本功能 / 成像或工作模式', is_core: true },
  { param_name: '核心性能指标', is_core: true },
  { param_name: '配置清单', is_core: true },
  { param_name: '探头 / 配件', is_core: false },
  { param_name: '软件与接口', is_core: false },
  { param_name: '耗材要求', is_core: false },
  { param_name: '安装条件（场地 / 电源 / 环境）', is_core: false },
  { param_name: '操作人员要求', is_core: false },
  { param_name: '售后维保', is_core: false },
  { param_name: '验收标准', is_core: true },
  { param_name: '推荐品牌型号（不少于 3 家，非排他）', is_core: false },
  { param_name: '其他说明', is_core: false }
]

async function openCreate() {
  resetForm()
  form.items = DEFAULT_PARAM_NAMES.map((x) => ({
    param_name: x.param_name,
    requirement: '',
    is_core: x.is_core
  }))
  readonly.value = false
  visible.value = true
  if (pendingPlanId.value) {
    await fillPlanHeader(pendingPlanId.value)
  }
}

async function fillPlanHeader(planId: string) {
  try {
    const { data } = await http.get(`/purchase/plan/${planId}`)
    const plan = data.data as Record<string, unknown>
    if (String(plan.apply_confirm_status || '') !== 'confirmed') {
      ElMessage.warning('该申请尚未确认，确认后方可建参数单')
      return
    }
    form.plan_id = String(plan.id || planId)
    form.plan_code = String(plan.plan_code || '')
    form.device_name = String(plan.device_name || '')
    form.specification = String(plan.specification || plan.model || '')
    form.dept_id = String(plan.dept_id || '')
    form.dept_name = String(plan.dept_name || '')
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载申请失败')
  }
}

async function bootstrapFromPlan(planId: string) {
  try {
    const { data } = await http.post(`/purchase/device-param/from-plan/${planId}`, { client: 'web' })
    const row = data.data as Record<string, unknown>
    await fillForm(row, false)
    ElMessage.success('已按标准模板创建设备参数单')
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '从申请创建失败')
  }
}

async function openEdit(row: Record<string, unknown>, viewOnly: boolean) {
  try {
    const { data } = await http.get(`/purchase/device-param/${row.id}`)
    await fillForm(data.data as Record<string, unknown>, viewOnly)
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载详情失败')
  }
}

async function fillForm(row: Record<string, unknown>, viewOnly: boolean) {
  form.id = String(row.id || '')
  form.plan_id = String(row.plan_id || '')
  form.plan_code = String(row.plan_code || '')
  form.device_name = String(row.device_name || '')
  form.specification = String(row.specification || '')
  form.dept_id = String(row.dept_id || '')
  form.dept_name = String(row.dept_name || '')
  form.remark = String(row.remark || '')
  const items = Array.isArray(row.items) ? row.items : []
  form.items = items.map((it: Record<string, unknown>) => ({
    param_name: String(it.param_name || ''),
    requirement: String(it.requirement || ''),
    is_core: it.is_core === true || it.is_core === 'true' || it.is_core === 1
  }))
  readonly.value = viewOnly || String(row.status) === 'submitted'
  visible.value = true
}

function pickPlan() {
  planPickVisible.value = true
  void loadPlans()
}

async function loadPlans() {
  planLoading.value = true
  try {
    const { data } = await http.get('/purchase/plan/page', {
      params: {
        page: 1,
        size: 30,
        keyword: planKeyword.value || undefined,
        apply_confirm_status: 'confirmed'
      }
    })
    planRows.value = (data.data?.records ?? []).filter(
      (r: Record<string, unknown>) => String(r.apply_confirm_status || '') === 'confirmed'
    )
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载申请失败')
  } finally {
    planLoading.value = false
  }
}

function confirmPickPlan() {
  if (!pickedPlan.value?.id) {
    ElMessage.warning('请选择一条申请')
    return
  }
  form.plan_id = String(pickedPlan.value.id)
  form.plan_code = String(pickedPlan.value.plan_code || '')
  form.device_name = String(pickedPlan.value.device_name || form.device_name)
  form.specification = String(
    pickedPlan.value.specification || pickedPlan.value.model || form.specification || ''
  )
  form.dept_id = String(pickedPlan.value.dept_id || '')
  form.dept_name = String(pickedPlan.value.dept_name || '')
  planPickVisible.value = false
}

async function save() {
  if (!form.plan_id) {
    ElMessage.warning('请选择采购申请')
    return
  }
  if (!form.device_name.trim()) {
    ElMessage.warning('请填写设备名称')
    return
  }
  saving.value = true
  try {
    const payload = {
      id: form.id || undefined,
      plan_id: form.plan_id,
      device_name: form.device_name,
      specification: form.specification,
      dept_id: form.dept_id || undefined,
      dept_name: form.dept_name || undefined,
      remark: form.remark,
      items: form.items,
      client: 'web'
    }
    const { data } = await http.post('/purchase/device-param', payload)
    ElMessage.success('已保存')
    await fillForm(data.data as Record<string, unknown>, false)
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

function onParamMore(cmd: string, row: Record<string, unknown>) {
  if (cmd === 'submit') void submit(row)
  else if (cmd === 'revert') void revertDraft(row)
  else if (cmd === 'export') void exportWord(row)
  else if (cmd === 'remove') void remove(row)
}

async function submit(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('提交后参数单只读，确认提交？', '提交', { type: 'warning' })
    await http.post(`/purchase/device-param/${row.id}/submit`, { client: 'web' })
    ElMessage.success('已提交')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '提交失败')
  }
}

async function revertDraft(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('撤回后可继续编辑，确认？', '撤回草稿', { type: 'warning' })
    await http.post(`/purchase/device-param/${row.id}/revert-draft`, { client: 'web' })
    ElMessage.success('已撤回为草稿')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '撤回失败')
  }
}

async function remove(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认删除该参数单？', '删除', { type: 'warning' })
    await http.delete(`/purchase/device-param/${row.id}`, { data: { client: 'web' } })
    ElMessage.success('已删除')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '删除失败')
  }
}

async function exportWord(row: Record<string, unknown>) {
  try {
    await downloadApiFile(
      `/purchase/device-param/${row.id}/export-word`,
      `设备参数_${row.param_no || row.id}.docx`
    )
    ElMessage.success('已导出 Word')
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '导出失败')
  }
}

onMounted(async () => {
  const q = route.query.planId
  if (typeof q === 'string' && q) {
    pendingPlanId.value = q
  }
  await load()
  if (pendingPlanId.value && rows.value.length === 0) {
    await bootstrapFromPlan(pendingPlanId.value)
  }
})
</script>

<style scoped>
.device-param-page {
  padding: 12px;
  min-width: 0;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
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
.param-form {
  max-height: 70vh;
  overflow: auto;
  padding-right: 4px;
}
.items-wrap {
  width: 100%;
}
.add-item {
  margin-top: 8px;
}
</style>
