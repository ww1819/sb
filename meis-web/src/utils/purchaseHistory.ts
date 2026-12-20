import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import router from '@/router'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const UUID_RE = /^[0-9a-fA-F-]{36}$/

const STAGE_STATUS_DICT: Record<string, string> = {
  apply: 'approval_status',
  plan: 'approval_status',
  purchase_plan: 'approval_status',
  package: 'package_lock_status',
  bid: 'bid_publish_status',
  bidding: 'bid_publish_status',
  contract: 'contract_effect_status',
  acceptance: 'acceptance_close_status',
  pre_ledger: 'convert_status',
  pre_device: 'convert_status',
  entry: 'entry_status'
}

const EXTRA_STATUS_DICTS = ['doc_event_type', 'entry_status', 'lifecycle_result', 'convert_status', 'purchase_phase']

function hasChinese(text: string) {
  return /[\u4e00-\u9fff]/.test(text)
}

function lookupDict(dictType: string, raw: string) {
  const labeled = resolveCodedLabel({ dictType, value: raw })
  if (labeled && labeled !== raw && !labeled.startsWith('未知(')) return labeled
  if (labeled && hasChinese(labeled)) return labeled
  return ''
}

/** 历程单据状态：按阶段字典转中文，禁止裸码直出 */
export function historyStatusLabel(stage: unknown, code: unknown, fallbackLabel?: unknown) {
  const fallback = fallbackLabel == null ? '' : String(fallbackLabel).trim()
  if (fallback && hasChinese(fallback)) return fallback
  const raw = code == null ? '' : String(code).trim()
  if (!raw) return fallback || '—'
  const dictType = STAGE_STATUS_DICT[String(stage || '')]
  if (dictType) {
    const labeled = lookupDict(dictType, raw)
    if (labeled) return labeled
  }
  for (const dt of [...Object.values(STAGE_STATUS_DICT), ...EXTRA_STATUS_DICTS]) {
    const labeled = lookupDict(dt, raw)
    if (labeled) return labeled
  }
  const guessed = resolveCodedLabel({ value: raw })
  if (guessed && !guessed.startsWith('未知(')) return guessed
  return fallback || guessed
}

/** 历程事件类型：优先中文标签，禁止 draft/resubmit 等裸码 */
export function historyEventLabel(code: unknown, fallbackLabel?: unknown) {
  const fallback = fallbackLabel == null ? '' : String(fallbackLabel).trim()
  if (fallback && hasChinese(fallback)) return fallback
  const raw = String(code ?? fallback ?? '').trim()
  if (!raw) return '—'
  if (hasChinese(raw)) return raw
  const fromEvent = lookupDict('doc_event_type', raw)
  if (fromEvent) return fromEvent
  return historyStatusLabel('', raw, fallback)
}

export type HistoryLocateHit = {
  chainId: string
  autoExpandSlotId: string
}

export async function locatePurchaseHistory(raw: string): Promise<HistoryLocateHit | null> {
  const kw = raw.trim()
  if (!kw) return null
  if (UUID_RE.test(kw)) return { chainId: kw, autoExpandSlotId: '' }
  try {
    const { data } = await http.get('/purchase/history/locate', { params: { keyword: kw } })
    const body = (data?.data ?? data) as Record<string, unknown>
    if (body?.need_choose && Array.isArray(body.matches) && body.matches.length > 1) {
      const picked = await chooseSlotMatch(body.matches as Record<string, unknown>[])
      if (!picked) return null
      return {
        chainId: String(picked.chain_id || body.chain_id || ''),
        autoExpandSlotId: picked.id ? String(picked.id) : ''
      }
    }
    if (body?.chain_id) {
      return {
        chainId: String(body.chain_id),
        autoExpandSlotId: body.auto_expand_slot_id ? String(body.auto_expand_slot_id) : ''
      }
    }
  } catch {
    // 定位失败时再按采购过程编号检索
  }
  const { data } = await http.get('/purchase/biz-chain/page', {
    params: { page: 1, size: 5, keyword: kw }
  })
  const records = (data?.data?.records ?? data?.data ?? []) as Record<string, unknown>[]
  const hit = records.find((r) => String(r.chain_no || '') === kw) || records[0]
  return hit?.id ? { chainId: String(hit.id), autoExpandSlotId: '' } : null
}

async function chooseSlotMatch(matches: Record<string, unknown>[]) {
  const lines = matches.map((m, i) => {
    const slot = String(m.slot_no || '—')
    const sn = String(m.serial_number || '—')
    const code = String(m.device_code || m.pre_no || '—')
    const chain = String(m.chain_no || '—')
    return `${i + 1}. ${slot}　序列号 ${sn}　${code}　过程 ${chain}`
  })
  try {
    const { value } = await ElMessageBox.prompt(
      `同一序列号对应多台，请选择：\n${lines.join('\n')}`,
      '选择台份',
      {
        inputPlaceholder: '输入序号',
        inputPattern: /^[1-9]\d*$/,
        inputErrorMessage: '请输入列表中的序号',
        confirmButtonText: '打开',
        cancelButtonText: '取消'
      }
    )
    const idx = Number(value) - 1
    return matches[idx] || null
  } catch {
    return null
  }
}

export async function resolveBizChainId(raw: string): Promise<string | null> {
  const hit = await locatePurchaseHistory(raw)
  return hit?.chainId || null
}

export async function resolveDeviceId(raw: string): Promise<string | null> {
  const kw = raw.trim()
  if (!kw) return null
  if (UUID_RE.test(kw)) return kw
  try {
    const { data } = await http.get(`/asset/device/by-code/${encodeURIComponent(kw)}`)
    const row = (data?.data ?? data) as Record<string, unknown>
    if (row?.id) return String(row.id)
  } catch {
    // 编码未命中时再按关键词搜
  }
  const { data } = await http.get('/asset/device/page', {
    params: { page: 1, size: 5, keyword: kw }
  })
  const records = (data?.data?.records ?? data?.data ?? []) as Record<string, unknown>[]
  const hit =
    records.find((r) => String(r.device_code || '') === kw || String(r.serial_number || '') === kw) ||
    records[0]
  return hit?.id ? String(hit.id) : null
}

export function historyNodeLabel(n: Record<string, unknown> | null | undefined) {
  if (!n) return '—'
  if (String(n.node_type || '') === 'event') {
    return historyEventLabel(n.event_type || n.status_code, n.label)
  }
  const lab = String(n.label || n.doc_no || '').trim()
  return lab || '—'
}

const HISTORY_NODE_TYPE_LABEL: Record<string, string> = {
  chain: '采购过程',
  attempt: '招标轮次',
  doc: '单据',
  doc_item: '明细',
  split_line: '拆分行',
  device: '台账设备',
  slot: '台份',
  event: '事件',
  party_person: '人员',
  party_supplier: '供应商',
  party_manufacturer: '厂家'
}

export function historyNodeTypeLabel(nodeType: unknown) {
  const key = String(nodeType || '')
  return HISTORY_NODE_TYPE_LABEL[key] || '对象'
}

export type LatticeNodeCaption = {
  typeLabel: string
  name: string
  chainNo: string
}

function chainNoOf(n: Record<string, unknown> | undefined) {
  if (!n) return ''
  const direct = String(n.chain_no || '').trim()
  if (direct) return direct
  if (String(n.node_type || '') === 'chain') {
    const lab = String(n.label || '').trim()
    const token = lab.split(/\s+/)[0] || ''
    return token
  }
  return ''
}

/** 沿图边找所属历程链，不按画面位置猜 */
export function latticeNodeChainNos(
  node: Record<string, unknown> | null | undefined,
  nodes?: Record<string, unknown>[] | null,
  edges?: Record<string, unknown>[] | null
) {
  const own = chainNoOf(node || undefined)
  if (own && String(node?.node_type || '') !== 'device') return [own]
  const list = nodes || []
  const byId = new Map(list.map((n) => [String(n.id), n]))
  const chainId = String(node?.chain_id || '').trim()
  if (chainId) {
    const hit = list.find(
      (n) => String(n.node_type || '') === 'chain' && (String(n.chain_id || '') === chainId || String(n.id) === `chain:${chainId}`)
    )
    const no = chainNoOf(hit)
    if (no) return [no]
  }
  const belong = new Set(['belongs_chain', 'device_link', 'contains'])
  const adj = new Map<string, string[]>()
  for (const e of edges || []) {
    const kind = String(e.edge_type || e.type || '')
    if (!belong.has(kind) && String(node?.node_type || '') !== 'device') continue
    if (String(node?.node_type || '') === 'device' && kind && kind !== 'device_link' && kind !== 'belongs_chain') continue
    const a = String(e.from || '')
    const b = String(e.to || '')
    if (!a || !b) continue
    if (!adj.has(a)) adj.set(a, [])
    if (!adj.has(b)) adj.set(b, [])
    adj.get(a)!.push(b)
    adj.get(b)!.push(a)
  }
  const start = String(node?.id || '')
  const found = new Set<string>()
  if (own) found.add(own)
  if (start) {
    const seen = new Set<string>([start])
    const q = [start]
    while (q.length) {
      const cur = q.shift() as string
      for (const nxt of adj.get(cur) || []) {
        if (seen.has(nxt)) continue
        seen.add(nxt)
        const hit = byId.get(nxt)
        const no = chainNoOf(hit)
        if (no) found.add(no)
        if (String(hit?.node_type || '') !== 'chain') q.push(nxt)
      }
    }
  }
  return [...found]
}

/** AST-LC-PUR-LATTICE-LABEL-01：立体节点标注，只读图字段，不按位置猜归属 */
export function latticeNodeCaption(
  n: Record<string, unknown> | null | undefined,
  nodes?: Record<string, unknown>[] | null,
  edges?: Record<string, unknown>[] | null
): LatticeNodeCaption {
  if (!n) return { typeLabel: '对象', name: '—', chainNo: '—' }
  const chains = latticeNodeChainNos(n, nodes, edges)
  return {
    typeLabel: historyNodeTypeLabel(n.node_type),
    name: historyNodeLabel(n),
    chainNo: chains.length ? chains.join('、') : '—'
  }
}

export function historyOrphanHint(hint: unknown) {
  const s = hint == null ? '' : String(hint).trim()
  if (!s) return ''
  if (s.includes('连通分量')) return '有互相独立的过程块，可能有未接上的单据'
  return s
}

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
      ElMessage.warning('本单尚未关联采购过程，请先保存后再查看历程')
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
