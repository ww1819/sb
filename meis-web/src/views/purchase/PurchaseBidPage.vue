<template>
  <div class="ortho-page">
    <el-card shadow="never" class="toolbar">
      <el-form inline @submit.prevent="load">
        <el-form-item label="关键词">
          <el-input v-model="keyword" clearable placeholder="标包号/组包号/标题" style="width: 200px" />
        </el-form-item>
        <el-form-item label="采购方式">
          <el-select v-model="method" clearable placeholder="全部" style="width: 150px">
            <el-option
              v-for="m in methods"
              :key="m"
              :label="resolveCodedLabel({ dictType: 'purchase_method', value: m })"
              :value="m"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="发布">
          <el-select v-model="publish" clearable placeholder="全部" style="width: 120px">
            <el-option
              v-for="s in publishStatuses"
              :key="s"
              :label="resolveCodedLabel({ dictType: 'bid_publish_status', value: s })"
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
          <el-button type="success" @click="openCreate">新建标包</el-button>
        </el-form-item>
      </el-form>
      <p class="hint">在同一入口按采购方式筛选。发布前须办内自查通过；发布后按方式推进开评标或谈判成交。</p>
    </el-card>

    <el-table v-loading="loading" :data="rows" size="small" stripe>
      <el-table-column prop="bid_no" label="标包号" min-width="140" />
      <el-table-column prop="package_no" label="组包号" min-width="130" />
      <el-table-column prop="chain_no" label="采购过程编号" min-width="130" show-overflow-tooltip />
      <el-table-column label="采购方式" width="120">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'purchase_method', value: row.purchase_method }) }}
        </template>
      </el-table-column>
      <el-table-column label="自查" width="100">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'self_check_status', value: row.self_check_status }) }}
        </template>
      </el-table-column>
      <el-table-column label="发布" width="90">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'bid_publish_status', value: row.bid_publish_status }) }}
        </template>
      </el-table-column>
      <el-table-column label="执行" width="100">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'bid_exec_status', value: row.bid_exec_status || 'none' }) }}
        </template>
      </el-table-column>
      <el-table-column prop="attempt_no" label="轮次" width="70" />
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
            v-if="row.bid_publish_status !== 'published' && row.suspend_status !== 'suspended' && row.void_status !== 'voided'"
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
                  v-if="row.bid_publish_status !== 'published'"
                  @click="actPublish(row)"
                >发布</el-dropdown-item>
                <el-dropdown-item
                  v-for="t in nextExecTargets(row)"
                  :key="`exec-${t}`"
                  @click="actExec(row, t)"
                >推进：{{ resolveCodedLabel({ dictType: 'bid_exec_status', value: t }) }}</el-dropdown-item>
                <el-dropdown-item
                  v-for="m in milestoneTargets(row)"
                  :key="`ms-${m}`"
                  @click="actMilestone(row, m)"
                >记录：{{ milestoneLabel(m) }}</el-dropdown-item>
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
                  v-if="row.bid_publish_status !== 'published' && row.void_status !== 'voided'"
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

    <AppModal v-model="formVisible" :title="formId ? '修改标包' : '新建标包'" size="md">
      <el-form label-width="100px">
        <el-form-item label="已锁定组包" required>
          <el-select
            v-model="form.package_id"
            filterable
            remote
            clearable
            placeholder="搜索组包单号"
            :remote-method="searchPackages"
            :loading="pkgLoading"
            :disabled="!!formId"
            style="width: 100%"
          >
            <el-option
              v-for="p in packages"
              :key="String(p.id)"
              :label="`${p.package_no}（明细 ${p.item_count ?? '-'}）`"
              :value="String(p.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="采购方式" required>
          <el-select v-model="form.purchase_method" style="width: 100%">
            <el-option
              v-for="m in methods"
              :key="m"
              :label="resolveCodedLabel({ dictType: 'purchase_method', value: m })"
              :value="m"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="form.title" placeholder="可选" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveForm">保存</el-button>
      </template>
    </AppModal>

    <AppModal v-model="viewVisible" title="标包详情" size="lg">
      <el-descriptions v-if="viewRow" :column="2" border size="small">
        <el-descriptions-item label="标包号">{{ viewRow.bid_no }}</el-descriptions-item>
        <el-descriptions-item label="组包号">{{ viewRow.package_no }}</el-descriptions-item>
        <el-descriptions-item label="采购过程编号">{{ viewRow.chain_no || '-' }}</el-descriptions-item>
        <el-descriptions-item label="采购方式">
          {{ resolveCodedLabel({ dictType: 'purchase_method', value: viewRow.purchase_method }) }}
        </el-descriptions-item>
        <el-descriptions-item label="自查">
          {{ resolveCodedLabel({ dictType: 'self_check_status', value: viewRow.self_check_status }) }}
        </el-descriptions-item>
        <el-descriptions-item label="发布">
          {{ resolveCodedLabel({ dictType: 'bid_publish_status', value: viewRow.bid_publish_status }) }}
        </el-descriptions-item>
        <el-descriptions-item label="执行">
          {{ resolveCodedLabel({ dictType: 'bid_exec_status', value: viewRow.bid_exec_status || 'none' }) }}
        </el-descriptions-item>
        <el-descriptions-item label="轮次">{{ viewRow.attempt_no }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ viewRow.remark || '-' }}</el-descriptions-item>
      </el-descriptions>
      <el-table :data="viewItems" size="small" style="margin-top: 12px" v-loading="viewItemsLoading">
        <el-table-column prop="plan_code" label="申请单号" min-width="120" />
        <el-table-column prop="device_name" label="设备" min-width="140" />
        <el-table-column prop="specification" label="规格" min-width="120" show-overflow-tooltip />
        <el-table-column prop="quantity" label="数量" width="70" />
      </el-table>
      <template #footer>
        <el-button @click="viewVisible = false">关闭</el-button>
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
const OPEN_BID_METHODS = new Set(['public_bidding', 'invite_bid'])

function openHistory(row: Record<string, unknown>) {
  void openPurchaseHistory('purchase_bid', row.id ? String(row.id) : null)
}

const methods = [
  'public_bidding',
  'single_source',
  'invite_bid',
  'competitive_negotiation',
  'inquiry'
] as const
const publishStatuses = ['unpublished', 'published'] as const
const selfChecks = ['draft', 'submitted', 'passed', 'returned'] as const

const loading = ref(false)
const saving = ref(false)
const pkgLoading = ref(false)
const keyword = ref('')
const method = ref('')
const publish = ref('')
const selfCheck = ref('')
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const pageSize = ref(50)
const total = ref(0)

const formVisible = ref(false)
const formId = ref('')
const form = reactive({
  package_id: '',
  purchase_method: 'public_bidding',
  title: '',
  remark: ''
})
const packages = ref<Record<string, unknown>[]>([])

const viewVisible = ref(false)
const viewRow = ref<Record<string, unknown> | null>(null)
const viewItems = ref<Record<string, unknown>[]>([])
const viewItemsLoading = ref(false)

function onPageSizeChange() {
  page.value = 1
  void load()
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/purchase/bid/page', {
      params: {
        page: page.value,
        size: pageSize.value,
        keyword: keyword.value || undefined,
        purchaseMethod: method.value || undefined,
        bidPublishStatus: publish.value || undefined,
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
  form.package_id = ''
  form.purchase_method = 'public_bidding'
  form.title = ''
  form.remark = ''
  formVisible.value = true
  void searchPackages('')
}

function openEdit(row: Record<string, unknown>) {
  formId.value = String(row.id ?? '')
  form.package_id = String(row.package_id ?? '')
  form.purchase_method = String(row.purchase_method ?? 'public_bidding')
  form.title = String(row.title ?? '')
  form.remark = String(row.remark ?? '')
  packages.value = [
    {
      id: row.package_id,
      package_no: row.package_no,
      item_count: row.item_count
    }
  ]
  formVisible.value = true
}

async function searchPackages(q: string) {
  pkgLoading.value = true
  try {
    const { data } = await http.get('/purchase/package/page', {
      params: {
        page: 1,
        size: 30,
        keyword: q || undefined,
        packageLockStatus: 'locked'
      }
    })
    packages.value = data.data?.records ?? []
  } finally {
    pkgLoading.value = false
  }
}

async function saveForm() {
  if (!form.package_id) {
    ElMessage.warning('请选择已锁定组包')
    return
  }
  saving.value = true
  try {
    await http.post('/purchase/bid', applyHistoryRecordMode({
      id: formId.value || undefined,
      package_id: form.package_id,
      purchase_method: form.purchase_method,
      title: form.title || undefined,
      remark: form.remark || undefined,
      client: 'web'
    }, route))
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

async function openView(row: Record<string, unknown>) {
  viewRow.value = row
  viewItems.value = []
  viewVisible.value = true
  const packageId = row.package_id ? String(row.package_id) : ''
  if (!packageId) return
  viewItemsLoading.value = true
  try {
    const { data } = await http.get(`/purchase/package/${packageId}`)
    viewItems.value = Array.isArray(data.data?.items) ? data.data.items : []
  } catch {
    viewItems.value = []
  } finally {
    viewItemsLoading.value = false
  }
}

async function actSelf(row: Record<string, unknown>, action: string) {
  try {
    await ElMessageBox.confirm('确认执行办内自查操作？', '标包自查')
    await http.post(`/purchase/bid/${row.id}/self-check/${action}`, { client: 'web' })
    ElMessage.success('已更新')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '操作失败')
  }
}

async function actPublish(row: Record<string, unknown>) {
  if (!hasButton('pur_bid_publish')) {
    ElMessage.warning('无标包发布权限')
    return
  }
  try {
    await ElMessageBox.confirm('确认发布？发布前须自查通过。', '发布', { type: 'warning' })
    await http.post(`/purchase/bid/${row.id}/publish`, { client: 'web' })
    ElMessage.success('已发布')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '发布失败')
  }
}

function nextExecTargets(row: Record<string, unknown>): string[] {
  if (row.bid_publish_status !== 'published') return []
  if (row.void_status === 'voided' || row.suspend_status === 'suspended') return []
  if (!hasButton('pur_bid_exec')) return []
  const method = String(row.purchase_method || 'public_bidding')
  const cur = String(row.bid_exec_status || 'none')
  if (OPEN_BID_METHODS.has(method)) {
    switch (cur) {
      case 'none':
        return ['clarifying', 'bidding']
      case 'clarifying':
        return ['bidding']
      case 'bidding':
        return ['opened']
      case 'opened':
        return ['evaluating']
      case 'evaluating':
        return ['awarded']
      default:
        return []
    }
  }
  switch (cur) {
    case 'none':
      return ['bidding']
    case 'bidding':
      return ['awarded']
    default:
      return []
  }
}

async function actExec(row: Record<string, unknown>, target: string) {
  try {
    await ElMessageBox.confirm(
      `确认推进执行到「${resolveCodedLabel({ dictType: 'bid_exec_status', value: target })}」？`,
      '执行推进'
    )
    await http.post(`/purchase/bid/${row.id}/exec/${target}`, { client: 'web', target })
    ElMessage.success('已推进')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '推进失败')
  }
}

const SHORT_BID_METHODS = new Set(['single_source', 'competitive_negotiation', 'inquiry'])

function milestoneLabel(ev: string) {
  return ({ notice: '公示', prequal: '预审', negotiate: '谈判' } as Record<string, string>)[ev] || ev
}

/** FILL-02：已发布标包可记公示/预审；谈判仅短链方式 */
function milestoneTargets(row: Record<string, unknown>): string[] {
  if (row.bid_publish_status !== 'published') return []
  if (row.void_status === 'voided' || row.suspend_status === 'suspended') return []
  if (!hasButton('pur_bid_exec')) return []
  const method = String(row.purchase_method || 'public_bidding')
  const list = ['notice', 'prequal']
  if (SHORT_BID_METHODS.has(method)) list.push('negotiate')
  return list
}

async function actMilestone(row: Record<string, unknown>, event: string) {
  try {
    await ElMessageBox.confirm(`确认记录「${milestoneLabel(event)}」？`, '历程打点')
    await http.post(`/purchase/bid/${row.id}/milestone/${event}`, { client: 'web' })
    ElMessage.success('已记录')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '记录失败')
  }
}

async function actSuspend(row: Record<string, unknown>, resume: boolean) {
  try {
    await http.post(`/purchase/bid/${row.id}/${resume ? 'resume' : 'suspend'}`, { client: 'web' })
    ElMessage.success(resume ? '已恢复' : '已挂起')
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '操作失败')
  }
}

async function actVoid(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认作废该标包？作废后保留追溯，不可软删。', '作废', { type: 'warning' })
    await http.post(`/purchase/bid/${row.id}/void`, { client: 'web' })
    ElMessage.success('已作废')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '作废失败')
  }
}

async function actDelete(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认删除该标包？', '删除', { type: 'warning' })
    await http.delete(`/purchase/bid/${row.id}`, { data: { client: 'web' } })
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
