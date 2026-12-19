<template>
  <div class="slot-panel" v-loading="loading">
    <div class="toolbar">
      <span class="title">台份</span>
      <el-button size="small" @click="load">刷新</el-button>
      <el-button
        v-if="!readonly && planId"
        size="small"
        type="primary"
        plain
        @click="openAdjust"
      >
        调整意向台数
      </el-button>
    </div>
    <el-table :data="rows" size="small" border empty-text="尚未生成台份">
      <el-table-column prop="slot_no" label="台份编号" min-width="140" />
      <el-table-column prop="unit_seq" label="序号" width="64" />
      <el-table-column prop="intended_name" label="意向设备" min-width="120" show-overflow-tooltip />
      <el-table-column label="状态" width="88">
        <template #default="{ row }">{{ row.status_label || statusLabel(row.status) }}</template>
      </el-table-column>
      <el-table-column label="绑定设备" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.device_label || (row.pre_no ? `预台账 ${row.pre_no}` : '—') }}
        </template>
      </el-table-column>
      <el-table-column prop="serial_number" label="序列号" min-width="110" show-overflow-tooltip />
      <el-table-column v-if="!readonly" label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'unbound'"
            link
            type="primary"
            @click="openBind(row)"
          >
            绑定
          </el-button>
          <el-button
            v-if="row.status === 'bound'"
            link
            type="danger"
            @click="unbind(row)"
          >
            解除
          </el-button>
          <span v-if="row.status === 'superseded' || row.status === 'cancelled'" class="muted">—</span>
        </template>
      </el-table-column>
    </el-table>

    <AppModal v-model="bindVisible" title="绑定台份" size="sm">
      <el-form label-width="100px">
        <el-form-item label="正式台账">
          <el-select
            v-model="bindForm.device_id"
            filterable
            remote
            clearable
            placeholder="搜索资产编码或名称"
            :remote-method="searchDevices"
            :loading="deviceLoading"
            style="width: 100%"
          >
            <el-option
              v-for="d in deviceOptions"
              :key="String(d.id)"
              :label="`${d.device_code || ''} ${d.device_name || ''}`"
              :value="String(d.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="预台账">
          <el-select
            v-model="bindForm.pre_device_id"
            filterable
            remote
            clearable
            placeholder="搜索预台账单号或名称"
            :remote-method="searchPres"
            :loading="preLoading"
            style="width: 100%"
          >
            <el-option
              v-for="d in preOptions"
              :key="String(d.id)"
              :label="`${d.pre_no || ''} ${d.device_name || ''}`"
              :value="String(d.id)"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitBind">确定</el-button>
      </template>
    </AppModal>

    <AppModal v-model="adjustVisible" title="调整意向台数" size="sm">
      <el-form label-width="110px">
        <el-form-item label="意向台数" required>
          <el-input-number v-model="adjustQty" :min="1" :max="500" />
        </el-form-item>
        <p class="hint">增加会补待绑定台份；减少只去掉未绑定台份。已绑定须先解除。</p>
      </el-form>
      <template #footer>
        <el-button @click="adjustVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitAdjust">确定</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const props = defineProps<{
  planId?: string | null
  chainId?: string | null
  readonly?: boolean
}>()

const loading = ref(false)
const saving = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const bindVisible = ref(false)
const adjustVisible = ref(false)
const adjustQty = ref(1)
const deviceLoading = ref(false)
const preLoading = ref(false)
const deviceOptions = ref<Record<string, unknown>[]>([])
const preOptions = ref<Record<string, unknown>[]>([])
const bindSlotId = ref('')
const bindForm = reactive({ device_id: '', pre_device_id: '' })

function statusLabel(status: unknown) {
  return resolveCodedLabel({ dictType: 'purchase_unit_slot_status', value: status }) || String(status || '—')
}

async function load() {
  loading.value = true
  try {
    if (props.chainId) {
      const { data } = await http.get(`/purchase/unit-slot/by-chain/${props.chainId}`)
      rows.value = (data.data as Record<string, unknown>[]) ?? []
    } else if (props.planId) {
      const { data } = await http.get(`/purchase/unit-slot/by-plan/${props.planId}`)
      rows.value = (data.data as Record<string, unknown>[]) ?? []
    } else {
      rows.value = []
    }
  } catch {
    rows.value = []
  } finally {
    loading.value = false
  }
}

async function searchDevices(kw: string) {
  deviceLoading.value = true
  try {
    const { data } = await http.get('/asset/device/page', { params: { page: 1, size: 20, keyword: kw } })
    deviceOptions.value = ((data?.data?.records ?? data?.data ?? []) as Record<string, unknown>[])
  } finally {
    deviceLoading.value = false
  }
}

async function searchPres(kw: string) {
  preLoading.value = true
  try {
    const { data } = await http.get('/purchase/pre-device/page', { params: { page: 1, size: 20, keyword: kw } })
    preOptions.value = ((data?.data?.records ?? data?.data ?? []) as Record<string, unknown>[])
  } finally {
    preLoading.value = false
  }
}

function openBind(row: Record<string, unknown>) {
  bindSlotId.value = String(row.id)
  bindForm.device_id = ''
  bindForm.pre_device_id = ''
  bindVisible.value = true
  void searchDevices('')
  void searchPres('')
}

async function submitBind() {
  if (!bindForm.device_id && !bindForm.pre_device_id) {
    ElMessage.warning('请选择正式台账或预台账')
    return
  }
  saving.value = true
  try {
    await http.post(`/purchase/unit-slot/${bindSlotId.value}/bind`, {
      device_id: bindForm.device_id || undefined,
      pre_device_id: bindForm.pre_device_id || undefined,
      client: 'web'
    })
    ElMessage.success('已绑定')
    bindVisible.value = false
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '绑定失败')
  } finally {
    saving.value = false
  }
}

async function unbind(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('解除后该台份回到待绑定，是否继续？', '解除绑定', { type: 'warning' })
    await http.post(`/purchase/unit-slot/${row.id}/unbind`, { client: 'web' })
    ElMessage.success('已解除')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '解除失败')
  }
}

function openAdjust() {
  adjustQty.value = rows.value.filter((r) => r.status === 'unbound' || r.status === 'bound').length || 1
  adjustVisible.value = true
}

async function submitAdjust() {
  if (!props.planId) return
  saving.value = true
  try {
    await http.post(`/purchase/plan/${props.planId}/adjust-quantity`, {
      quantity: adjustQty.value,
      client: 'web'
    })
    ElMessage.success('已调整意向台数')
    adjustVisible.value = false
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '调整失败')
  } finally {
    saving.value = false
  }
}

watch(() => [props.planId, props.chainId], () => { void load() })
onMounted(() => { void load() })

defineExpose({ load, rows })
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.title { font-weight: 600; }
.hint { color: var(--el-text-color-secondary); font-size: 12px; margin: 0; }
.muted { color: var(--el-text-color-secondary); }
</style>
