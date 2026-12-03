<template>
  <div class="lifecycle-panel">
    <div class="toolbar">
      <el-button size="small" :loading="loading" @click="load">刷新</el-button>
      <el-button v-if="!readonly" size="small" type="primary" @click="openLink">关联采购过程</el-button>
    </div>

    <el-table v-loading="loading" :data="nodes" size="small" empty-text="暂无生命周期节点" max-height="520">
      <el-table-column prop="occurred_at" label="时间" min-width="150">
        <template #default="{ row }">{{ formatTime(row.occurred_at) }}</template>
      </el-table-column>
      <el-table-column prop="stageLabel" label="阶段" width="110" />
      <el-table-column prop="resultLabel" label="结果" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="resultTag(row.result)">{{ row.resultLabel || '—' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="摘要" min-width="180" show-overflow-tooltip />
      <el-table-column prop="bizNo" label="单号" min-width="120" show-overflow-tooltip />
      <el-table-column label="尝试" width="70">
        <template #default="{ row }">{{ row.attemptNo != null ? `第${row.attemptNo}次` : '—' }}</template>
      </el-table-column>
      <el-table-column label="关联方式" width="110">
        <template #default="{ row }">{{ linkTypeLabel(row.linkType) }}</template>
      </el-table-column>
    </el-table>

    <div v-if="links.length" class="links">
      <div class="links-title">已关联业务链</div>
      <div v-for="l in links" :key="String(l.id)" class="link-row">
        <span>{{ l.chain_no }} · {{ l.chain_title || '' }}</span>
        <el-tag size="small" class="ml">{{ linkTypeLabel(l.link_type) }}</el-tag>
        <el-button link type="primary" size="small" @click="openDag(l)">查看 DAG</el-button>
        <el-button
          v-if="!readonly && l.link_type === 'backfill'"
          link
          type="danger"
          size="small"
          @click="unlink(l)"
        >
          解除
        </el-button>
      </div>
    </div>

    <AppModal v-model="dagVisible" title="采购链 DAG" size="lg">
      <PurchaseChainDagPanel
        v-if="dagChainId"
        :chain-id="dagChainId"
        :show-repack="false"
        :show-fork="false"
        @open-chain="(id) => (dagChainId = id)"
      />
    </AppModal>

    <AppModal v-model="linkVisible" title="关联采购业务链" size="sm">
      <el-form label-width="96px">
        <el-form-item label="业务链" required>
          <el-select
            v-model="linkForm.chain_id"
            filterable
            remote
            clearable
            placeholder="搜索链编号/标题"
            :remote-method="searchChains"
            :loading="chainLoading"
            style="width: 100%"
          >
            <el-option
              v-for="c in chainOptions"
              :key="String(c.id)"
              :label="`${c.chain_no} ${c.title || ''}`"
              :value="String(c.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="linkForm.remark" type="textarea" :rows="2" maxlength="200" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="linkVisible = false">取消</el-button>
        <el-button type="primary" :loading="linking" @click="submitLink">确定</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import PurchaseChainDagPanel from '@/components/purchase/PurchaseChainDagPanel.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const props = withDefaults(
  defineProps<{ deviceId: string; readonly?: boolean }>(),
  { readonly: false }
)

const loading = ref(false)
const linking = ref(false)
const chainLoading = ref(false)
const nodes = ref<Record<string, unknown>[]>([])
const links = ref<Record<string, unknown>[]>([])
const linkVisible = ref(false)
const dagVisible = ref(false)
const dagChainId = ref('')
const chainOptions = ref<Record<string, unknown>[]>([])
const linkForm = reactive({ chain_id: '', remark: '' })

function openDag(row: Record<string, unknown>) {
  dagChainId.value = String(row.chain_id || '')
  dagVisible.value = !!dagChainId.value
}

function formatTime(v: unknown) {
  if (v == null || v === '') return '—'
  return String(v).replace('T', ' ').slice(0, 19)
}

function linkTypeLabel(v: unknown) {
  return resolveCodedLabel({ dictType: 'lifecycle_link_type', value: v }) || '—'
}

function resultTag(result: unknown) {
  const r = String(result ?? '')
  if (r === 'passed' || r === 'completed') return 'success'
  if (r === 'failed_bid' || r === 'rejected' || r === 'cancelled') return 'danger'
  return 'info'
}

async function load() {
  if (!props.deviceId) return
  loading.value = true
  try {
    const { data } = await http.get(`/asset/device/${props.deviceId}/lifecycle`)
    const payload = data.data ?? {}
    nodes.value = Array.isArray(payload.nodes) ? payload.nodes : []
    links.value = Array.isArray(payload.links) ? payload.links : []
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载生命周期失败')
  } finally {
    loading.value = false
  }
}

async function searchChains(kw: string) {
  chainLoading.value = true
  try {
    const { data } = await http.get('/purchase/biz-chain/page', {
      params: { page: 1, size: 30, keyword: kw || undefined }
    })
    chainOptions.value = data.data?.records ?? []
  } finally {
    chainLoading.value = false
  }
}

function openLink() {
  linkForm.chain_id = ''
  linkForm.remark = ''
  linkVisible.value = true
  searchChains('')
}

async function submitLink() {
  if (!linkForm.chain_id) {
    ElMessage.warning('请选择业务链')
    return
  }
  linking.value = true
  try {
    await http.post(`/asset/device/${props.deviceId}/lifecycle/link`, {
      chain_id: linkForm.chain_id,
      remark: linkForm.remark || null,
      client: 'web'
    })
    ElMessage.success('已关联')
    linkVisible.value = false
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '关联失败')
  } finally {
    linking.value = false
  }
}

async function unlink(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认解除该事后补关联？', '提示', { type: 'warning' })
    await http.delete(`/asset/device/${props.deviceId}/lifecycle/link/${row.id}`, {
      data: { client: 'web' }
    })
    ElMessage.success('已解除')
    await load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '解除失败')
  }
}

watch(
  () => props.deviceId,
  () => load()
)

onMounted(load)
</script>

<style scoped>
.lifecycle-panel {
  padding: 4px 0 12px;
}
.toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}
.links {
  margin-top: 16px;
  padding-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
}
.links-title {
  font-size: 13px;
  color: var(--el-text-color-secondary);
  margin-bottom: 8px;
}
.link-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  margin-bottom: 6px;
}
.ml {
  margin-left: 4px;
}
</style>
