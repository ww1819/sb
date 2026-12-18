<template>
  <div class="ph-backfill" v-loading="loading">
    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="hint"
      title="采购历程补录（修改态）"
      description="补录节点须三时戳确认锁定（PUR-BACKFILL-01）。查看态「生命周期」仅只读，不含本页写入口。"
    />
    <div class="toolbar">
      <el-button size="small" :loading="loading" @click="load">刷新</el-button>
      <el-button size="small" type="primary" @click="openLink">关联采购过程</el-button>
      <el-button size="small" type="warning" plain @click="openHistBackfill">补采购历程</el-button>
    </div>
    <el-alert
      v-if="needsFormalLink"
      type="warning"
      :closable="false"
      show-icon
      class="formal-hint"
      title="合同链号可投影但未正式关联"
      :description="
        discoveredChainNo
          ? `发现链号 ${discoveredChainNo}；请入库完成或手工「关联采购过程」。`
          : '请入库完成或手工关联采购过程。'
      "
    />
    <div v-if="links.length" class="links">
      <div class="links-title">已关联业务链</div>
      <div v-for="l in links" :key="String(l.id)" class="link-row">
        <span>{{ l.chain_no }} · {{ l.chain_title || '' }}</span>
        <el-tag size="small" class="ml">{{ linkTypeLabel(l.link_type) }}</el-tag>
        <el-button
          v-if="l.link_type === 'backfill'"
          link
          type="danger"
          size="small"
          @click="unlink(l)"
        >
          解除
        </el-button>
      </div>
    </div>
    <PageEmpty v-else description="暂无关联业务链" :image-size="56" />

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
import PageEmpty from '@/components/table/PageEmpty.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { openPurchaseFocus } from '@/utils/purchaseHistory'

const props = defineProps<{ deviceId: string }>()

const loading = ref(false)
const linking = ref(false)
const chainLoading = ref(false)
const needsFormalLink = ref(false)
const discoveredChainNo = ref('')
const links = ref<Record<string, unknown>[]>([])
const linkVisible = ref(false)
const chainOptions = ref<Record<string, unknown>[]>([])
const linkForm = reactive({ chain_id: '', remark: '' })

function linkTypeLabel(v: unknown) {
  return resolveCodedLabel({ dictType: 'lifecycle_link_type', value: v }) || '—'
}

async function load() {
  if (!props.deviceId) return
  loading.value = true
  try {
    const { data } = await http.get(`/asset/device/${props.deviceId}/lifecycle`)
    const payload = data.data ?? {}
    links.value = Array.isArray(payload.links) ? payload.links : []
    needsFormalLink.value = !!payload.needs_formal_link
    discoveredChainNo.value = payload.discovered_chain_no ? String(payload.discovered_chain_no) : ''
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载关联失败')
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

function openHistBackfill() {
  if (!props.deviceId) return
  void ElMessageBox.confirm(
    '将打开历程网并定位本设备；补录节点须三时戳确认锁定（PUR-BACKFILL-01 / HIST-NET H2）。是否继续？',
    '补采购历程',
    { type: 'info' }
  )
    .then(() =>
      openPurchaseFocus({
        nodeType: 'device',
        nodeId: `device:${props.deviceId}`,
        prefer: 'network'
      })
    )
    .catch(() => undefined)
}

watch(
  () => props.deviceId,
  () => {
    void load()
  }
)

onMounted(() => {
  void load()
})
</script>

<style scoped>
.ph-backfill {
  padding: 4px 0 12px;
}
.hint,
.formal-hint {
  margin-bottom: 10px;
}
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}
.links-title {
  font-weight: 600;
  margin: 8px 0;
}
.link-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.ml {
  margin-left: 4px;
}
</style>
