/** AST-LC-PUR-SANDBOX-PLANE-01：节点落平面；分叉先散开再平行；交叉只抬线。 */

import { purchaseOverlayStroke } from '@/utils/purchaseTimelineOverlay'

export type SandboxEvent = Record<string, unknown>

export type SandboxPoint = { x: number; y: number; z: number }

export type SandboxNode = {
  id: string
  x: number
  y: number
  z: number
  laneKey: string
  laneLabel: string
  chainNo: string
  chainIndex: number
  color: number
  raw: SandboxEvent
}

export type SandboxLink = {
  points: SandboxPoint[]
  color: number
  dashed: boolean
  chainIndex: number
  lifted: boolean
}

export type SandboxLayout = {
  nodes: SandboxNode[]
  links: SandboxLink[]
  lanes: { key: string; label: string; y: number }[]
  ticks: { label: string; x: number }[]
  width: number
  depth: number
  liftCount: number
}

const LANE_GAP = 2.4
const X_SPAN = 36
const MIN_GAP = 1.15
const EPS = 1e-4
const SHARED_Y = 0.14
const SPLIT_Y = 0.52
const SLOT_Y = 0.18
const FAN_SPAN = 1.6

type WorkLink = SandboxLink & {
  basePoints: SandboxPoint[]
  fromZ: number
  toZ: number
  baseZ: number
  cruiseZ: number
  laterKey: number
}

function text(v: unknown) {
  return v == null ? '' : String(v)
}

function ts(v: unknown) {
  const n = Date.parse(text(v).replace(' ', 'T'))
  return Number.isFinite(n) ? n : NaN
}

function isPurchaseChain(chain: string) {
  return !!chain && !chain.includes(':')
}

function chainDepth(chain: string, originOf: Map<string, string>) {
  let depth = 0
  let cur = chain
  const seen = new Set<string>()
  while (originOf.get(cur) && !seen.has(cur) && depth < 8) {
    seen.add(cur)
    cur = originOf.get(cur) || ''
    depth += 1
  }
  return depth
}

function identityOf(ev: SandboxEvent) {
  const table = text(ev.refTable || ev.ref_table)
  const id = text(ev.refId || ev.ref_id)
  if (table && id) return `${table}:${id}`
  return ''
}

function isPlanPrefixStage(ev: SandboxEvent) {
  const stage = text(ev.stage || ev.subPhase || ev.sub_phase)
  return /^(apply_|demand_|engineer_|argumentation|bargain)/.test(stage)
}

function laneOf(ev: SandboxEvent) {
  const key = text(ev.subPhase || ev.sub_phase || ev.stage || ev.laneKey || 'other')
  const label = text(ev.stageLabel || ev.stage_label || ev.subPhase || ev.stage || '阶段')
  return { key, label }
}

function nodeColor(ev: SandboxEvent) {
  const r = text(ev.result || ev.phase).toLowerCase()
  if (/fail|reject|流标|驳回|未通过/.test(r) || /失败|驳回|流标/.test(text(ev.title))) return 0xf56c6c
  if (/abort|void|作废|终止|撤回/.test(r)) return 0x909399
  if (/suspend|挂起/.test(r)) return 0xe6a23c
  if (/rollback|repack|回跳|重做/.test(r)) return 0x9b59b6
  if (/progress|doing|进行|继续/.test(r) || text(ev.phase) === 'doing') return 0x409eff
  return 0x67c23a
}

function orient(ax: number, ay: number, bx: number, by: number, cx: number, cy: number) {
  return (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
}

function samePoint(a: SandboxPoint, b: SandboxPoint) {
  return Math.hypot(a.x - b.x, a.y - b.y) < 1e-3
}

function onSegment(p: SandboxPoint, a: SandboxPoint, b: SandboxPoint) {
  if (Math.abs(orient(a.x, a.y, b.x, b.y, p.x, p.y)) > 1e-3) return false
  return (
    p.x >= Math.min(a.x, b.x) - EPS &&
    p.x <= Math.max(a.x, b.x) + EPS &&
    p.y >= Math.min(a.y, b.y) - EPS &&
    p.y <= Math.max(a.y, b.y) + EPS
  )
}

function segmentsCross(a1: SandboxPoint, a2: SandboxPoint, b1: SandboxPoint, b2: SandboxPoint) {
  const o1 = orient(a1.x, a1.y, a2.x, a2.y, b1.x, b1.y)
  const o2 = orient(a1.x, a1.y, a2.x, a2.y, b2.x, b2.y)
  const o3 = orient(b1.x, b1.y, b2.x, b2.y, a1.x, a1.y)
  const o4 = orient(b1.x, b1.y, b2.x, b2.y, a2.x, a2.y)
  if (o1 === 0 || o2 === 0 || o3 === 0 || o4 === 0) return false
  return o1 > 0 !== o2 > 0 && o3 > 0 !== o4 > 0
}

function collinearOverlap(a1: SandboxPoint, a2: SandboxPoint, b1: SandboxPoint, b2: SandboxPoint) {
  if (Math.abs(orient(a1.x, a1.y, a2.x, a2.y, b1.x, b1.y)) > 1e-3) return false
  if (Math.abs(orient(a1.x, a1.y, a2.x, a2.y, b2.x, b2.y)) > 1e-3) return false
  const useX = Math.abs(a2.x - a1.x) >= Math.abs(a2.y - a1.y)
  const aMin = Math.min(useX ? a1.x : a1.y, useX ? a2.x : a2.y)
  const aMax = Math.max(useX ? a1.x : a1.y, useX ? a2.x : a2.y)
  const bMin = Math.min(useX ? b1.x : b1.y, useX ? b2.x : b2.y)
  const bMax = Math.max(useX ? b1.x : b1.y, useX ? b2.x : b2.y)
  return Math.min(aMax, bMax) - Math.max(aMin, bMin) > 0.08
}

function endpointInside(p: SandboxPoint, a: SandboxPoint, b: SandboxPoint) {
  if (samePoint(p, a) || samePoint(p, b)) return false
  return onSegment(p, a, b)
}

export function segmentsConflict(a1: SandboxPoint, a2: SandboxPoint, b1: SandboxPoint, b2: SandboxPoint) {
  if (segmentsCross(a1, a2, b1, b2)) return true
  if (collinearOverlap(a1, a2, b1, b2)) return true
  return endpointInside(a1, b1, b2) || endpointInside(a2, b1, b2) || endpointInside(b1, a1, a2) || endpointInside(b2, a1, a2)
}

function elbow(a: SandboxNode, b: SandboxNode): SandboxPoint[] {
  if (Math.abs(a.y - b.y) < 0.05) {
    return [
      { x: a.x, y: a.y, z: 0 },
      { x: b.x, y: b.y, z: 0 }
    ]
  }
  const dx = b.x - a.x
  if (Math.abs(dx) < 0.05) {
    return [
      { x: a.x, y: a.y, z: 0 },
      { x: b.x, y: b.y, z: 0 }
    ]
  }
  const span = Math.min(FAN_SPAN, Math.max(0.6, Math.abs(dx) * 0.35))
  const bendX = dx > 0
    ? Math.min(a.x + span, (a.x + b.x) / 2)
    : Math.max(a.x - span, (a.x + b.x) / 2)
  return [
    { x: a.x, y: a.y, z: 0 },
    { x: bendX, y: b.y, z: 0 },
    { x: b.x, y: b.y, z: 0 }
  ]
}

function linksConflict(a: WorkLink, b: WorkLink) {
  for (let i = 0; i < a.basePoints.length - 1; i++) {
    for (let j = 0; j < b.basePoints.length - 1; j++) {
      if (segmentsConflict(a.basePoints[i], a.basePoints[i + 1], b.basePoints[j], b.basePoints[j + 1])) {
        return true
      }
    }
  }
  return false
}

function paintLink(link: WorkLink) {
  const pts = link.basePoints
  const cruise = link.cruiseZ
  const painted: SandboxPoint[] = [{ ...pts[0], z: link.fromZ }]
  if (Math.abs(cruise - link.fromZ) > 0.01) painted.push({ ...pts[0], z: cruise })
  for (let i = 1; i < pts.length - 1; i++) painted.push({ ...pts[i], z: cruise })
  const last = pts[pts.length - 1]
  if (Math.abs(cruise - link.toZ) > 0.01) painted.push({ ...last, z: cruise })
  painted.push({ ...last, z: link.toZ })
  link.points = painted
  link.lifted = cruise > link.baseZ + 0.01
}

function separateConflicts(links: WorkLink[]) {
  const ranked = [...links].sort((a, b) => a.chainIndex - b.chainIndex || a.laterKey - b.laterKey)
  for (let pass = 0; pass < 16; pass++) {
    let changed = false
    for (let i = 0; i < ranked.length; i++) {
      for (let j = i + 1; j < ranked.length; j++) {
        const early = ranked[i]
        const late = ranked[j]
        if (!linksConflict(early, late)) continue
        if (late.cruiseZ >= early.cruiseZ + MIN_GAP) continue
        late.cruiseZ = early.cruiseZ + MIN_GAP
        changed = true
      }
    }
    if (!changed) break
  }
}

export function buildPurchaseSandboxLayout(
  events: SandboxEvent[] | null | undefined,
  edges: SandboxEvent[] | null | undefined
): SandboxLayout {
  const list = (events || [])
    .filter((e) => Number.isFinite(ts(e.occurred_at || e.occurredAt)))
    .slice()
    .sort((a, b) => ts(a.occurred_at || a.occurredAt) - ts(b.occurred_at || b.occurredAt))

  const originOf = new Map<string, string>()
  const chainFirst = new Map<string, number>()
  for (const e of list) {
    const chain = text(e.chainNo || e.chain_no)
    if (!isPurchaseChain(chain)) continue
    const t = ts(e.occurred_at || e.occurredAt)
    const prev = chainFirst.get(chain)
    if (prev == null || t < prev) chainFirst.set(chain, t)
    const origin = text(e.originChainNo || e.origin_chain_no)
    if (origin) originOf.set(chain, origin)
  }
  const chainOrder = [...chainFirst.keys()].sort((a, b) => {
    const da = chainDepth(a, originOf)
    const db = chainDepth(b, originOf)
    if (da !== db) return da - db
    return (chainFirst.get(a) || 0) - (chainFirst.get(b) || 0) || a.localeCompare(b)
  })
  const chainIndex = new Map(chainOrder.map((c, i) => [c, i]))

  const laneFirst = new Map<string, { label: string; t: number }>()
  for (const e of list) {
    const lane = laneOf(e)
    const t = ts(e.occurred_at || e.occurredAt)
    const prev = laneFirst.get(lane.key)
    if (!prev || t < prev.t) laneFirst.set(lane.key, { label: lane.label, t })
  }
  const laneKeys = [...laneFirst.keys()].sort(
    (a, b) => (laneFirst.get(a)?.t || 0) - (laneFirst.get(b)?.t || 0) || a.localeCompare(b)
  )
  const laneGap = Math.max(LANE_GAP, 1.3 + Math.max(1, chainOrder.length) * SPLIT_Y)
  const laneY = new Map(laneKeys.map((k, i) => [k, i * laneGap]))
  const lanes = laneKeys.map((k) => ({
    key: k,
    label: laneFirst.get(k)?.label || k,
    y: laneY.get(k) || 0
  }))

  const times = list.map((e) => ts(e.occurred_at || e.occurredAt))
  const tMin = times.length ? Math.min(...times) : 0
  const tMax = times.length ? Math.max(...times) : 1
  const tSpan = Math.max(1, tMax - tMin)
  const xOf = (t: number) => ((t - tMin) / tSpan) * X_SPAN

  const identityChains = new Map<string, Set<string>>()
  for (const e of list) {
    const chain = text(e.chainNo || e.chain_no)
    const identity = identityOf(e)
    if (!isPurchaseChain(chain) || !identity) continue
    if (!identityChains.has(identity)) identityChains.set(identity, new Set())
    identityChains.get(identity)!.add(chain)
  }

  const occupy = new Map<string, number>()
  const nodes: SandboxNode[] = list.map((e, idx) => {
    const lane = laneOf(e)
    const chain = text(e.chainNo || e.chain_no)
    const cIdx = chainIndex.get(chain) ?? 0
    const x = xOf(ts(e.occurred_at || e.occurredAt))
    const shared = (identityChains.get(identityOf(e))?.size || 0) > 1
      || (chainOrder.length > 1 && isPlanPrefixStage(e))
    const slot = `${chain}|${lane.key}|${x.toFixed(2)}`
    const n = occupy.get(slot) || 0
    occupy.set(slot, n + 1)
    const y = (laneY.get(lane.key) || 0) + cIdx * (shared ? SHARED_Y : SPLIT_Y) + n * SLOT_Y
    return {
      id: text(e.nodeKey || e.node_key || e.id || `n-${idx}`),
      x,
      y,
      z: 0,
      laneKey: lane.key,
      laneLabel: lane.label,
      chainNo: chain,
      chainIndex: cIdx,
      color: nodeColor(e),
      raw: e
    }
  })

  const byId = new Map(nodes.map((n) => [n.id, n]))
  const work: WorkLink[] = []
  const byChain = new Map<string, SandboxNode[]>()
  for (const n of nodes) {
    const k = n.chainNo || '_orphan'
    if (!byChain.has(k)) byChain.set(k, [])
    byChain.get(k)!.push(n)
  }
  const pushLink = (a: SandboxNode, b: SandboxNode, color: number, dashed: boolean) => {
    work.push({
      basePoints: elbow(a, b),
      points: [],
      color,
      dashed,
      chainIndex: Math.max(a.chainIndex, b.chainIndex),
      lifted: false,
      fromZ: 0,
      toZ: 0,
      baseZ: 0,
      cruiseZ: 0,
      laterKey: Math.max(a.x, b.x)
    })
  }
  for (const group of byChain.values()) {
    const sorted = [...group].sort((a, b) => a.x - b.x || a.id.localeCompare(b.id))
    for (let i = 0; i < sorted.length - 1; i++) {
      pushLink(sorted[i], sorted[i + 1], sorted[i].color, false)
    }
  }

  for (const edge of edges || []) {
    const a = byId.get(text(edge.fromKey || edge.from_key))
    const b = byId.get(text(edge.toKey || edge.to_key))
    if (!a || !b) continue
    const stroke = purchaseOverlayStroke(text(edge.edgeType || edge.edge_type || 'ref_apply'), {
      domain: 'purchase',
      showCrossDash: false
    })
    if (stroke === 'skip') continue
    pushLink(a, b, stroke === 'solid-new-chain' ? 0x67c23a : 0x64748b, stroke !== 'solid-new-chain')
  }

  separateConflicts(work)
  let liftCount = 0
  for (const link of work) {
    paintLink(link)
    if (link.lifted) liftCount += 1
  }

  const ticks: { label: string; x: number }[] = []
  if (list.length) {
    const marks = [0, 0.5, 1]
    for (const r of marks) {
      const t = tMin + tSpan * r
      const d = new Date(t)
      const label = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
      ticks.push({ label, x: r * X_SPAN })
    }
  }

  return {
    nodes,
    links: work.map(({ points, color, dashed, chainIndex: idx, lifted }) => ({
      points,
      color,
      dashed,
      chainIndex: idx,
      lifted
    })),
    lanes,
    ticks,
    width: X_SPAN,
    depth: Math.max(laneGap, (lanes.length - 1) * laneGap)
      + Math.max(0, chainOrder.length - 1) * SPLIT_Y,
    liftCount
  }
}
