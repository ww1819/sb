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
