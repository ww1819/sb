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

    <AssetDevicePicker
      v-model="pickerVisible"
      multiple
      :exclude-ids="pickerExcludeIds"
      @confirm-many="onPicked"
    />

    <el-drawer v-model="viewVisible" title="已关联台账" size="420px" append-to-body destroy-on-close>
      <div class="view-toolbar">
        <el-button size="small" :loading="loading" @click="loadLinks">刷新</el-button>
        <span v-if="displayLinks.length" class="view-hint">共 {{ displayLinks.length }} 台</span>
      </div>
      <el-table :data="displayLinks" size="small" border v-loading="loading" empty-text="暂无关联台账">
        <el-table-column prop="device_code" label="编码" width="120" show-overflow-tooltip />
        <el-table-column prop="device_name" label="名称" min-width="140" show-overflow-tooltip />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag v-if="row._pending" size="small" type="warning">待保存</el-tag>
            <el-tag v-else size="small" type="success">已关联</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="!readonly" label="操作" width="80">
          <template #default="{ row }">
            <el-button v-if="!row._pending" link type="danger" @click="unlink(row)">取消</el-button>
            <el-button v-else link type="danger" @click="unstage(row)">移除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>
  </span>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'

const props = defineProps<{
  itemId?: string | null
  itemEntityType?: string
  readonly?: boolean
  /** 未落库时暂存的关联（保存后写入 purchase_doc_item_device） */
  pendingLinks?: Record<string, unknown>[]
  /** 详情接口带回的已落库关联（避免仅靠二次查询） */
  initialLinks?: Record<string, unknown>[]
  /** 本单已选台账（含其他明细行），关联选择器中排除 */
  excludeIds?: string[]
}>()
const emit = defineEmits<{
  linked: []
  changed: []
  stage: [devices: Record<string, unknown>[]]
  unstage: [deviceId: string]
  /** 打开关联选择器前：父级可刷新本单已选 excludeIds */
  beforePick: []
}>()

const itemEntityType = props.itemEntityType || 'purchase_plan_item'
const pickerVisible = ref(false)
const viewVisible = ref(false)
const loading = ref(false)
const links = ref<Record<string, unknown>[]>([])

function normalizeLinks(rows: Record<string, unknown>[] | undefined | null) {
  if (!Array.isArray(rows)) return []
  return rows.map((r) => ({ ...r }))
}

watch(
  () => props.initialLinks,
  (v) => {
    if (Array.isArray(v) && v.length) {
      links.value = normalizeLinks(v)
    }
  },
  { immediate: true, deep: true }
)

const displayLinks = computed(() => {
  const pending = (props.pendingLinks ?? []).map((p) => ({
    ...p,
    device_code: p.device_code || p.deviceCode || '',
    device_name: p.device_name || p.deviceName || '',
    _pending: true
  }))
  const savedIds = new Set(links.value.map((l) => String(l.device_id ?? '')))
  const pendingOnly = pending.filter((p) => !savedIds.has(String(p.device_id ?? '')))
  return [...links.value, ...pendingOnly]
})

/** 关联台账选择器：排除本行已关联 + 父级传入的本单已选 */
const pickerExcludeIds = computed(() => {
  const set = new Set((props.excludeIds ?? []).map(String).filter(Boolean))
  for (const l of displayLinks.value) {
    const id = String(l.device_id ?? '')
    if (id) set.add(id)
  }
  return [...set]
})

function openLink() {
  if (!props.itemId) {
    ElMessage.warning('请先添加明细行后再关联台账')
    return
  }
  emit('beforePick')
  void nextTick(() => {
    pickerVisible.value = true
  })
}

function openView() {
  // 先展示详情已带回的关联，再异步刷新
  if (Array.isArray(props.initialLinks) && props.initialLinks.length && !links.value.length) {
    links.value = normalizeLinks(props.initialLinks)
  }
  viewVisible.value = true
  void loadLinks()
}

async function loadLinks() {
  if (!props.itemId) {
    if (!props.pendingLinks?.length && !props.initialLinks?.length) {
      links.value = []
    }
    return
  }
  loading.value = true
  try {
    const { data } = await http.get('/purchase/item-device', {
      params: { item_entity_type: itemEntityType, item_id: props.itemId }
    })
    const rows = Array.isArray(data.data) ? data.data : []
    if (rows.length) {
      links.value = normalizeLinks(rows)
    } else if (Array.isArray(props.initialLinks) && props.initialLinks.length) {
      // 二次查询空但详情已带关联：保留详情数据，避免「有台数却看不到」
      links.value = normalizeLinks(props.initialLinks)
    } else {
      links.value = []
    }
  } catch {
    if (Array.isArray(props.initialLinks) && props.initialLinks.length) {
      links.value = normalizeLinks(props.initialLinks)
    } else if (!props.pendingLinks?.length) {
      links.value = []
    }
  } finally {
    loading.value = false
  }
}

async function onPicked(devices: Record<string, unknown>[]) {
  if (!props.itemId || !devices.length) return
  try {
    const { data } = await http.post(
      '/purchase/item-device/link',
      {
        item_entity_type: itemEntityType,
        item_id: props.itemId,
        device_ids: devices.map((d) => d.id),
        client: 'web'
      },
      { skipBizToast: true } as Record<string, unknown>
    )
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '关联失败')
      return
    }
    const skipped = Number(data.data?.skipped ?? 0)
    ElMessage.success(skipped ? `已关联（跳过 ${skipped} 台已关联设备）` : '已关联台账')
    emit('linked')
    emit('changed')
    await loadLinks()
  } catch (e: unknown) {
    const msg = String(
      (e as { response?: { data?: { message?: string } }; message?: string })?.response?.data?.message
        || (e as { message?: string })?.message
        || ''
    )
    if (msg.includes('单据明细不存在') || msg.includes('采购申请不存在') || msg.includes('单据不存在')) {
      emit('stage', devices)
      ElMessage.success('已暂存台账关联，保存单据后生效')
      return
    }
    if ((e as { isBizError?: boolean })?.isBizError) {
      ElMessage.error(msg || '关联失败')
      return
    }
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
    if ((e as { isBizError?: boolean })?.isBizError) return
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '取消失败')
  }
}

function unstage(row: Record<string, unknown>) {
  const id = row.device_id != null ? String(row.device_id) : ''
  if (!id) return
  emit('unstage', id)
}

defineExpose({ openView })
</script>

<style scoped>
.item-device-link {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 0 4px;
  align-items: center;
}
.view-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}
.view-hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
