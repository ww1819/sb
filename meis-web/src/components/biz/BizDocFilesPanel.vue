<template>
  <div class="biz-doc-files">
    <div class="biz-doc-files__toolbar">
      <el-upload :show-file-list="false" :http-request="onUpload" :disabled="readonly || !entityId">
        <el-button type="primary" size="small" :disabled="readonly || !entityId" :loading="uploading">
          上传附件
        </el-button>
      </el-upload>
      <el-button size="small" :disabled="!entityId" @click="load">刷新</el-button>
    </div>
    <el-table :data="rows" size="small" border stripe v-loading="loading" empty-text="暂无附件">
      <el-table-column type="index" width="50" label="#" />
      <el-table-column prop="title" label="标题" min-width="120" show-overflow-tooltip />
      <el-table-column prop="file_name" label="文件名" min-width="140" show-overflow-tooltip />
      <el-table-column label="旋转角" width="80" align="center">
        <template #default="{ row }">{{ row.rotate_angle ?? 0 }}°</template>
      </el-table-column>
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="preview(row)">预览</el-button>
          <el-button link type="primary" @click="download(row)">下载</el-button>
          <el-button v-if="!readonly" link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import { openFilePreview } from '@/composables/useFilePreview'
import { downloadApiFile } from '@/utils/fileDownload'

const props = defineProps<{
  entityType: string
  entityId?: string
  bizNo?: string
  readonly?: boolean
}>()

type Row = Record<string, unknown> & {
  id?: string
  file_url?: string
  file_name?: string
  title?: string
  rotate_angle?: number
}

const rows = ref<Row[]>([])
const loading = ref(false)
const uploading = ref(false)

async function load() {
  if (!props.entityId) {
    rows.value = []
    return
  }
  loading.value = true
  try {
    const { data } = await http.get('/system/biz-doc-file', {
      params: { entity_type: props.entityType, entity_id: props.entityId }
    })
    rows.value = (data.code === 0 ? data.data : []) || []
  } catch {
    rows.value = []
  } finally {
    loading.value = false
  }
}

async function onUpload(options: { file: File }) {
  if (!props.entityId) return
  uploading.value = true
  try {
    const form = new FormData()
    form.append('file', options.file)
    const up = await http.post('/file/upload', form, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
    if (up.data.code !== 0 || !up.data.data?.url) {
      ElMessage.error(up.data.message || '上传失败')
      return
    }
    const url = up.data.data.url as string
    const { data } = await http.post('/system/biz-doc-file', {
      entity_type: props.entityType,
      entity_id: props.entityId,
      biz_no: props.bizNo,
      title: options.file.name,
      file_url: url,
      file_name: options.file.name,
      content_type: options.file.type,
      file_size: options.file.size,
      rotate_angle: 0
    })
    if (data.code === 0) {
      ElMessage.success('已上传')
      await load()
    } else {
      ElMessage.error(data.message || '保存附件失败')
    }
  } catch {
    ElMessage.error('上传失败')
  } finally {
    uploading.value = false
  }
}

function filePath(url: string) {
  return url.startsWith('http') || url.startsWith('/api') ? url : `/api${url}`
}

function preview(row: Row) {
  if (!row.file_url || !row.id) return
  openFilePreview(filePath(String(row.file_url)), {
    title: String(row.title || row.file_name || '附件预览'),
    rotateAngle: Number(row.rotate_angle) || 0,
    allowRotate: true,
    persistRotate: async (angle) => {
      const { data } = await http.post(`/system/biz-doc-file/${row.id}/rotate`, {
        rotate_angle: angle
      })
      if (data.code !== 0) throw new Error(data.message || '保存旋转角失败')
      row.rotate_angle = angle
    }
  })
}

async function download(row: Row) {
  if (!row.file_url) return
  await downloadApiFile(filePath(String(row.file_url)), String(row.file_name || 'attachment'))
}

async function remove(row: Row) {
  if (!row.id) return
  await ElMessageBox.confirm('确认删除该附件？', '提示', { type: 'warning' })
  const { data } = await http.delete(`/system/biz-doc-file/${row.id}`)
  if (data.code === 0) {
    ElMessage.success('已删除')
    await load()
  } else {
    ElMessage.error(data.message || '删除失败')
  }
}

watch(
  () => [props.entityType, props.entityId],
  () => load(),
  { immediate: true }
)
onMounted(load)
</script>

<style scoped>
.biz-doc-files__toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}
</style>
