import { reactive } from 'vue'
import http from '@/api/http'
import { toHttpPath } from '@/utils/fileDownload'

export type FilePreviewKind = 'image' | 'pdf' | 'other'

export type FilePreviewRotatePersist = (angle: number) => void | Promise<void>

const state = reactive({
  visible: false,
  loading: false,
  title: '附件预览',
  objectUrl: '',
  mime: '',
  kind: 'other' as FilePreviewKind,
  error: '',
  sourceUrl: '',
  /** 预览旋转角（度）0/90/180/270 */
  rotateAngle: 0,
  /** 是否允许旋转并保存 */
  allowRotate: false,
  persistRotate: null as null | FilePreviewRotatePersist,
  savingRotate: false
})

function guessMime(url: string, fallback = 'application/octet-stream') {
  const lower = url.toLowerCase().split('?')[0]
  if (lower.endsWith('.png')) return 'image/png'
  if (lower.endsWith('.jpg') || lower.endsWith('.jpeg')) return 'image/jpeg'
  if (lower.endsWith('.gif')) return 'image/gif'
  if (lower.endsWith('.webp')) return 'image/webp'
  if (lower.endsWith('.bmp')) return 'image/bmp'
  if (lower.endsWith('.pdf')) return 'application/pdf'
  return fallback
}

function resolveKind(mime: string): FilePreviewKind {
  if (mime.startsWith('image/')) return 'image'
  if (mime === 'application/pdf' || mime.includes('pdf')) return 'pdf'
  return 'other'
}

async function readBlobError(blob: Blob): Promise<string> {
  const text = await blob.text()
  try {
    const json = JSON.parse(text) as { message?: string }
    if (json.message) return json.message
  } catch {
    /* not json */
  }
  return text.slice(0, 200) || '预览失败'
}

function revoke() {
  if (state.objectUrl) {
    URL.revokeObjectURL(state.objectUrl)
    state.objectUrl = ''
  }
}

export function closeFilePreview() {
  state.visible = false
  state.loading = false
  state.error = ''
  state.rotateAngle = 0
  state.allowRotate = false
  state.persistRotate = null
  state.savingRotate = false
  revoke()
}

export type OpenFilePreviewOptions = {
  title?: string
  /** 初始旋转角 */
  rotateAngle?: number
  /** 允许旋转；若提供 persistRotate 则保存到服务端 */
  allowRotate?: boolean
  persistRotate?: FilePreviewRotatePersist
}

/** 带登录态拉取附件，在页面弹窗中预览（不新开浏览器标签） */
export async function openFilePreview(url: string, titleOrOpts: string | OpenFilePreviewOptions = '附件预览') {
  if (!url) return
  const opts: OpenFilePreviewOptions =
    typeof titleOrOpts === 'string' ? { title: titleOrOpts } : titleOrOpts || {}
  revoke()
  state.visible = true
  state.loading = true
  state.title = opts.title || '附件预览'
  state.error = ''
  state.kind = 'other'
  state.mime = ''
  state.sourceUrl = url
  state.rotateAngle = normalizeAngle(opts.rotateAngle ?? 0)
  state.allowRotate = !!opts.allowRotate || !!opts.persistRotate
  state.persistRotate = opts.persistRotate ?? null
  try {
    const path = toHttpPath(url)
    const res = await http.get(path, { responseType: 'blob' })
    let blob = res.data as Blob
    const contentType = (res.headers['content-type'] as string | undefined)?.toLowerCase() ?? ''
    if (
      contentType.includes('application/json') ||
      contentType.includes('text/plain') ||
      (blob.type && blob.type.includes('json'))
    ) {
      throw new Error(await readBlobError(blob))
    }
    const headerMime = contentType.split(';')[0]?.trim() || ''
    const mime =
      headerMime && headerMime !== 'application/octet-stream'
        ? headerMime
        : guessMime(url, blob.type || 'application/octet-stream')
    if (blob.size < 32 && mime === 'application/octet-stream') {
      const maybeErr = await readBlobError(blob)
      if (maybeErr && !maybeErr.startsWith('PK')) {
        throw new Error(maybeErr || '预览失败')
      }
    }
    if (!blob.type || blob.type === 'application/octet-stream') {
      blob = new Blob([blob], { type: mime })
    }
    state.mime = mime
    state.kind = resolveKind(mime)
    state.objectUrl = URL.createObjectURL(blob)
    if (state.kind !== 'image') {
      state.allowRotate = false
      state.persistRotate = null
    }
  } catch (e: unknown) {
    state.error = e instanceof Error && e.message ? e.message : '预览失败'
  } finally {
    state.loading = false
  }
}

function normalizeAngle(a: number) {
  const n = ((Number(a) || 0) % 360 + 360) % 360
  return n === 0 || n === 90 || n === 180 || n === 270 ? n : 0
}

export function bumpPreviewRotate(delta = 90) {
  if (!state.allowRotate || state.kind !== 'image') return
  state.rotateAngle = normalizeAngle(state.rotateAngle + delta)
}

export async function savePreviewRotate() {
  if (!state.persistRotate || state.kind !== 'image') return
  state.savingRotate = true
  try {
    await state.persistRotate(state.rotateAngle)
  } finally {
    state.savingRotate = false
  }
}

export function useFilePreviewState() {
  return state
}
