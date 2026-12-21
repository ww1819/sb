<template>
  <div class="ortho-page">
    <el-card shadow="never" class="toolbar">
      <el-form inline @submit.prevent="load">
        <el-form-item label="关键词">
          <el-input v-model="keyword" clearable placeholder="单号/标题/科室" style="width: 200px" />
        </el-form-item>
        <el-form-item label="锁定">
          <el-select v-model="lockStatus" clearable placeholder="全部" style="width: 120px">
            <el-option
              v-for="s in lockStatuses"
              :key="s"
              :label="resolveCodedLabel({ dictType: 'package_lock_status', value: s })"
              :value="s"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="自查">
          <el-select v-model="selfCheck" clearable placeholder="全部" style="width: 130px">
            <el-option
              v-for="s in selfChecks"
              :key="s"
              :label="resolveCodedLabel({ dictType: 'self_check_status', value: s })"
              :value="s"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="load">查询</el-button>
          <el-button type="success" @click="openCreate">新增组包</el-button>
        </el-form-item>
      </el-form>
      <p class="hint">组包单独办理；明细须来自已确认的申请。锁定后方可建标包。办内自查可选。</p>
    </el-card>

    <el-table v-loading="loading" :data="rows" size="small" stripe>
      <el-table-column prop="package_no" label="组包单号" min-width="140" />
      <el-table-column prop="chain_no" label="采购过程编号" min-width="130" show-overflow-tooltip />
      <el-table-column prop="title" label="标题" min-width="140" show-overflow-tooltip />
      <el-table-column prop="item_count" label="明细数" width="80" />
      <el-table-column label="自查" width="100">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'self_check_status', value: row.self_check_status }) }}
        </template>
      </el-table-column>
      <el-table-column label="锁定" width="90">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'package_lock_status', value: row.package_lock_status }) }}
        </template>
      </el-table-column>
      <el-table-column label="挂起" width="80">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'suspend_status', value: row.suspend_status }) }}
        </template>
      </el-table-column>
      <el-table-column prop="dept_name" label="科室" min-width="100" />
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
      <el-table-column label="操作" width="280" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openView(row)">查看</el-button>
          <el-button link type="primary" @click="openHistory(row)">历程</el-button>
          <el-button
            v-if="row.package_lock_status !== 'locked' && row.suspend_status !== 'suspended' && row.void_status !== 'voided'"
            link
            type="primary"
            @click="openEdit(row)"
          >修改</el-button>
          <el-dropdown trigger="click">
            <el-button link type="primary">更多</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-if="row.self_check_status === 'draft' || row.self_check_status === 'returned'"
                  @click="actSelf(row, 'submit')"
                >提交自查</el-dropdown-item>
                <el-dropdown-item
                  v-if="row.self_check_status === 'submitted'"
                  @click="actSelf(row, 'pass')"
                >自查通过</el-dropdown-item>
                <el-dropdown-item
                  v-if="row.self_check_status === 'submitted'"
                  @click="actSelf(row, 'return')"
                >自查退回</el-dropdown-item>
                <el-dropdown-item
                  v-if="row.package_lock_status !== 'locked'"
                  @click="actLock(row)"
                >组包锁定</el-dropdown-item>
                <el-dropdown-item
                  v-if="row.suspend_status !== 'suspended'"
                  @click="actSuspend(row, false)"
                >挂起</el-dropdown-item>
                <el-dropdown-item
                  v-if="row.suspend_status === 'suspended'"
                  @click="actSuspend(row, true)"
                >恢复</el-dropdown-item>
                <el-dropdown-item
                  v-if="row.void_status !== 'voided'"
                  divided
                  @click="actVoid(row)"
                >作废</el-dropdown-item>
                <el-dropdown-item
                  v-if="row.package_lock_status !== 'locked' && row.void_status !== 'voided'"
                  @click="actDelete(row)"
                >删除</el-dropdown-item>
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

    <AppModal v-model="formVisible" :title="formId ? '修改组包' : '新增组包'" size="lg">
      <el-form label-width="88px">
        <el-form-item label="标题">
          <el-input v-model="form.title" placeholder="可选" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="明细">
          <el-button size="small" @click="openPick">选择已确认申请明细</el-button>
          <el-table :data="form.items" size="small" style="margin-top: 8px" max-height="280">
            <el-table-column prop="plan_code" label="申请单号" min-width="120" />
            <el-table-column prop="device_name" label="设备" min-width="120" />
            <el-table-column label="本组数量" width="110">
              <template #default="{ row }">
                <el-input-number
                  v-model="row.quantity"
                  :min="0.0001"
                  :max="Number(row.available_qty ?? row.source_qty ?? row.quantity ?? 999999)"
                  :step="1"
                  :controls="false"
                  size="small"
                  style="width: 90px"
                />
              </template>
            </el-table-column>
            <el-table-column label="剩余可引" width="80">
              <template #default="{ row }">{{ row.available_qty ?? '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="70">
              <template #default="{ $index }">
                <el-button link type="danger" @click="removeItem($index)">移除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveForm">保存</el-button>
      </template>
    </AppModal>

    <AppModal v-model="viewVisible" title="组包详情" size="lg">
      <el-descriptions v-if="viewRow" :column="2" border size="small">
        <el-descriptions-item label="单号">{{ viewRow.package_no }}</el-descriptions-item>
        <el-descriptions-item label="采购过程编号">{{ viewRow.chain_no || '-' }}</el-descriptions-item>
        <el-descriptions-item label="锁定">
          {{ resolveCodedLabel({ dictType: 'package_lock_status', value: viewRow.package_lock_status }) }}
        </el-descriptions-item>
        <el-descriptions-item label="自查">
          {{ resolveCodedLabel({ dictType: 'self_check_status', value: viewRow.self_check_status }) }}
        </el-descriptions-item>
        <el-descriptions-item label="挂起">
          {{ resolveCodedLabel({ dictType: 'suspend_status', value: viewRow.suspend_status }) }}
        </el-descriptions-item>
        <el-descriptions-item label="标题" :span="2">{{ viewRow.title || '-' }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ viewRow.remark || '-' }}</el-descriptions-item>
      </el-descriptions>
      <el-table :data="viewItems" size="small" style="margin-top: 12px">
        <el-table-column prop="plan_code" label="申请单号" min-width="120" />
        <el-table-column prop="device_name" label="设备" min-width="140" />
        <el-table-column prop="specification" label="规格" min-width="120" show-overflow-tooltip />
        <el-table-column prop="quantity" label="数量" width="70" />
      </el-table>
      <template #footer>
        <el-button @click="viewVisible = false">关闭</el-button>
      </template>
    </AppModal>

    <AppModal v-model="pickVisible" title="选择已确认申请明细" size="lg">
      <el-form inline @submit.prevent="loadCandidates">
        <el-form-item>
          <el-input v-model="pickKeyword" clearable placeholder="申请单号/设备" style="width: 220px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="loadCandidates">查询</el-button>
        </el-form-item>
      </el-form>
      <el-table
        :data="candidates"
        size="small"
        @selection-change="(rows: Record<string, unknown>[]) => (picked = rows)"
      >
        <el-table-column type="selection" width="42" />
        <el-table-column prop="plan_code" label="申请单号" min-width="120" />
        <el-table-column prop="device_name" label="设备" min-width="140" />
        <el-table-column prop="quantity" label="申请数量" width="80" />
        <el-table-column prop="occupied_qty" label="已占用" width="70" />
        <el-table-column prop="available_qty" label="剩余" width="70" />
        <el-table-column prop="dept_name" label="科室" min-width="100" />
      </el-table>
      <template #footer>
        <el-button @click="pickVisible = false">取消</el-button>
        <el-button type="primary" @click="confirmPick">加入</el-button>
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
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { openPurchaseHistory } from '@/utils/purchaseHistory'
import { applyHistoryRecordMode } from '@/utils/recordMode'
import { formatDisplayDateTime } from '@/utils/datetime'
import { usePermission } from '@/composables/usePermission'

const route = useRoute()

const { hasButton } = usePermission()

function openHistory(row: Record<string, unknown>) {
  void openPurchaseHistory('purchase_package', row.id ? String(row.id) : null)
}

const lockStatuses = ['unlocked', 'locked'] as const
const selfChecks = ['draft', 'submitted', 'passed', 'returned'] as const

const loading = ref(false)
const saving = ref(false)
const keyword = ref('')
const lockStatus = ref('')
const selfCheck = ref('')
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const pageSize = ref(50)
const total = ref(0)

const formVisible = ref(false)
const formId = ref('')
const form = reactive<{ title: string; remark: string; items: Record<string, unknown>[] }>({
  title: '',
  remark: '',
  items: []
})

const viewVisible = ref(false)
const viewRow = ref<Record<string, unknown> | null>(null)
const viewItems = ref<Record<string, unknown>[]>([])

const pickVisible = ref(false)
const pickKeyword = ref('')
const candidates = ref<Record<string, unknown>[]>([])
const picked = ref<Record<string, unknown>[]>([])

function onPageSizeChange() {
  page.value = 1
  void load()
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/purchase/package/page', {
      params: {
        page: page.value,
        size: pageSize.value,
        keyword: keyword.value || undefined,
        packageLockStatus: lockStatus.value || undefined,
        selfCheckStatus: selfCheck.value || undefined
      }
    })
    rows.value = data.data?.records ?? []
    total.value = Number(data.data?.total ?? 0)
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  formId.value = ''
  form.title = ''
  form.remark = ''
  form.items = []
  formVisible.value = true
}

async function openEdit(row: Record<string, unknown>) {
  const { data } = await http.get(`/purchase/package/${row.id}`)
  const d = data.data || {}
  formId.value = String(d.id)
  form.title = String(d.title || '')
  form.remark = String(d.remark || '')
  form.items = Array.isArray(d.items) ? d.items : []
  formVisible.value = true
}

async function openView(row: Record<string, unknown>) {
  const { data } = await http.get(`/purchase/package/${row.id}`)
  viewRow.value = data.data || row
  viewItems.value = Array.isArray(data.data?.items) ? data.data.items : []
  viewVisible.value = true
}

function openPick() {
  pickVisible.value = true
  void loadCandidates()
}

async function loadCandidates() {
  const { data } = await http.get('/purchase/package/candidate-items', {
    params: {
      page: 1,
      size: 50,
      keyword: pickKeyword.value || undefined,
      excludePackageId: formId.value || undefined
    }
  })
  candidates.value = data.data?.records ?? []
}

async function removeItem(index: number) {
  try {
    await ElMessageBox.confirm('确认删除该明细？', '删除明细', { type: 'warning' })
  } catch {
    return
  }
  form.items.splice(index, 1)
}

function confirmPick() {
  const exist = new Set(form.items.map((i) => String(i.plan_item_id)))
  let skipped = 0
  for (const r of picked.value) {
    const id = String(r.plan_item_id)
    if (exist.has(id)) continue
    const available = Number(r.available_qty ?? r.quantity ?? 0)
    if (available <= 0) {
      skipped++
      continue
    }
    form.items.push({
      ...r,
      source_qty: r.quantity ?? r.source_qty,
      quantity: available
    })
    exist.add(id)
  }
  if (skipped) ElMessage.warning(`已跳过 ${skipped} 条剩余为 0 的明细`)
  pickVisible.value = false
}

async function saveForm() {
  if (!form.items.length) {
    ElMessage.warning('请至少选择一条明细')
    return
  }
  saving.value = true
  try {
    const { data } = await http.post('/purchase/package', applyHistoryRecordMode({
      id: formId.value || undefined,
      title: form.title || undefined,
      remark: form.remark || undefined,
      items: form.items.map((i) => ({
        plan_item_id: i.plan_item_id,
        plan_id: i.plan_id,
        quantity: i.quantity,
        remark: i.remark
      })),
      client: 'web'
    }, route))
    const warnings = data.data?.link_warnings as string[] | undefined
    if (warnings?.length) {
      ElMessage.warning(warnings[0])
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

async function actVoid(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认作废该组包？作废后保留追溯，不可软删。', '作废', { type: 'warning' })
    await http.post(`/purchase/package/${row.id}/void`, { client: 'web' })
    ElMessage.success('已作废')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '作废失败')
  }
}

async function actSelf(row: Record<string, unknown>, action: string) {
  try {
    await ElMessageBox.confirm('确认执行办内自查操作？', '组包自查')
    await http.post(`/purchase/package/${row.id}/self-check/${action}`, { client: 'web' })
    ElMessage.success('已更新')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '操作失败')
  }
}

async function actLock(row: Record<string, unknown>) {
  if (!hasButton('pur_package_lock')) {
    ElMessage.warning('无组包锁定权限')
    return
  }
  try {
    await ElMessageBox.confirm('锁定后不可再改明细，确认锁定？', '组包锁定', { type: 'warning' })
    await http.post(`/purchase/package/${row.id}/lock`, { client: 'web' })
    ElMessage.success('已锁定')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '操作失败')
  }
}

async function actSuspend(row: Record<string, unknown>, resume: boolean) {
  try {
    await http.post(`/purchase/package/${row.id}/${resume ? 'resume' : 'suspend'}`, { client: 'web' })
    ElMessage.success(resume ? '已恢复' : '已挂起')
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '操作失败')
  }
}

async function actDelete(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认删除该组包？', '删除', { type: 'warning' })
    await http.delete(`/purchase/package/${row.id}`, { data: { client: 'web' } })
    ElMessage.success('已删除')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '删除失败')
  }
}

onMounted(() => {
  void load()
})
</script>

<style scoped>
.ortho-page { display: flex; flex-direction: column; gap: 10px; height: 100%; }
.toolbar :deep(.el-card__body) { padding: 10px 12px 4px; }
.hint { margin: 0 0 8px; color: var(--el-text-color-secondary); font-size: 12px; }
.pager { display: flex; justify-content: flex-end; padding: 8px 0; }
</style>
