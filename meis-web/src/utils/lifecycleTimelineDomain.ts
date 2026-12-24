/** AST-LC-TIMELINE-02：采购历程 / 院内生命周期分界（交接=入库完成） */

export type LifecycleTimelineDomain = 'purchase' | 'hospital'

const HOSPITAL_STAGES = new Set([
  'repair',
  'maintain',
  'inspect',
  'pm',
  'metrology',
  'loan',
  'inventory',
  'adverse',
  'scrap',
  'in_use',
  'issue',
  'transfer',
  'stock_return',
  'goods_return',
  'ownership',
  'warranty'
])

export function isEntryHandoff(n: Record<string, unknown>): boolean {
  const stage = String(n.stage || '')
  const table = String(n.refTable || '')
  const no = String(n.bizNo || '')
  return stage === 'entry' || table === 'device_entry' || no.startsWith('EN-')
}

export function isLifecycleLinkNoise(n: Record<string, unknown>): boolean {
  const stage = String(n.stage || '')
  const table = String(n.refTable || '')
  if (stage === 'link' || table === 'purchase_biz_chain' || table === 'device_lifecycle_link') return true
  if (table === 'purchase_biz_attempt' && !n.title && !n.bizNo) return true
  return false
}

/** 院内域（含入库交接锚点、出库、质保、运维处置） */
export function isHospitalDomainNode(n: Record<string, unknown>): boolean {
  if (isEntryHandoff(n)) return true
  const stage = String(n.stage || '')
  const table = String(n.refTable || '')
  const no = String(n.bizNo || '')
  if (HOSPITAL_STAGES.has(stage)) return true
  if (table === 'device_outbound' || no.startsWith('OB-')) return true
  if (table === 'asset_transfer' || table === 'device_return' || table === 'device_goods_return') return true
  if (table === 'device_ownership_period') return true
  if (table.startsWith('device_scrap') || table.includes('maintenance') || table.includes('inspect')) return true
  if (table.includes('repair') || table.includes('metrology') || table.includes('loan')) return true
  if (table.includes('shared_device_return')) return true
  if (table.includes('inventory') || table.includes('adverse')) return true
  return false
}

/** 采购域（含入库交接锚点；不含院内运维） */
export function isPurchaseDomainNode(n: Record<string, unknown>): boolean {
  if (isLifecycleLinkNoise(n)) return false
  if (isEntryHandoff(n)) return true
  if (isHospitalDomainNode(n) && !isEntryHandoff(n)) return false
  return true
}

export function filterLifecycleNodes(
  nodes: Record<string, unknown>[],
  domain: LifecycleTimelineDomain
): Record<string, unknown>[] {
  return nodes.filter((n) =>
    domain === 'hospital' ? isHospitalDomainNode(n) : isPurchaseDomainNode(n)
  )
}

export function filterLifecycleEdges(
  edges: Record<string, unknown>[],
  nodes: Record<string, unknown>[]
): Record<string, unknown>[] {
  const keys = new Set(
    nodes
      .map((n) => String(n.nodeKey || n.node_key || ''))
      .filter(Boolean)
  )
  if (!keys.size) return []
  return edges.filter((e) => {
    const from = String(e.fromKey || e.from_key || '')
    const to = String(e.toKey || e.to_key || '')
    return keys.has(from) && keys.has(to)
  })
}

export function lifecycleDomainLabel(domain: LifecycleTimelineDomain): string {
  return domain === 'hospital' ? '生命周期时间轴' : '采购历程时间轴'
}

const EFFECTIVE_ONLY_KEY = 'meis.lc.showEffectivePurchaseOnly'

export function readShowEffectivePurchaseOnly(): boolean {
  return typeof localStorage !== 'undefined' && localStorage.getItem(EFFECTIVE_ONLY_KEY) === '1'
}

export function persistShowEffectivePurchaseOnly(on: boolean) {
  if (typeof localStorage === 'undefined') return
  localStorage.setItem(EFFECTIVE_ONLY_KEY, on ? '1' : '0')
}

function chainNoOf(row: Record<string, unknown>): string {
  return String(row.chainNo || row.chain_no || '').trim()
}

function isPurchaseChainNo(chain: string): boolean {
  return !!chain && !chain.includes(':')
}

function isPlanPrefixNode(n: Record<string, unknown>): boolean {
  const stage = String(n.stage || n.subPhase || n.sub_phase || '')
  return /^(apply_|demand_|engineer_|argumentation|bargain)/.test(stage)
}

/** 本设备已绑定台份所在链为最终生效链。 */
export function effectivePurchaseChainNos(
  unitSlots: Record<string, unknown>[] | null | undefined,
  deviceId: string
): Set<string> {
  const out = new Set<string>()
  for (const slot of unitSlots || []) {
    const status = String(slot.status || '')
    const slotDevice = String(slot.device_id || slot.deviceId || '')
    const chain = chainNoOf(slot)
    if (status === 'bound' && slotDevice === String(deviceId) && isPurchaseChainNo(chain)) {
      out.add(chain)
    }
  }
  return out
}

export function filterEffectivePurchaseNodes(
  nodes: Record<string, unknown>[],
  unitSlots: Record<string, unknown>[] | null | undefined,
  deviceId: string,
  onlyEffective: boolean
): Record<string, unknown>[] {
  if (!onlyEffective) return nodes
  const effective = effectivePurchaseChainNos(unitSlots, deviceId)
  if (!effective.size) return nodes
  const ancestors = new Set<string>()
  for (const n of nodes) {
    const chain = chainNoOf(n)
    if (!effective.has(chain)) continue
    const origin = String(n.originChainNo || n.origin_chain_no || '').trim()
    if (isPurchaseChainNo(origin)) ancestors.add(origin)
  }
  return nodes.filter((n) => {
    const chain = chainNoOf(n)
    if (!isPurchaseChainNo(chain)) return true
    if (effective.has(chain)) return true
    return ancestors.has(chain) && isPlanPrefixNode(n)
  })
}

export function filterEffectiveChainRows<T extends Record<string, unknown>>(
  rows: T[],
  effective: Set<string>,
  onlyEffective: boolean
): T[] {
  if (!onlyEffective || !effective.size) return rows
  return rows.filter((row) => {
    const chain = chainNoOf(row)
    return !isPurchaseChainNo(chain) || effective.has(chain)
  })
}
