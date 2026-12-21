<template>
  <div class="file-upload-field">
    <el-input v-model="model" :placeholder="placeholder" :disabled="isDisabled" />
    <el-upload v-if="!isDisabled" :show-file-list="false" :http-request="onUpload" :disabled="isDisabled">
      <el-button type="primary" link :loading="uploading">上传</el-button>
    </el-upload>
    <el-button
      v-if="!isDisabled && enableEloam"
      type="primary"
      link
      @click="eloamVisible = true"
    >
      高拍仪
    </el-button>
    <el-button v-if="model" type="primary" link @click="onPreview">预览</el-button>
    <el-button v-if="model" type="primary" link :loading="downloading" @click="onDownload">下载</el-button>
    <EloamCaptureDialog v-model="eloamVisible" :max="1" @done="onEloamDone" />
  </div>
</template>

<script setup lang="ts">
import { computed, inject, ref } from 'vue'
import { ElMessage, formContextKey } from 'element-plus'
import http from '@/api/http'
import EloamCaptureDialog from '@/components/form/EloamCaptureDialog.vue'
import { openFilePreview } from '@/composables/useFilePreview'
import { downloadApiFile } from '@/utils/fileDownload'

const props = withDefaults(
  defineProps<{
    modelValue?: string
    placeholder?: string
    disabled?: boolean
    /** 是否显示高拍仪入口（PLT-CAM-01）；默认开启 */
    enableEloam?: boolean
    /** 预览初始旋转角（若有业务附件元数据） */
    rotateAngle?: number
    /** 保存旋转角回调 */
    onPersistRotate?: (angle: number) => void | Promise<void>
  }>(),
  { enableEloam: true, rotateAngle: 0 }
)
const emit = defineEmits<{ 'update:modelValue': [v: string] }>()
const form = inject(formContextKey, undefined)
/** 查看态父表单 disabled 时，也隐藏上传/高拍仪（字段本身未必标 readonly） */
const isDisabled = computed(() => !!props.disabled || !!form?.disabled)
const uploading = ref(false)
const downloading = ref(false)
const eloamVisible = ref(false)

const model = computed({
  get: () => props.modelValue ?? '',
  set: (v) => emit('update:modelValue', v)
})

const fileUrl = computed(() => {
  const v = model.value
  if (!v) return ''
  return v.startsWith('http') || v.startsWith('/api') ? v : `/api${v}`
})

async function onUpload(options: { file: File }) {
  if (isDisabled.value) return
  uploading.value = true
  try {
    const form = new FormData()
    form.append('file', options.file)
    const { data } = await http.post('/file/upload', form, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
    if (data.code === 0 && data.data?.url) {
      model.value = data.data.url
      ElMessage.success('上传成功')
    } else {
      ElMessage.error(data.message || '上传失败')
    }
  } catch {
    ElMessage.error('上传失败，请确认文件服务已启动')
  } finally {
    uploading.value = false
  }
}

function onEloamDone(urls: string[]) {
  if (urls[0]) model.value = urls[0]
}

function onPreview() {
  if (!model.value) return
  openFilePreview(fileUrl.value, {
    title: '附件预览',
    rotateAngle: props.rotateAngle ?? 0,
    allowRotate: true,
    persistRotate: props.onPersistRotate
  })
}

async function onDownload() {
  if (!model.value || downloading.value) return
  downloading.value = true
  try {
    const name = decodeURIComponent(model.value.split('/').pop() || 'attachment')
    await downloadApiFile(fileUrl.value, name)
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '下载失败')
  } finally {
    downloading.value = false
  }
}
</script>

<style scoped>
.file-upload-field {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  flex-wrap: wrap;
}
.file-upload-field .el-input {
  flex: 1;
  min-width: 160px;
}
</style>
