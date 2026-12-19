<template>
  <div class="pre-device-page">
    <el-card shadow="never" class="toolbar">
      <el-form inline @submit.prevent="load">
        <el-form-item label="关键词">
          <el-input v-model="keyword" clearable placeholder="单号/设备/序列号" style="width: 200px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="status" clearable placeholder="全部" style="width: 140px">
            <el-option
              v-for="s in statuses"
              :key="s"
              :label="resolveCodedLabel({ dictType: 'pre_device_status', value: s })"
              :value="s"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="load">查询</el-button>
        </el-form-item>
      </el-form>
      <p class="hint">验收明细「生成预台账」后在此审核；通过后转正式台账并回写关联。未转正不进资产台账默认查询。</p>
    </el-card>

    <el-table v-loading="loading" :data="rows" size="small" stripe>
      <el-table-column prop="pre_no" label="单号" min-width="140" />
      <el-table-column prop="device_name" label="设备名称" min-width="140" show-overflow-tooltip />
      <el-table-column prop="specification" label="规格型号" min-width="120" show-overflow-tooltip />
      <el-table-column prop="brand" label="品牌" width="100" />
      <el-table-column prop="quantity" label="数量" width="70" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'pre_device_status', value: row.status }) }}
        </template>
      </el-table-column>
      <el-table-column prop="supplier_name" label="供应商" min-width="120" show-overflow-tooltip />
      <el-table-column prop="chain_no" label="采购过程编号" min-width="130" />
      <el-table-column prop="create_channel" label="制单途径" width="90">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'execution_channel', value: row.create_channel }) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openView(row)">查看</el-button>
          <el-dropdown
            v-if="row.status === 'draft' || row.status === 'pending_review' || row.status === 'approved'"
            trigger="click"
          >
            <el-button link type="primary">更多</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-if="row.status === 'draft'" @click="act(row, 'submit-review')">
                  提交审核
                </el-dropdown-item>
                <el-dropdown-item v-if="row.status === 'pending_review'" @click="act(row, 'approve')">
                  通过
                </el-dropdown-item>
                <el-dropdown-item v-if="row.status === 'pending_review'" @click="act(row, 'reject')">
                  驳回
                </el-dropdown-item>
                <el-dropdown-item v-if="row.status === 'approved'" @click="act(row, 'convert')">
                  转正式台账
                </el-dropdown-item>
                <el-dropdown-item divided @click="act(row, 'cancel')">作废</el-dropdown-item>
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

    <AppModal v-model="viewVisible" title="预台账详情" size="md">
      <el-descriptions v-if="viewRow" :column="2" border size="small">
        <el-descriptions-item label="单号">{{ viewRow.pre_no || '-' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          {{ resolveCodedLabel({ dictType: 'pre_device_status', value: viewRow.status }) }}
        </el-descriptions-item>
        <el-descriptions-item label="设备名称">{{ viewRow.device_name || '-' }}</el-descriptions-item>
        <el-descriptions-item label="规格型号">{{ viewRow.specification || '-' }}</el-descriptions-item>
        <el-descriptions-item label="品牌">{{ viewRow.brand || '-' }}</el-descriptions-item>
        <el-descriptions-item label="数量">{{ viewRow.quantity ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="序列号">{{ viewRow.serial_no || '-' }}</el-descriptions-item>
        <el-descriptions-item label="UDI">{{ viewRow.udi || '-' }}</el-descriptions-item>
        <el-descriptions-item label="供应商">{{ viewRow.supplier_name || '-' }}</el-descriptions-item>
        <el-descriptions-item label="采购过程编号">{{ viewRow.chain_no || '-' }}</el-descriptions-item>
        <el-descriptions-item label="制单途径">
          {{ resolveCodedLabel({ dictType: 'execution_channel', value: viewRow.create_channel }) }}
        </el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ viewRow.remark || '-' }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="viewVisible = false">关闭</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const statuses = ['draft', 'pending_review', 'approved', 'converted', 'cancelled'] as const
const loading = ref(false)
const keyword = ref('')
const status = ref('')
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const pageSize = ref(50)
const total = ref(0)
const viewVisible = ref(false)
const viewRow = ref<Record<string, unknown> | null>(null)

function onPageSizeChange() {
  page.value = 1
  void load()
}

function openView(row: Record<string, unknown>) {
  viewRow.value = row
  viewVisible.value = true
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/purchase/pre-device/page', {
      params: {
        page: page.value,
        size: pageSize.value,
        keyword: keyword.value || undefined,
        status: status.value || undefined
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

const labels: Record<string, string> = {
  'submit-review': '提交审核',
  approve: '审核通过',
  reject: '驳回',
  convert: '转正式台账',
  cancel: '作废'
}

async function act(row: Record<string, unknown>, action: string) {
  try {
    await ElMessageBox.confirm(`确认${labels[action] || action}？`, '预台账', { type: 'warning' })
  } catch {
    return
  }
  const payload: Record<string, unknown> = { client: 'web' }
  if (action === 'convert') {
    try {
      const { value } = await ElMessageBox.prompt(
        '可填写院方设备编码；留空则按院区/楼/科室/分类规则自动生成',
        '转正式台账',
        {
          confirmButtonText: '转正',
          cancelButtonText: '取消',
          inputPlaceholder: '可选：设备编码',
          inputValue: ''
        }
      )
      const code = String(value || '').trim()
      if (code) payload.device_code = code
    } catch {
      return
    }
  }
  try {
    await http.post(`/purchase/pre-device/${row.id}/${action}`, payload)
    ElMessage.success('已更新')
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '操作失败')
  }
}

onMounted(load)
</script>

<style scoped>
.pre-device-page {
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
.pre-device-page :deep(.el-table) {
  width: 100%;
}
</style>
