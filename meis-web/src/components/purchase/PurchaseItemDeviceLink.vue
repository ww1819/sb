<template>
  <span class="item-device-link">
    <el-button
      v-if="!readonly"
      link
      type="primary"
      @click.stop="openLink"
    >
      关联台账
    </el-button>
    <el-button link type="primary" @click.stop="openView">查看关联</el-button>

    <AssetDevicePicker v-model="pickerVisible" multiple @confirm-many="onPicked" />

    <el-drawer v-model="viewVisible" title="已关联台账" size="420px" append-to-body destroy-on-close>
      <div class="view-toolbar">
        <el-button size="small" @click="loadLinks">刷新</el-button>
      </div>
      <el-table :data="links" size="small" border v-loading="loading" empty-text="暂无关联">
        <el-table-column prop="device_code" label="编码" width="110" />
        <el-table-column prop="device_name" label="名称" min-width="120" />
        <el-table-column v-if="!readonly" label="操作" width="80">
          <template #default="{ row }">
            <el-button link type="danger" @click="unlink(row)">取消</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>
  </span>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'

const props = defineProps<{
  itemId?: string | null
  itemEntityType?: string
  readonly?: boolean
}>()
const emit = defineEmits<{ linked: []; changed: [] }>()

const itemEntityType = props.itemEntityType || 'purchase_plan_item'
const pickerVisible = ref(false)
const viewVisible = ref(false)
const loading = ref(false)
const links = ref<Record<string, unknown>[]>([])

function openLink() {
  if (!props.itemId) {
    ElMessage.warning('请先保存单据生成明细后再关联台账')
    return
  }
  pickerVisible.value = true
}

function openView() {
  if (!props.itemId) {
    ElMessage.warning('请先保存单据')
    return
  }
  viewVisible.value = true
  void loadLinks()
}

async function loadLinks() {
  if (!props.itemId) return
  loading.value = true
  try {
    const { data } = await http.get('/purchase/item-device', {
      params: { item_entity_type: itemEntityType, item_id: props.itemId }
    })
    links.value = Array.isArray(data.data) ? data.data : []
  } finally {
    loading.value = false
  }
}

async function onPicked(devices: Record<string, unknown>[]) {
  if (!props.itemId || !devices.length) return
  try {
    const { data } = await http.post('/purchase/item-device/link', {
      item_entity_type: itemEntityType,
      item_id: props.itemId,
      device_ids: devices.map((d) => d.id),
      client: 'web'
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '关联失败')
      return
    }
    const skipped = Number(data.data?.skipped ?? 0)
    ElMessage.success(skipped ? `已关联（跳过 ${skipped} 台已关联设备）` : '已关联台账')
    emit('linked')
    emit('changed')
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '关联失败')
  }
}

async function unlink(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('取消该台账关联？', '提示', { type: 'warning' })
  } catch {
    return
  }
  try {
    await http.delete(`/purchase/item-device/${row.id}`, { data: { client: 'web' } })
    ElMessage.success('已取消关联')
    await loadLinks()
    emit('changed')
  } catch (e: unknown) {
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '取消失败')
  }
}
</script>

<style scoped>
.item-device-link {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 0 4px;
}
.view-toolbar {
  margin-bottom: 8px;
}
</style>
