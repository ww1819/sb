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
      <p class="hint">招标前各环节挂到采购计划和采购过程，并显示在台账生命周期中；不强制先后顺序。</p>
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
      <el-table-column label="发生时间" min-width="150">
        <template #default="{ row }">{{ formatDisplayDateTime(row.occurred_at) }}</template>
      </el-table-column>
      <el-table-column label="制单途径" width="90">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'execution_channel', value: row.create_channel }) }}
        </template>
      </el-table-column>
      <el-table-column label="发生方式" width="80">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'record_mode', value: row.record_mode || 'realtime' }) }}
        </template>
      </el-table-column>
      <el-table-column label="操作人" width="90" show-overflow-tooltip>
        <template #default="{ row }">{{ row.operate_by_name || row.updated_by_name || row.created_by_name || '—' }}</template>
      </el-table-column>
      <el-table-column label="操作时间" min-width="150">
        <template #default="{ row }">{{ formatDisplayDateTime(row.operate_at || row.updated_at || row.created_at) }}</template>
      </el-table-column>
      <el-table-column label="操作途径" width="90">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'execution_channel', value: row.operate_channel || row.update_channel || row.create_channel }) }}
        </template>
      </el-table-column>
      <el-table-column label="制单人" width="90" show-overflow-tooltip>
        <template #default="{ row }">{{ row.created_by_name || '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openForm(row)">
            {{ editable(row) ? '修改' : '查看' }}
          </el-button>
          <el-button link type="primary" @click="openChangeLog(row)">变更记录</el-button>
          <el-dropdown v-if="editable(row)" trigger="click">
            <el-button link type="primary">更多</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item @click="decide(row, 'pass')">通过</el-dropdown-item>
                <el-dropdown-item @click="decide(row, 'reject')">驳回</el-dropdown-item>
                <el-dropdown-item divided @click="remove(row)">删除</el-dropdown-item>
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
      v-model="formVisible"
      :title="formReadonly ? '查看招标前阶段' : form.id ? '编辑招标前阶段' : '新建招标前阶段'"
      size="lg"
    >
      <el-form label-width="120px" :disabled="formReadonly">
        <el-form-item label="阶段" required>
          <el-select v-model="form.stage" style="width: 100%" :disabled="formReadonly">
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
            <el-button v-if="!formReadonly" @click="planPickerVisible = true">选择</el-button>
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
        <el-form-item v-if="!form.id" label="附件">
          <FileUploadField v-model="form.attachment_url" placeholder="新建时可先传一个；保存后可继续管理多附件" />
        </el-form-item>
        <el-form-item v-else label="过程附件">
          <BizDocFilesPanel
            entity-type="purchase_front_stage"
            :entity-id="form.id"
            :biz-no="form.stage_no || ''"
            :readonly="formReadonly"
          />
        </el-form-item>
        <template v-if="form.stage === 'engineer_review'">
          <el-divider content-position="left">工程师审核清单</el-divider>
          <el-form-item label="参数符合">
            <el-select v-model="form.chk_param_ok" clearable placeholder="未填" style="width: 100%">
              <el-option label="符合" :value="1" />
              <el-option label="不符合" :value="0" />
            </el-select>
          </el-form-item>
          <el-form-item label="场地符合">
            <el-select v-model="form.chk_site_ok" clearable placeholder="未填" style="width: 100%">
              <el-option label="符合" :value="1" />
              <el-option label="不符合" :value="0" />
            </el-select>
          </el-form-item>
          <el-form-item label="资质符合">
            <el-select v-model="form.chk_qualification_ok" clearable placeholder="未填" style="width: 100%">
              <el-option label="符合" :value="1" />
              <el-option label="不符合" :value="0" />
            </el-select>
          </el-form-item>
          <el-form-item label="利用率说明">
            <el-input v-model="form.utilization_check_note" type="textarea" :rows="2" />
          </el-form-item>
          <el-form-item label="TCO 初审">
            <el-input v-model="form.tco_precheck_note" type="textarea" :rows="2" />
          </el-form-item>
        </template>
        <template v-if="form.stage === 'argumentation'">
          <el-divider content-position="left">论证 TCO</el-divider>
          <el-form-item label="论证等级">
            <el-select v-model="form.demo_level" clearable placeholder="请选择" style="width: 100%">
              <el-option
                v-for="opt in demoLevels"
                :key="opt"
                :label="resolveCodedLabel({ dictType: 'demo_level', value: opt })"
                :value="opt"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="年服务量">
            <el-input-number v-model="form.expected_annual_volume" :min="0" :precision="0" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="设备原值">
            <el-input-number v-model="form.equip_original_value" :min="0" :precision="2" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="年维保成本">
            <el-input-number v-model="form.annual_maint_cost" :min="0" :precision="2" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="年耗材成本">
            <el-input-number v-model="form.annual_consumable_cost" :min="0" :precision="2" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="年能耗成本">
            <el-input-number v-model="form.annual_energy_cost" :min="0" :precision="2" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="年人工成本">
            <el-input-number v-model="form.annual_labor_cost" :min="0" :precision="2" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="年运行成本">
            <el-input :model-value="annualOperatingCost.toFixed(2)" disabled />
          </el-form-item>
          <el-form-item label="单位服务成本">
            <el-input :model-value="unitServiceCost == null ? '—' : unitServiceCost.toFixed(4)" disabled />
          </el-form-item>
          <el-form-item label="回收周期(年)">
            <el-input-number v-model="form.payback_years" :min="0" :precision="2" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="互补性说明">
            <el-input v-model="form.complementarity_note" type="textarea" :rows="2" />
          </el-form-item>
          <el-form-item label="采购方式建议">
            <el-input v-model="form.procurement_suggestion" />
          </el-form-item>
          <el-divider content-position="left">专家意见（可选）</el-divider>
          <div class="expert-toolbar">
            <el-button v-if="!formReadonly" type="primary" plain size="small" @click="addExpert">添加专家</el-button>
            <span class="hint">回收周期/单位服务成本超租户阈值时仅预警</span>
          </div>
          <div v-for="(ex, idx) in form.experts" :key="idx" class="expert-row">
            <el-form-item :label="`专家${idx + 1}`" required>
              <el-input v-model="ex.expert_name" placeholder="姓名" />
            </el-form-item>
            <el-form-item label="单位">
              <el-input v-model="ex.organization" />
            </el-form-item>
            <el-form-item label="职称">
              <el-input v-model="ex.title" />
            </el-form-item>
            <el-form-item label="建议">
              <el-select v-model="ex.recommend" clearable placeholder="请选择" style="width: 100%">
                <el-option
                  v-for="opt in expertRecommends"
                  :key="opt"
                  :label="resolveCodedLabel({ dictType: 'expert_recommend', value: opt })"
                  :value="opt"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="意见">
              <el-input v-model="ex.opinion" type="textarea" :rows="2" />
            </el-form-item>
            <el-button v-if="!formReadonly" link type="danger" @click="removeExpert(idx)">移除</el-button>
          </div>
        </template>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">{{ formReadonly ? '关闭' : '取消' }}</el-button>
        <el-button v-if="!formReadonly" type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </AppModal>

    <PurchasePlanPicker v-model="planPickerVisible" @confirm="onPlanPicked" />
    <EntityChangeHistoryDrawer
      v-model="changeLogVisible"
      entity-type="purchase_front_stage"
      :entity-id="changeLogId"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import { applyHistoryRecordMode } from '@/utils/recordMode'
import EntityChangeHistoryDrawer from '@/components/EntityChangeHistoryDrawer.vue'
import BizDocFilesPanel from '@/components/biz/BizDocFilesPanel.vue'
import FileUploadField from '@/components/form/FileUploadField.vue'
import PurchasePlanPicker from '@/components/purchase/PurchasePlanPicker.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { formatDisplayDateTime } from '@/utils/datetime'

const route = useRoute()
const stages = ['demand_research', 'engineer_review', 'argumentation', 'demand_submit', 'meeting'] as const
const demoLevels = ['routine', 'class_b', 'class_a'] as const
const expertRecommends = ['agree', 'disagree', 'conditional'] as const
type ExpertRow = {
  expert_name: string
  organization: string
  title: string
  recommend: string
  opinion: string
}
function stageLabel(s: string) {
  return resolveCodedLabel({ dictType: 'lifecycle_stage', value: s })
}
function emptyExpert(): ExpertRow {
  return { expert_name: '', organization: '', title: '', recommend: '', opinion: '' }
}

const loading = ref(false)
const saving = ref(false)
const keyword = ref('')
const stage = ref('')
const result = ref('')
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const pageSize = ref(50)
const total = ref(0)
const formVisible = ref(false)
const formReadonly = ref(false)
const planPickerVisible = ref(false)
const changeLogVisible = ref(false)
const changeLogId = ref('')

function openChangeLog(row: Record<string, unknown>) {
  if (!row?.id) return
  changeLogId.value = String(row.id)
  changeLogVisible.value = true
}
const form = reactive({
  id: '',
  stage_no: '',
  stage: 'demand_research',
  plan_id: '',
  plan_label: '',
  title: '',
  summary: '',
  estimated_amount: undefined as number | undefined,
  attachment_url: '',
  remark: '',
  chk_param_ok: undefined as number | undefined,
  chk_site_ok: undefined as number | undefined,
  chk_qualification_ok: undefined as number | undefined,
  utilization_check_note: '',
  tco_precheck_note: '',
  demo_level: '',
  expected_annual_volume: undefined as number | undefined,
  equip_original_value: undefined as number | undefined,
  annual_maint_cost: undefined as number | undefined,
  annual_consumable_cost: undefined as number | undefined,
  annual_energy_cost: undefined as number | undefined,
  annual_labor_cost: undefined as number | undefined,
  payback_years: undefined as number | undefined,
  complementarity_note: '',
  procurement_suggestion: '',
  experts: [] as ExpertRow[]
})

function numOr0(v: number | undefined) {
  return v == null || Number.isNaN(Number(v)) ? 0 : Number(v)
}
const annualOperatingCost = computed(
  () =>
    numOr0(form.annual_maint_cost) +
    numOr0(form.annual_consumable_cost) +
    numOr0(form.annual_energy_cost) +
    numOr0(form.annual_labor_cost)
)
const unitServiceCost = computed(() => {
  const vol = form.expected_annual_volume
  if (vol == null || vol <= 0) return null
  return annualOperatingCost.value / vol
})

function editable(row: Record<string, unknown>) {
  return row.result === 'draft' || row.result === 'in_progress'
}

function onPageSizeChange() {
  page.value = 1
  void load()
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/purchase/front-stage/page', {
      params: {
        page: page.value,
        size: pageSize.value,
        keyword: keyword.value || undefined,
        stage: stage.value || undefined,
        result: result.value || undefined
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

async function openForm(row?: Record<string, unknown>) {
  let detail = row
  if (row?.id) {
    try {
      const { data } = await http.get(`/purchase/front-stage/${row.id}`)
      detail = data.data ?? row
    } catch {
      detail = row
    }
  }
  formReadonly.value = !!(detail?.id && !editable(detail as Record<string, unknown>))
  form.id = detail?.id ? String(detail.id) : ''
  form.stage_no = detail?.stage_no ? String(detail.stage_no) : ''
  form.stage = detail?.stage ? String(detail.stage) : 'demand_research'
  form.plan_id = detail?.plan_id ? String(detail.plan_id) : ''
  form.plan_label = detail?.plan_code ? String(detail.plan_code) : ''
  form.title = detail?.title ? String(detail.title) : ''
  form.summary = detail?.summary ? String(detail.summary) : ''
  form.estimated_amount = detail?.estimated_amount != null && detail.estimated_amount !== ''
    ? Number(detail.estimated_amount)
    : undefined
  form.attachment_url = detail?.attachment_url ? String(detail.attachment_url) : ''
  form.remark = detail?.remark ? String(detail.remark) : ''
  form.chk_param_ok = detail?.chk_param_ok == null || detail.chk_param_ok === '' ? undefined : Number(detail.chk_param_ok)
  form.chk_site_ok = detail?.chk_site_ok == null || detail.chk_site_ok === '' ? undefined : Number(detail.chk_site_ok)
  form.chk_qualification_ok =
    detail?.chk_qualification_ok == null || detail.chk_qualification_ok === ''
      ? undefined
      : Number(detail.chk_qualification_ok)
  form.utilization_check_note = detail?.utilization_check_note ? String(detail.utilization_check_note) : ''
  form.tco_precheck_note = detail?.tco_precheck_note ? String(detail.tco_precheck_note) : ''
  form.demo_level = detail?.demo_level ? String(detail.demo_level) : ''
  form.expected_annual_volume =
    detail?.expected_annual_volume == null || detail.expected_annual_volume === ''
      ? undefined
      : Number(detail.expected_annual_volume)
  form.equip_original_value =
    detail?.equip_original_value == null || detail.equip_original_value === ''
      ? undefined
      : Number(detail.equip_original_value)
  form.annual_maint_cost =
    detail?.annual_maint_cost == null || detail.annual_maint_cost === '' ? undefined : Number(detail.annual_maint_cost)
  form.annual_consumable_cost =
    detail?.annual_consumable_cost == null || detail.annual_consumable_cost === ''
      ? undefined
      : Number(detail.annual_consumable_cost)
  form.annual_energy_cost =
    detail?.annual_energy_cost == null || detail.annual_energy_cost === ''
      ? undefined
      : Number(detail.annual_energy_cost)
  form.annual_labor_cost =
    detail?.annual_labor_cost == null || detail.annual_labor_cost === '' ? undefined : Number(detail.annual_labor_cost)
  form.payback_years =
    detail?.payback_years == null || detail.payback_years === '' ? undefined : Number(detail.payback_years)
  form.complementarity_note = detail?.complementarity_note ? String(detail.complementarity_note) : ''
  form.procurement_suggestion = detail?.procurement_suggestion ? String(detail.procurement_suggestion) : ''
  const experts = Array.isArray(detail?.experts) ? (detail!.experts as Record<string, unknown>[]) : []
  form.experts = experts.map((e) => ({
    expert_name: e.expert_name ? String(e.expert_name) : '',
    organization: e.organization ? String(e.organization) : '',
    title: e.title ? String(e.title) : '',
    recommend: e.recommend ? String(e.recommend) : '',
    opinion: e.opinion ? String(e.opinion) : ''
  }))
  formVisible.value = true
}

function addExpert() {
  form.experts.push(emptyExpert())
}

function removeExpert(idx: number) {
  form.experts.splice(idx, 1)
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
  if (form.stage === 'argumentation') {
    const blank = form.experts.some((e) => !e.expert_name.trim() && (e.organization || e.opinion || e.recommend))
    if (blank) {
      ElMessage.warning('专家意见须填写姓名，或清空该行')
      return
    }
  }
  saving.value = true
  try {
    const { data } = await http.post('/purchase/front-stage', applyHistoryRecordMode({
      id: form.id || undefined,
      stage: form.stage,
      plan_id: form.plan_id.trim(),
      title: form.title || undefined,
      summary: form.summary || undefined,
      estimated_amount: form.estimated_amount,
      attachment_url: form.attachment_url || undefined,
      remark: form.remark || undefined,
      chk_param_ok: form.chk_param_ok,
      chk_site_ok: form.chk_site_ok,
      chk_qualification_ok: form.chk_qualification_ok,
      utilization_check_note: form.utilization_check_note || undefined,
      tco_precheck_note: form.tco_precheck_note || undefined,
      demo_level: form.demo_level || undefined,
      expected_annual_volume: form.expected_annual_volume,
      equip_original_value: form.equip_original_value,
      annual_maint_cost: form.annual_maint_cost,
      annual_consumable_cost: form.annual_consumable_cost,
      annual_energy_cost: form.annual_energy_cost,
      annual_labor_cost: form.annual_labor_cost,
      annual_operating_cost: annualOperatingCost.value,
      unit_service_cost: unitServiceCost.value,
      payback_years: form.payback_years,
      complementarity_note: form.complementarity_note || undefined,
      procurement_suggestion: form.procurement_suggestion || undefined,
      experts:
        form.stage === 'argumentation'
          ? form.experts
              .filter((e) => e.expert_name.trim())
              .map((e) => ({
                expert_name: e.expert_name.trim(),
                organization: e.organization || undefined,
                title: e.title || undefined,
                recommend: e.recommend || undefined,
                opinion: e.opinion || undefined
              }))
          : undefined,
      client: 'web'
    }, route))
    const warnings: string[] = Array.isArray(data?.warnings)
      ? data.warnings
      : Array.isArray(data?.data?.warnings)
        ? data.data.warnings
        : []
    if (warnings.length) {
      await ElMessageBox.confirm(warnings.join('\n') + '\n\n已保存（仅预警）。', 'TCO 阈值提醒', {
        type: 'warning',
        confirmButtonText: '知道了',
        showCancelButton: false
      })
    } else {
      ElMessage.success('已保存')
    }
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
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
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
.expert-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}
.expert-toolbar .hint {
  margin: 0;
}
.expert-row {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  padding: 8px 12px 4px;
  margin-bottom: 10px;
}
</style>
