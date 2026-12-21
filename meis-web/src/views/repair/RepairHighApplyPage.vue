<template>
  <div class="high-apply-page">
    <div class="high-apply-page__toolbar">
      <el-input v-model="applyNo" clearable placeholder="申请单号" style="width: 160px" @keyup.enter="search" />
      <el-input v-model="deviceCode" clearable placeholder="设备编码" style="width: 140px" @keyup.enter="search" />
      <el-select v-model="status" clearable multiple collapse-tags placeholder="状态" style="width: 180px">
        <el-option label="草稿" value="draft" />
        <el-option label="已确认" value="confirmed" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="resetSearch">重置</el-button>
      <el-button type="primary" @click="openCreate">新增</el-button>
      <el-button :disabled="!current?.id" @click="exportWord">导出 Word</el-button>
      <el-button @click="openCostTrace">成本回溯</el-button>
    </div>
    <el-table
      v-loading="loading"
      :data="rows"
      border
      stripe
      highlight-current-row
      class="system-table"
      @current-change="(r: Row | null) => (current = r)"
    >
      <el-table-column type="selection" width="48" />
      <el-table-column type="index" label="序号" width="60" align="center" />
      <el-table-column prop="apply_no" label="申请单号" min-width="150" />
      <el-table-column prop="device_code" label="设备编码" min-width="120" />
      <el-table-column prop="device_name" label="设备名称" min-width="160" show-overflow-tooltip />
      <el-table-column prop="estimated_amount" label="预估费用" width="120" align="center" />
      <el-table-column label="采购方式" width="120">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'purchase_method', value: row.purchase_method }) }}
        </template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="100">
        <template #default="{ row }">{{ row.status === 'confirmed' ? '已确认' : '草稿' }}</template>
      </el-table-column>
      <el-table-column prop="plan_code" label="采购计划" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.plan_code || '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="500" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openExtras(row)">附件/齐套</el-button>
          <el-button link type="primary" @click="openView(row)">查看</el-button>
          <el-button
            v-if="row.status !== 'confirmed'"
            link
            type="primary"
            @click="openEdit(row)"
          >
            修改
          </el-button>
          <el-button
            v-if="row.status !== 'confirmed'"
            link
            type="success"
            @click="confirmRow(row)"
          >
            确认
          </el-button>
          <el-button
            v-if="row.status !== 'confirmed'"
            link
            type="danger"
            @click="removeRow(row)"
          >
            删除
          </el-button>
          <el-button
            v-if="row.status === 'confirmed'"
            link
            type="primary"
            @click="createPurchasePlan(row)"
          >
            {{ row.purchase_plan_id ? '打开采购计划' : '转采购计划' }}
          </el-button>
          <el-button
            v-if="row.status === 'confirmed' && row.device_id"
            link
            type="success"
            :loading="archivingId === String(row.id)"
            @click="archiveToDevice(row)"
          >
            归档到设备履历
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <div class="high-apply-page__pager">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        layout="total, prev, pager, next"
        :total="total"
        @current-change="load"
      />
    </div>

    <el-drawer v-model="formVisible" :title="formTitle" size="560px" destroy-on-close>
      <el-form label-width="110px" :disabled="formReadonly">
        <el-form-item label="设备" required>
          <RefSelect v-model="form.device_id" link-table="medical_device" placeholder="选择设备" />
        </el-form-item>
        <el-form-item label="关联工单">
          <el-input v-model="form.wo_no" placeholder="可选，工单号" />
        </el-form-item>
        <el-form-item label="预估费用">
          <el-input-number v-model="form.estimated_amount" :min="0" style="width: 100%" />
        </el-form-item>
        <el-form-item label="故障范围">
          <el-input v-model="form.fault_scope" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="维修目标">
          <el-input v-model="form.repair_goal" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="经济性评估">
          <el-select v-model="form.economy_assess" clearable style="width: 100%">
            <el-option label="继续维修" value="repair" />
            <el-option label="建议更新" value="replace" />
            <el-option label="待论证" value="pending" />
          </el-select>
        </el-form-item>
        <el-form-item label="采购方式">
          <el-select v-model="form.purchase_method" clearable style="width: 100%">
            <el-option label="院内自主" value="self" />
            <el-option label="询价/竞磋" value="inquiry" />
            <el-option label="公开招标" value="open_bid" />
            <el-option label="单一来源" value="sole_source" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.purchase_method === 'sole_source'" label="唯一性说明">
          <el-input v-model="form.sole_source_reason" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">关闭</el-button>
        <el-button v-if="!formReadonly" type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-drawer>

    <el-drawer v-model="extrasVisible" title="申请单附件 / 齐套 / 审核进程" size="560px" destroy-on-close>
      <template v-if="extrasRow?.id">
        <h4 class="extras-title">材料齐套检查</h4>
        <div v-loading="checkLoading" class="check-box">
          <el-alert
            v-if="materialCheck"
            :title="String(materialCheck.summary || '')"
            :type="materialCheck.complete ? 'success' : 'warning'"
            :closable="false"
            show-icon
            class="check-alert"
          />
          <el-table v-if="checkItems.length" :data="checkItems" size="small" border>
            <el-table-column prop="label" label="检查项" min-width="140" />
            <el-table-column label="结果" width="100">
              <template #default="{ row }">
                <el-tag
                  size="small"
                  :type="row.status === 'ok' ? 'success' : row.status === 'missing' ? 'danger' : 'info'"
                >
                  {{ row.status_label || row.status }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="hint" label="说明" min-width="120" show-overflow-tooltip />
          </el-table>
          <el-button size="small" class="check-refresh" @click="loadMaterialCheck(extrasRow)">刷新检查</el-button>
        </div>
        <h4 class="extras-title">附件</h4>
        <BizDocFilesPanel
          entity-type="repair_high_apply"
          :entity-id="String(extrasRow.id)"
          :biz-no="String(extrasRow.apply_no || '')"
          :readonly="extrasRow.status === 'confirmed'"
        />
        <h4 class="extras-title">手工审核进程</h4>
        <BizManualAuditPanel
          entity-type="repair_high_apply"
          :entity-id="String(extrasRow.id)"
          :biz-no="String(extrasRow.apply_no || '')"
          :readonly="extrasRow.status === 'confirmed'"
        />
      </template>
    </el-drawer>

    <el-dialog v-model="costVisible" title="高额维修成本回溯" width="960px" destroy-on-close>
      <div class="cost-toolbar">
        <el-input
          v-model="costKeyword"
          clearable
          placeholder="单号/设备/计划号"
          style="width: 240px"
          @keyup.enter="loadCostTrace"
        />
        <el-button type="primary" @click="loadCostTrace">查询</el-button>
      </div>
      <el-table v-loading="costLoading" :data="costRows" border stripe size="small" max-height="480">
        <el-table-column prop="apply_no" label="申请单号" width="140" />
        <el-table-column prop="device_code" label="设备编码" width="110" />
        <el-table-column prop="device_name" label="设备名称" min-width="120" show-overflow-tooltip />
        <el-table-column prop="estimated_amount" label="预估金额" width="100" />
        <el-table-column prop="plan_budget" label="计划预算" width="100" />
        <el-table-column prop="contract_amount" label="合同金额" width="100" />
        <el-table-column prop="paid_amount" label="已付金额" width="100" />
        <el-table-column prop="amount_gap" label="差额(预估-已付)" width="120" />
        <el-table-column prop="plan_code" label="采购计划" width="130" show-overflow-tooltip />
      </el-table>
      <div class="high-apply-page__pager">
        <el-pagination
          v-model:current-page="costPage"
          v-model:page-size="costSize"
          layout="total, prev, pager, next"
          :total="costTotal"
          @current-change="loadCostTrace"
        />
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import RefSelect from '@/components/form/RefSelect.vue'
import BizDocFilesPanel from '@/components/biz/BizDocFilesPanel.vue'
import BizManualAuditPanel from '@/components/biz/BizManualAuditPanel.vue'
import { downloadApiFile } from '@/utils/fileDownload'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const router = useRouter()

type Row = Record<string, unknown>

const loading = ref(false)
const saving = ref(false)
const rows = ref<Row[]>([])
const current = ref<Row | null>(null)
const applyNo = ref('')
const deviceCode = ref('')
const status = ref<string[]>([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const formVisible = ref(false)
const formReadonly = ref(false)
const formTitle = ref('新增高额维修申请')
const extrasVisible = ref(false)
const extrasRow = ref<Row | null>(null)
const archivingId = ref('')
const checkLoading = ref(false)
const materialCheck = ref<Row | null>(null)
const checkItems = ref<Row[]>([])
const costVisible = ref(false)
const costLoading = ref(false)
const costRows = ref<Row[]>([])
const costKeyword = ref('')
const costPage = ref(1)
const costSize = ref(20)
const costTotal = ref(0)

async function openExtras(row: Row) {
  current.value = row
  extrasRow.value = row
  extrasVisible.value = true
  await loadMaterialCheck(row)
}

async function loadMaterialCheck(row: Row | null) {
  if (!row?.id) {
    materialCheck.value = null
    checkItems.value = []
    return
  }
  checkLoading.value = true
  try {
    const { data } = await http.get(`/repair/high-apply/${row.id}/material-check`)
    materialCheck.value = data.data ?? null
    checkItems.value = (data.data?.items as Row[]) ?? []
  } catch {
    materialCheck.value = null
    checkItems.value = []
  } finally {
    checkLoading.value = false
  }
}

async function openCostTrace() {
  costVisible.value = true
  costPage.value = 1
  await loadCostTrace()
}

async function loadCostTrace() {
  costLoading.value = true
  try {
    const { data } = await http.get('/repair/high-apply/cost-trace', {
      params: {
        page: costPage.value,
        size: costSize.value,
        keyword: costKeyword.value || undefined
      }
    })
    costRows.value = data.data?.records ?? []
    costTotal.value = Number(data.data?.total ?? 0)
  } catch {
    costRows.value = []
    costTotal.value = 0
    ElMessage.error('加载成本回溯失败')
  } finally {
    costLoading.value = false
  }
}

const form = reactive({
  id: '',
  device_id: '',
  wo_no: '',
  estimated_amount: undefined as number | undefined,
  fault_scope: '',
  repair_goal: '',
  economy_assess: '',
  purchase_method: '',
  sole_source_reason: '',
  remark: ''
})

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/repair/high-apply/page', {
      params: {
        page: page.value,
        size: size.value,
        apply_no: applyNo.value || undefined,
        device_code: deviceCode.value || undefined,
        status: status.value.length ? status.value.join(',') : undefined
      }
    })
    if (data.code === 0) {
      rows.value = data.data?.records || data.data?.list || []
      total.value = Number(data.data?.total || 0)
    }
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  void load()
}

function resetSearch() {
  applyNo.value = ''
  deviceCode.value = ''
  status.value = []
  page.value = 1
  void load()
}

function resetForm() {
  form.id = ''
  form.device_id = ''
  form.wo_no = ''
  form.estimated_amount = undefined
  form.fault_scope = ''
  form.repair_goal = ''
  form.economy_assess = ''
  form.purchase_method = ''
  form.sole_source_reason = ''
  form.remark = ''
}

function openCreate() {
  resetForm()
  formReadonly.value = false
  formTitle.value = '新增高额维修申请'
  formVisible.value = true
}

function fillForm(row: Row) {
  form.id = String(row.id || '')
  form.device_id = row.device_id ? String(row.device_id) : ''
  form.wo_no = String(row.wo_no || '')
  form.estimated_amount = row.estimated_amount != null ? Number(row.estimated_amount) : undefined
  form.fault_scope = String(row.fault_scope || '')
  form.repair_goal = String(row.repair_goal || '')
  form.economy_assess = String(row.economy_assess || '')
  form.purchase_method = String(row.purchase_method || '')
  form.sole_source_reason = String(row.sole_source_reason || '')
  form.remark = String(row.remark || '')
}

function openEdit(row: Row) {
  current.value = row
  fillForm(row)
  formReadonly.value = false
  formTitle.value = '编辑高额维修申请'
  formVisible.value = true
}

function openView(row: Row) {
  current.value = row
  fillForm(row)
  formReadonly.value = true
  formTitle.value = '查看高额维修申请'
  formVisible.value = true
}

async function removeRow(row: Row) {
  try {
    await ElMessageBox.confirm('确认删除该草稿申请？', '删除', { type: 'warning' })
  } catch {
    return
  }
  try {
    await http.delete(`/repair/high-apply/${row.id}`, { data: { client: 'web' } })
    ElMessage.success('已删除')
    if (current.value?.id === row.id) current.value = null
    await load()
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '删除失败')
  }
}

async function save() {
  if (!form.device_id) {
    ElMessage.warning('请选择设备')
    return
  }
  saving.value = true
  try {
    const body = { ...form }
    if (form.id) {
      const { data } = await http.put(`/repair/high-apply/${form.id}`, body)
      if (data.code !== 0) throw new Error(data.message || '保存失败')
    } else {
      const { data } = await http.post('/repair/high-apply', body)
      if (data.code !== 0) throw new Error(data.message || '保存失败')
    }
    ElMessage.success('已保存')
    formVisible.value = false
    await load()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败')
  } finally {
    saving.value = false
  }
}

async function confirmRow(row: Row) {
  await ElMessageBox.confirm('确认后申请单不可再改删，是否继续？', '确认申请单', { type: 'warning' })
  const { data } = await http.post(`/repair/high-apply/${row.id}/confirm`, {})
  if (data.code === 0) {
    ElMessage.success('已确认')
    await load()
  } else {
    ElMessage.error(data.message || '确认失败')
  }
}

async function exportWord() {
  if (!current.value?.id) {
    ElMessage.warning('请先选中一条申请单')
    return
  }
  try {
    await downloadApiFile(
      `/repair/high-apply/${current.value.id}/export-word`,
      `维修申请_${current.value.apply_no || current.value.id}.docx`
    )
    ElMessage.success('已导出 Word')
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '导出失败')
  }
}

async function createPurchasePlan(row: Row) {
  if (row.purchase_plan_id) {
    ElMessage.info(`已关联采购计划 ${row.plan_code || row.purchase_plan_id}`)
    await router.push('/purchase/apply')
    return
  }
  await ElMessageBox.confirm('将生成采购计划草稿并关联采购过程，是否继续？', '转采购计划', {
    type: 'warning'
  })
  const { data } = await http.post(`/purchase/plan/from-repair-high/${row.id}`, {})
  if (data.code !== 0) {
    ElMessage.error(data.message || '创建失败')
    return
  }
  const planCode = data.data?.plan_code
  const archived = data.data?.archive?.created
  ElMessage.success(
    data.data?.already_linked
      ? `已关联采购计划 ${planCode || ''}`
      : `已生成采购计划 ${planCode || ''}` + (archived != null ? `；履历归档 ${archived} 个文件` : '')
  )
  await load()
  await router.push('/purchase/apply')
}

async function archiveToDevice(row: Row) {
  if (!row?.id || !row.device_id) {
    ElMessage.warning('申请单未关联设备')
    return
  }
  archivingId.value = String(row.id)
  try {
    const { data } = await http.post(`/repair/high-apply/${row.id}/archive-to-device`, { client: 'web' })
    if (data.code !== 0) {
      ElMessage.error(data.message || '归档失败')
      return
    }
    const created = data.data?.created ?? 0
    const skipped = data.data?.skipped ?? 0
    ElMessage.success(`已归档 ${created} 个文件（跳过 ${skipped}）`)
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '归档失败')
  } finally {
    archivingId.value = ''
  }
}

onMounted(load)
</script>

<style scoped>
.high-apply-page__toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}
.high-apply-page__pager {
  margin-top: 12px;
  display: flex;
  justify-content: flex-end;
}
.extras-title {
  margin: 12px 0 8px;
  font-size: 14px;
}
.check-box {
  margin-bottom: 8px;
}
.check-alert {
  margin-bottom: 8px;
}
.check-refresh {
  margin-top: 8px;
}
.cost-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}
</style>
