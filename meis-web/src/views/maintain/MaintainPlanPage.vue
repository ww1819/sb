<template>
  <WorkflowCrudPage
    ref="pageRef"
    :config="config"
    save-url="/maintain/plan"
    hide-operation-column
    :can-edit="isDraft"
    :can-delete="isDraft"
  >
    <template #list-toolbar-extra>
      <el-button @click="loadDue">到期提醒</el-button>
    </template>
    <template #extra-columns>
      <el-table-column
        label="操作"
        width="300"
        fixed="right"
        align="center"
        header-align="center"
        class-name="col-operations"
      >
        <template #default="{ row }">
          <div class="table-actions">
            <el-button link type="primary" @click="pageRef?.openView(row)">查看</el-button>
            <el-button
              v-if="row.approval_status === 'draft'"
              link
              type="primary"
              @click="approveRow(row)"
            >
              通过
            </el-button>
            <el-button
              v-if="row.approval_status === 'draft'"
              link
              @click="rejectRow(row)"
            >
              驳回
            </el-button>
            <el-button link type="primary" @click="openItems(row)">明细</el-button>
            <el-button
              v-if="isApproved(row)"
              link
              type="success"
              @click="genExecRow(row)"
            >
              生成
            </el-button>
            <el-button
              v-if="isApproved(row)"
              link
              type="warning"
              @click="openBackfill(row)"
            >
              补录
            </el-button>
            <el-button
              v-if="isDraft(row)"
              link
              type="primary"
              @click="pageRef?.openDetail(row)"
            >
              修改
            </el-button>
            <el-button
              v-if="isDraft(row)"
              link
              type="danger"
              @click="pageRef?.remove(row)"
            >
              删除
            </el-button>
          </div>
        </template>
      </el-table-column>
    </template>
    <template #toolbar-extra="{ form, reload, editorMode }">
      <template v-if="editorMode !== 'view'">
        <el-button v-if="form?.id && form.approval_status === 'draft'" type="primary" @click="approve(form, reload)">审核通过</el-button>
        <el-button v-if="form?.id && form.approval_status === 'draft'" @click="reject(form, reload)">驳回</el-button>
        <el-button v-if="form?.id && form.approval_status === 'approved'" type="success" @click="genExec(form, reload)">生成执行单（到期明细）</el-button>
        <el-button v-if="form?.id && form.approval_status === 'approved'" type="warning" @click="openBackfill(form, reload)">执行补录</el-button>
        <el-button v-if="form?.id" @click="activate(form, reload)">激活计划</el-button>
      </template>
    </template>
    <template #drawer-extra="{ form, editorMode, reload }">
      <MasterDetailForm
        :items="ensureItems(form)"
        detail-title=""
        :show-add-button="false"
        :show-row-index="true"
        :show-row-selection="form?.approval_status === 'approved' && editorMode !== 'view'"
        :show-operations="false"
        :allow-delete="editorMode !== 'view'"
        @selection-change="onItemSelection"
      >
        <template #detail-columns>
          <DeviceLedgerTableColumns code-label="资产编码" name-label="资产名称" />
          <el-table-column label="上次完成" width="140">
            <template #default="{ row }">
              <el-date-picker
                v-model="row.last_done_date"
                type="date"
                value-format="YYYY-MM-DD"
                size="small"
                style="width: 100%"
                :disabled="editorMode === 'view'"
                @change="() => onLastDoneChange(form, row)"
              />
            </template>
          </el-table-column>
          <el-table-column label="下次到期" width="140">
            <template #default="{ row }">
              <el-date-picker
                v-model="row.next_due_date"
                type="date"
                value-format="YYYY-MM-DD"
                size="small"
                style="width: 100%"
                :disabled="editorMode === 'view'"
              />
            </template>
          </el-table-column>
          <el-table-column
            v-if="form?.approval_status === 'approved' && editorMode !== 'view'"
            label="生成"
            width="70"
            align="center"
          >
            <template #default="{ row }">
              <el-button link type="success" @click="genOneItem(form, row, reload)">生成</el-button>
            </template>
          </el-table-column>
          <el-table-column
            v-if="form?.approval_status === 'approved' && editorMode !== 'view'"
            label="补录"
            width="70"
            align="center"
          >
            <template #default="{ row }">
              <el-button link type="warning" @click="backfillOneItem(form, row, reload)">补录</el-button>
            </template>
          </el-table-column>
        </template>
        <template v-if="editorMode !== 'view'" #row-actions="{ index }">
          <el-button link type="danger" @click="removeItem(form, index)">删除</el-button>
        </template>
      </MasterDetailForm>
      <div
        v-if="(form?.id && form.approval_status === 'approved') || dueList.length"
        class="plan-extra-panels"
      >
        <div
          v-if="form?.approval_status === 'approved' && editorMode !== 'view'"
          class="items-toolbar"
        >
          <el-button type="success" size="small" @click="genSelected(form, reload)">生成执行（勾选）</el-button>
          <el-button type="warning" size="small" @click="backfillSelected(form, reload)">执行补录（勾选）</el-button>
        </div>
        <OpsPlanIncludePanel
          v-if="form?.id && form.approval_status === 'approved'"
          module="maintain"
          :plan-id="String(form.id)"
          :can-confirm="editorMode !== 'view'"
          :can-initiate="editorMode !== 'view'"
          @reloaded="reload?.()"
        />
        <el-alert
          v-if="dueList.length"
          :title="`近7天到期 ${dueList.length} 项`"
          type="warning"
          show-icon
          class="due-alert"
        />
      </div>
    </template>
    <template #footer-before="{ form, editorMode }">
      <!-- items 模式下头表只读，但仍应可加明细（对齐 PmPlanPage）；审批中不可改 -->
      <el-button
        v-if="form && editorMode !== 'view' && form.approval_status !== 'pending'"
        type="primary"
        plain
        :icon="Plus"
        @click="addDevice(form)"
      >
        添加设备
      </el-button>
    </template>
  </WorkflowCrudPage>

  <AssetDevicePicker v-model="pickerVisible" @confirm="pickDevice" />

  <OpsPlanBackfillDialog ref="backfillRef" />
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import WorkflowCrudPage from '@/components/WorkflowCrudPage.vue'
import MasterDetailForm from '@/components/MasterDetailForm.vue'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'
import DeviceLedgerTableColumns from '@/components/table/DeviceLedgerTableColumns.vue'
import OpsPlanBackfillDialog from '@/views/ops/OpsPlanBackfillDialog.vue'
import OpsPlanIncludePanel from '@/components/ops/OpsPlanIncludePanel.vue'
import { calcItemNextDueDate } from '@/utils/cycleDays'
import { deviceLedgerSnapshot } from '@/utils/deviceLedgerSnapshot'
import { getPageConfig } from '@/config/pageRegistry'

const auth = useAuthStore()
const pageRef = ref<InstanceType<typeof WorkflowCrudPage> | null>(null)
const backfillRef = ref<InstanceType<typeof OpsPlanBackfillDialog> | null>(null)
const selectedItems = ref<Record<string, unknown>[]>([])
const config = {
  ...getPageConfig('/maintain/plan')!,
  loadFormDetail: true
}
const dueList = ref<Record<string, unknown>[]>([])
const pickerVisible = ref(false)
const activeForm = ref<Record<string, unknown> | null>(null)

function isDraft(row: Record<string, unknown>) {
  return row.approval_status !== 'approved'
}

function isApproved(row: Record<string, unknown>) {
  return row.approval_status === 'approved'
}

function openItems(row: Record<string, unknown>) {
  selectedItems.value = []
  pageRef.value?.openItemsOnly(row)
}

function onItemSelection(rows: Record<string, unknown>[]) {
  selectedItems.value = rows
}

async function approveRow(row: Record<string, unknown>) {
  await approve(row, () => pageRef.value?.load())
}

async function rejectRow(row: Record<string, unknown>) {
  await reject(row, () => pageRef.value?.load())
}

async function genExecRow(row: Record<string, unknown>) {
  await genExec(row, () => pageRef.value?.load())
}

function openBackfill(form: Record<string, unknown>, reload?: () => void) {
  if (!form.id) return
  backfillRef.value?.open({
    module: 'maintain',
    planId: String(form.id),
    plan: form,
    onDone: () => {
      reload?.()
      pageRef.value?.load()
    }
  })
}

async function approve(form: Record<string, unknown>, reload?: () => void) {
  await http.post(`/maintain/plan/${form.id}/approve`, { action: 'approve', approved_by: auth.user?.userId })
  ElMessage.success('审核通过')
  reload?.()
}

async function reject(form: Record<string, unknown>, reload?: () => void) {
  await http.post(`/maintain/plan/${form.id}/approve`, { action: 'reject', approved_by: auth.user?.userId })
  ElMessage.success('已驳回')
  reload?.()
}

async function genExec(form: Record<string, unknown>, reload?: () => void, planItemIds?: string[]) {
  const body: Record<string, unknown> = { created_by: auth.user?.userId, client: 'web' }
  if (planItemIds?.length) body.plan_item_ids = planItemIds
  const { data } = await http.post(`/maintain/plan/${form.id}/generate-execution`, body)
  const no = data.data?.execution_no
  ElMessage.success(no ? `已生成执行单 ${no}` : '已生成保养执行单')
  reload?.()
}

async function genSelected(form: Record<string, unknown>, reload?: () => void) {
  const ids = selectedItems.value.map((r) => String(r.id)).filter(Boolean)
  if (!ids.length) {
    ElMessage.warning('请先勾选明细')
    return
  }
  await genExec(form, reload, ids)
}

async function genOneItem(form: Record<string, unknown>, row: Record<string, unknown>, reload?: () => void) {
  if (!row.id) {
    ElMessage.warning('请先保存明细后再生成')
    return
  }
  await genExec(form, reload, [String(row.id)])
}

function backfillSelected(form: Record<string, unknown>, reload?: () => void) {
  const ids = selectedItems.value.map((r) => String(r.id)).filter(Boolean)
  if (!ids.length) {
    ElMessage.warning('请先勾选明细')
    return
  }
  backfillRef.value?.open({
    module: 'maintain',
    planId: String(form.id),
    plan: form,
    planItemIds: ids,
    onDone: () => reload?.()
  })
}

function backfillOneItem(form: Record<string, unknown>, row: Record<string, unknown>, reload?: () => void) {
  if (!row.id) {
    ElMessage.warning('请先保存明细后再补录')
    return
  }
  backfillRef.value?.open({
    module: 'maintain',
    planId: String(form.id),
    plan: form,
    planItemIds: [String(row.id)],
    onDone: () => reload?.()
  })
}

async function activate(form: Record<string, unknown>, reload?: () => void) {
  await http.post(`/maintain/plan/${form.id}/activate`)
  reload?.()
}

async function loadDue() {
  const { data } = await http.get('/maintain/plan/due')
  dueList.value = data.data ?? []
}

function ensureItems(form: Record<string, unknown>) {
  if (!Array.isArray(form.items)) form.items = []
  return form.items as Record<string, unknown>[]
}

function onLastDoneChange(form: Record<string, unknown>, row: Record<string, unknown>) {
  row.next_due_date = calcItemNextDueDate(form, row.last_done_date)
}

function addDevice(form: Record<string, unknown>) {
  activeForm.value = form
  ensureItems(form)
  pickerVisible.value = true
}

function pickDevice(row: Record<string, unknown>) {
  if (!activeForm.value) return
  const items = ensureItems(activeForm.value)
  if (items.some((i) => String(i.device_id) === String(row.id))) {
    ElMessage.warning('设备已在明细中')
    return
  }
  items.push({
    ...deviceLedgerSnapshot(row),
    last_done_date: null,
    next_due_date: calcItemNextDueDate(activeForm.value, null),
    item_status: 'active'
  })
}

function removeItem(form: Record<string, unknown>, index: number) {
  ensureItems(form).splice(index, 1)
}
</script>

<style scoped>
.items-toolbar {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 8px;
}
.due-alert {
  margin-top: 8px;
}
</style>
