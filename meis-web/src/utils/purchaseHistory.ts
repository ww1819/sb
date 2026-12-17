import { ElMessage } from 'element-plus'
import http from '@/api/http'
import router from '@/router'

/** 从业务单据打开历程链（PUR-HIST-NET-01） */
export async function openPurchaseHistory(docType: string, docId: string | undefined | null) {
  if (!docId) {
    ElMessage.warning('请先保存单据')
    return
  }
  try {
    const { data } = await http.get('/purchase/history/resolve', {
      params: { docType, docId }
    })
    const body = (data?.data ?? data) as Record<string, unknown>
    if (!body?.has_chain || !body.chain_id) {
      ElMessage.warning('本单尚未挂业务链，请先保存并确保写入链号后再查看历程')
      return
    }
    await router.push({
      path: '/purchase/history/chain',
      query: {
        chainId: String(body.chain_id),
        highlight: body.highlight_node_id ? String(body.highlight_node_id) : undefined,
        docType,
        docId: String(docId)
      }
    })
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '打开历程失败')
  }
}

export async function openPurchaseNetwork(opts: {
  chainId?: string
  deviceId?: string
  docType?: string
  docId?: string
}) {
  await router.push({
    path: '/purchase/history/network',
    query: {
      chainId: opts.chainId,
      deviceId: opts.deviceId,
      docType: opts.docType,
      docId: opts.docId
    }
  })
}

/** PUR-HIST-NET-01 §6：任意对象聚焦 → 关联链 + 泳道 */
export async function openPurchaseFocus(opts: {
  nodeType?: string
  nodeId: string
  prefer?: 'network' | 'lattice'
}) {
  const prefer = opts.prefer || 'network'
  const path = prefer === 'lattice' ? '/purchase/history/lattice' : '/purchase/history/network'
  let chainId: string | undefined
  let deviceId: string | undefined
  const nid = opts.nodeId
  if (nid.startsWith('device:')) {
    deviceId = nid.slice('device:'.length)
  } else if (opts.nodeType === 'device' || opts.nodeType === 'medical_device') {
    deviceId = nid.includes(':') ? nid.split(':').pop() : nid
  }
  try {
    if (!deviceId && opts.nodeType && !nid.includes(':')) {
      const { data } = await http.get('/purchase/history/resolve', {
        params: { docType: opts.nodeType, docId: nid }
      })
      const body = (data?.data ?? data) as Record<string, unknown>
      if (body?.chain_id) chainId = String(body.chain_id)
    } else if (deviceId) {
      const { data } = await http.get('/purchase/history/resolve', {
        params: { docType: 'device', docId: deviceId }
      })
      const body = (data?.data ?? data) as Record<string, unknown>
      if (body?.chain_id) chainId = String(body.chain_id)
    }
  } catch {
    // ignore — focus API 仍可直接打开
  }
  await router.push({
    path,
    query: {
      chainId,
      deviceId,
      focus: opts.nodeId,
      focusType: opts.nodeType
    }
  })
}
