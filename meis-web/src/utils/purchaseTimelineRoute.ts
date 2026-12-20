/** AST-LC-PUR-FAN-HOP-01 / PARALLEL-01 / TRACK-DETOUR-01 / INTERACT-01：射线平行、上中下轨道、交叉绕开、长跨段走廊。 */

export type RoutePt = { x: number; y: number }

export type PurchasePolyRoute = {
  pts: RoutePt[]
  fromId: string
  toId: string
  chainIndex: number
  laterKey: number
  x1?: number
  y1?: number
  x2?: number
  y2?: number
}

const START_CLEAR = 9
const END_CLEAR = 13
const FAN_SPAN = 28
const HOP_HALF = 7
const HOP_H = 8
const EPS = 0.02
const TRACK_GAP = 12
const OVERLAP_Y = 4
const OVERLAP_X = 16
const JOIN_NEAR = 36
const JOIN_CLEAR = 56
const DETOUR_GAP = 12
const NODE_ROW_CLEAR = 28

export type OccupiedNode = { id: string; x: number; y: number }

function round1(n: number) {
  return Math.round(n * 10) / 10
}

function dist(a: RoutePt, b: RoutePt) {
  return Math.hypot(b.x - a.x, b.y - a.y)
}

function trimToward(x1: number, y1: number, x2: number, y2: number, clear: number): RoutePt {
  const dx = x2 - x1
  const dy = y2 - y1
  const len = Math.hypot(dx, dy) || 1
  const t = Math.min(clear, len * 0.42) / len
  return { x: x1 + dx * t, y: y1 + dy * t }
}

function pushPt(pts: RoutePt[], p: RoutePt) {
  const last = pts[pts.length - 1]
  if (last && dist(last, p) < 0.4) return
  pts.push(p)
}

/** 同高走直线；高度不同则先斜向射出，再沿时间轴平行接到终点。 */
export function fanThenParallel(
  x1: number,
  y1: number,
  x2: number,
  y2: number,
  opts?: { startClear?: number; endClear?: number; fanSpan?: number; cruiseY?: number }
): RoutePt[] {
  const startClear = opts?.startClear ?? START_CLEAR
  const endClear = opts?.endClear ?? END_CLEAR
  const fanSpan = opts?.fanSpan ?? FAN_SPAN
  const cruiseY = opts?.cruiseY ?? y2
  const dir = x2 >= x1 ? 1 : -1
  const pts: RoutePt[] = []

  if (Math.abs(y2 - y1) < 1 && Math.abs(cruiseY - y1) < 1) {
    const len = Math.abs(x2 - x1) || 1
    const sc = Math.min(startClear, len * 0.42)
    const ec = Math.min(endClear, len * 0.42)
    pushPt(pts, { x: x1 + dir * sc, y: y1 })
    pushPt(pts, { x: x2 - dir * ec, y: y2 })
    return pts
  }

  const span = Math.min(fanSpan, Math.max(14, Math.abs(x2 - x1) * 0.32))
  let bendX =
    dir > 0
      ? Math.min(x1 + span, x1 + Math.abs(x2 - x1) * 0.45)
      : Math.max(x1 - span, x1 - Math.abs(x2 - x1) * 0.45)
  if (dir > 0) bendX = Math.min(Math.max(bendX, x1 + 8), x2 - endClear - 4)
  else bendX = Math.max(Math.min(bendX, x1 - 8), x2 + endClear + 4)

  const start = trimToward(x1, y1, bendX, cruiseY, startClear)
  const end = { x: x2 - dir * Math.min(endClear, Math.abs(x2 - bendX) * 0.42 || endClear), y: y2 }
  pushPt(pts, start)
  pushPt(pts, { x: bendX, y: cruiseY })

  if (Math.abs(cruiseY - y2) >= 1) {
    const joinX =
      dir > 0
        ? Math.max(bendX + 8, end.x - JOIN_NEAR)
        : Math.min(bendX - 8, end.x + JOIN_NEAR)
    pushPt(pts, { x: joinX, y: cruiseY })
    pushPt(pts, { x: joinX, y: y2 })
  }
  pushPt(pts, end)
  return pts
}

export function polylinePath(pts: RoutePt[]): string {
  if (!pts.length) return ''
  return pts.map((p, i) => `${i ? 'L' : 'M'} ${round1(p.x)} ${round1(p.y)}`).join(' ')
}

export function sharesRouteNode(a: PurchasePolyRoute, b: PurchasePolyRoute) {
  return a.fromId === b.fromId || a.fromId === b.toId || a.toId === b.fromId || a.toId === b.toId
}

type HorizSeg = { y: number; x1: number; x2: number }

function horizSegs(pts: RoutePt[]): HorizSeg[] {
  const segs: HorizSeg[] = []
  for (let i = 0; i < pts.length - 1; i++) {
    const a = pts[i]
    const b = pts[i + 1]
    if (Math.abs(a.y - b.y) > 1.2) continue
    if (Math.abs(a.x - b.x) < 8) continue
    segs.push({ y: a.y, x1: Math.min(a.x, b.x), x2: Math.max(a.x, b.x) })
  }
  return segs
}

function overlapLen(a: HorizSeg, b: HorizSeg) {
  if (Math.abs(a.y - b.y) > OVERLAP_Y) return 0
  return Math.min(a.x2, b.x2) - Math.max(a.x1, b.x1)
}

function sameChainContinue(a: PurchasePolyRoute, b: PurchasePolyRoute) {
  return a.chainIndex === b.chainIndex && a.laterKey >= 0 && b.laterKey >= 0 && (a.toId === b.fromId || b.toId === a.fromId)
}

function tracksConflict(a: PurchasePolyRoute, b: PurchasePolyRoute) {
  for (const sa of horizSegs(a.pts)) {
    for (const sb of horizSegs(b.pts)) {
      const ov = overlapLen(sa, sb)
      if (ov <= OVERLAP_X) continue
      if (sameChainContinue(a, b) && ov <= JOIN_NEAR) continue
      if (sharesRouteNode(a, b) && ov <= JOIN_NEAR) continue
      return true
    }
  }
  return false
}

function routeRank(a: PurchasePolyRoute, b: PurchasePolyRoute) {
  const overlayA = a.laterKey < 0 ? 1 : 0
  const overlayB = b.laterKey < 0 ? 1 : 0
  return a.chainIndex - b.chainIndex || overlayA - overlayB || a.laterKey - b.laterKey || a.fromId.localeCompare(b.fromId)
}

function rebuildRoute<T extends PurchasePolyRoute>(route: T, cruiseY: number): T {
  if (route.x1 == null || route.y1 == null || route.x2 == null || route.y2 == null) return route
  return {
    ...route,
    pts: fanThenParallel(route.x1, route.y1, route.x2, route.y2, { cruiseY })
  }
}

function cruiseOf(route: PurchasePolyRoute) {
  const segs = horizSegs(route.pts)
  if (!segs.length) return route.y2 ?? route.pts[0]?.y ?? 0
  return segs.reduce((best, s) => (s.x2 - s.x1 > best.x2 - best.x1 ? s : best), segs[0]).y
}

function cruiseCandidates(route: PurchasePolyRoute, gap: number) {
  const base = route.y2 ?? cruiseOf(route)
  const y1 = route.y1 ?? base
  const ys = [base]
  const ups: number[] = []
  const downs: number[] = []
  for (let step = 1; step <= 10; step++) {
    ups.push(base - step * gap)
    downs.push(base + step * gap)
  }
  if (y1 > base + 1) ys.push(...downs, ...ups)
  else if (y1 < base - 1) ys.push(...ups, ...downs)
  else ys.push(...downs, ...ups)
  return ys
}

function isJoinHit(a: PurchasePolyRoute, b: PurchasePolyRoute, p: RoutePt) {
  if (!sharesRouteNode(a, b)) return false
  const nodes = sharedNodePoints(a, b)
  if (!nodes.length) return true
  return nodes.some((n) => dist(p, n) <= JOIN_CLEAR)
}

function forbiddenCrossings(a: PurchasePolyRoute, b: PurchasePolyRoute) {
  const hits: RoutePt[] = []
  for (let i = 0; i < a.pts.length - 1; i++) {
    for (let j = 0; j < b.pts.length - 1; j++) {
      const hit = segmentHit(a.pts[i], a.pts[i + 1], b.pts[j], b.pts[j + 1])
      if (!hit) continue
      if (isJoinHit(a, b, hit.p)) continue
      hits.push(hit.p)
    }
  }
  return hits
}

function routeConflicts(a: PurchasePolyRoute, b: PurchasePolyRoute) {
  return tracksConflict(a, b) || forbiddenCrossings(a, b).length > 0
}

/** 非共用阶段的重合横段改走平行轨道；按起点上下侧分配轨道，避免可消除的交叉。 */
export function separateParallelTracks<T extends PurchasePolyRoute>(routes: T[], gap = TRACK_GAP): T[] {
  const ranked = routes
    .map((r) => ({
      ...r,
      pts: r.pts.map((p) => ({ x: p.x, y: p.y }))
    }))
    .sort(routeRank)
  const placed: T[] = []
  for (const route of ranked) {
    let next = route
    for (const cruiseY of cruiseCandidates(route, gap)) {
      const cand = Math.abs(cruiseY - (route.y2 ?? cruiseY)) < 0.2 ? route : rebuildRoute(route, cruiseY)
      if (!placed.some((p) => routeConflicts(cand, p))) {
        next = cand
        break
      }
      next = cand
    }
    placed.push(next)
  }
  return placed
}

function segmentHit(a: RoutePt, b: RoutePt, c: RoutePt, d: RoutePt): { p: RoutePt; t: number } | null {
  const rX = b.x - a.x
  const rY = b.y - a.y
  const sX = d.x - c.x
  const sY = d.y - c.y
  const den = rX * sY - rY * sX
  if (Math.abs(den) < 1e-8) return null
  const qX = c.x - a.x
  const qY = c.y - a.y
  const t = (qX * sY - qY * sX) / den
  const u = (qX * rY - qY * rX) / den
  if (t <= EPS || t >= 1 - EPS || u <= EPS || u >= 1 - EPS) return null
  return { p: { x: a.x + t * rX, y: a.y + t * rY }, t }
}

function insertHop(pts: RoutePt[], i: number, p: RoutePt, hopH: number) {
  const a = pts[i]
  const b = pts[i + 1]
  if (!a || !b) return false
  const len = dist(a, b)
  if (len < 8) return false
  const ux = (b.x - a.x) / len
  const uy = (b.y - a.y) / len
  const t = (p.x - a.x) * ux + (p.y - a.y) * uy
  const half = Math.min(HOP_HALF, t - 1.2, len - t - 1.2)
  if (half < 3) return false
  let nx = -uy
  let ny = ux
  if (ny > 0 || (Math.abs(ny) < 1e-6 && nx < 0)) {
    nx = -nx
    ny = -ny
  }
  const p1 = { x: p.x - ux * half, y: p.y - uy * half }
  const p2 = { x: p.x + ux * half, y: p.y + uy * half }
  const h1 = { x: p1.x + nx * hopH, y: p1.y + ny * hopH }
  const h2 = { x: p2.x + nx * hopH, y: p2.y + ny * hopH }
  pts.splice(i + 1, 0, p1, h1, h2, p2)
  return true
}

function sharedNodePoints(a: PurchasePolyRoute, b: PurchasePolyRoute): RoutePt[] {
  const pts: RoutePt[] = []
  const take = (route: PurchasePolyRoute, id: string) => {
    if (route.fromId === id && route.x1 != null && route.y1 != null) pts.push({ x: route.x1, y: route.y1 })
    if (route.toId === id && route.x2 != null && route.y2 != null) pts.push({ x: route.x2, y: route.y2 })
  }
  for (const id of [a.fromId, a.toId]) {
    if (id !== b.fromId && id !== b.toId) continue
    take(a, id)
    take(b, id)
  }
  return pts
}

function hopAllowed(late: PurchasePolyRoute, early: PurchasePolyRoute, p: RoutePt) {
  if (!sharesRouteNode(late, early)) return true
  const nodes = sharedNodePoints(late, early)
  if (!nodes.length) return false
  return nodes.every((n) => Math.hypot(p.x - n.x, p.y - n.y) > JOIN_CLEAR)
}

type HopMark = { late: PurchasePolyRoute; early: PurchasePolyRoute; p: RoutePt }

function alreadyHopped(marks: HopMark[], late: PurchasePolyRoute, early: PurchasePolyRoute, p: RoutePt, hopH: number) {
  const clear = HOP_HALF * 2 + hopH
  return marks.some((m) => m.late === late && m.early === early && dist(m.p, p) <= clear)
}

function firstCrossing(
  late: PurchasePolyRoute,
  early: PurchasePolyRoute,
  marks: HopMark[],
  hopH: number
) {
  for (let i = 0; i < late.pts.length - 1; i++) {
    for (let j = 0; j < early.pts.length - 1; j++) {
      const hit = segmentHit(late.pts[i], late.pts[i + 1], early.pts[j], early.pts[j + 1])
      if (!hit) continue
      if (!hopAllowed(late, early, hit.p)) continue
      if (alreadyHopped(marks, late, early, hit.p, hopH)) continue
      return { i, p: hit.p }
    }
  }
  return null
}

/** 后来的线在相交处弯折跳开；共用节点只在节点附近汇合，沿途交叉仍跳。 */
export function hopLaterCrossings<T extends PurchasePolyRoute>(routes: T[], hopH = HOP_H): T[] {
  const out = routes.map((r) => ({
    ...r,
    pts: r.pts.map((p) => ({ x: p.x, y: p.y }))
  }))
  const ranked = [...out].sort(
    (a, b) => a.chainIndex - b.chainIndex || a.laterKey - b.laterKey || a.fromId.localeCompare(b.fromId)
  )
  const marks: HopMark[] = []
  for (let pass = 0; pass < 48; pass++) {
    let changed = false
    for (let li = 0; li < ranked.length; li++) {
      for (let ei = 0; ei < li; ei++) {
        const late = ranked[li]
        const early = ranked[ei]
        const hit = firstCrossing(late, early, marks, hopH)
        if (!hit) continue
        if (insertHop(late.pts, hit.i, hit.p, hopH)) {
          marks.push({ late, early, p: hit.p })
          changed = true
        }
      }
    }
    if (!changed) break
  }
  return out
}

function firstForbiddenCrossing(late: PurchasePolyRoute, early: PurchasePolyRoute) {
  for (let i = 0; i < late.pts.length - 1; i++) {
    for (let j = 0; j < early.pts.length - 1; j++) {
      const hit = segmentHit(late.pts[i], late.pts[i + 1], early.pts[j], early.pts[j + 1])
      if (!hit) continue
      if (isJoinHit(late, early, hit.p)) continue
      return { i, j, p: hit.p }
    }
  }
  return null
}

function insertDetour(pts: RoutePt[], i: number, earlyA: RoutePt, earlyB: RoutePt, p: RoutePt, gap: number) {
  const a = pts[i]
  const b = pts[i + 1]
  if (!a || !b) return false
  const horiz = Math.abs(earlyA.y - earlyB.y) <= 1.2
  const side = horiz ? ((a.y + b.y) / 2 >= p.y ? 1 : -1) : a.x + b.x >= p.x * 2 ? 1 : -1
  const detour: RoutePt[] = []
  if (horiz) {
    const y = p.y + side * gap
    const x1 = Math.min(earlyA.x, earlyB.x) - gap
    const x2 = Math.max(earlyA.x, earlyB.x) + gap
    const leftFirst = a.x <= b.x
    detour.push({ x: leftFirst ? x1 : x2, y: a.y })
    detour.push({ x: leftFirst ? x1 : x2, y })
    detour.push({ x: leftFirst ? x2 : x1, y })
    detour.push({ x: leftFirst ? x2 : x1, y: b.y })
  } else {
    const x = p.x + side * gap
    const y1 = Math.min(earlyA.y, earlyB.y) - gap
    const y2 = Math.max(earlyA.y, earlyB.y) + gap
    const topFirst = a.y <= b.y
    detour.push({ x: a.x, y: topFirst ? y1 : y2 })
    detour.push({ x, y: topFirst ? y1 : y2 })
    detour.push({ x, y: topFirst ? y2 : y1 })
    detour.push({ x: b.x, y: topFirst ? y2 : y1 })
  }
  const next = pts.slice(0, i + 1)
  for (const pt of detour) pushPt(next, pt)
  for (const pt of pts.slice(i + 1)) pushPt(next, pt)
  if (next.length <= pts.length) return false
  pts.splice(0, pts.length, ...next)
  return true
}

function tryRecruise<T extends PurchasePolyRoute>(late: T, others: T[], gap: number) {
  if (late.x1 == null || late.y1 == null || late.x2 == null || late.y2 == null) return null
  for (const cruiseY of cruiseCandidates(late, gap)) {
    const cand = rebuildRoute(late, cruiseY)
    if (!others.some((p) => p !== late && routeConflicts(cand, p))) return cand
  }
  return null
}

function cruiseHitsForeignRow(route: PurchasePolyRoute, nodes: OccupiedNode[], clear: number) {
  if (route.x1 == null || route.x2 == null) return false
  const cruise = cruiseOf(route)
  const left = Math.min(route.x1, route.x2)
  const right = Math.max(route.x1, route.x2)
  return nodes.some(
    (n) =>
      n.id !== route.fromId &&
      n.id !== route.toId &&
      n.x > left + 8 &&
      n.x < right - 8 &&
      Math.abs(n.y - cruise) < clear
  )
}

/** 申请分出、重组等长跨段线改走独立走廊，横段避开其他阶段节点所在行。 */
export function corridorLongSpanRoutes<T extends PurchasePolyRoute>(
  routes: T[],
  nodes: OccupiedNode[],
  gap = TRACK_GAP,
  clear = NODE_ROW_CLEAR
): T[] {
  return routes.map((route) => {
    if (route.laterKey >= 0) return route
    const others = routes.filter((r) => r !== route)
    const crowded = (cand: T) => cruiseHitsForeignRow(cand, nodes, clear) || others.some((p) => tracksConflict(cand, p))
    if (!crowded(route)) return route
    for (const cruiseY of cruiseCandidates(route, gap)) {
      const cand = rebuildRoute(route, cruiseY)
      if (!crowded(cand)) return cand
    }
    let best = route
    let bestDist = -1
    for (const cruiseY of cruiseCandidates(route, gap)) {
      const cand = rebuildRoute(route, cruiseY)
      const cruise = cruiseOf(cand)
      const left = Math.min(route.x1 ?? 0, route.x2 ?? 0)
      const right = Math.max(route.x1 ?? 0, route.x2 ?? 0)
      let nearest = Infinity
      for (const n of nodes) {
        if (n.id === route.fromId || n.id === route.toId) continue
        if (n.x <= left + 8 || n.x >= right - 8) continue
        nearest = Math.min(nearest, Math.abs(n.y - cruise))
      }
      if (nearest > bestDist && !others.some((p) => tracksConflict(cand, p))) {
        bestDist = nearest
        best = cand
      }
    }
    return best
  })
}

/** 重排后仍交叉时，后来的线改走不相交折线绕开；不画跳点。 */
export function detourLaterCrossings<T extends PurchasePolyRoute>(routes: T[], gap = DETOUR_GAP): T[] {
  const out = routes.map((r) => ({
    ...r,
    pts: r.pts.map((p) => ({ x: p.x, y: p.y }))
  }))
  const ranked = [...out].sort(
    (a, b) => a.chainIndex - b.chainIndex || a.laterKey - b.laterKey || a.fromId.localeCompare(b.fromId)
  )
  for (let pass = 0; pass < 24; pass++) {
    let changed = false
    for (let li = 0; li < ranked.length; li++) {
      for (let ei = 0; ei < li; ei++) {
        const late = ranked[li]
        const early = ranked[ei]
        const hit = firstForbiddenCrossing(late, early)
        if (!hit) continue
        const recruised = tryRecruise(late, ranked, gap)
        if (recruised) {
          late.pts = recruised.pts
          changed = true
          continue
        }
        if (insertDetour(late.pts, hit.i, early.pts[hit.j], early.pts[hit.j + 1], hit.p, gap)) changed = true
      }
    }
    if (!changed) break
  }
  return out
}
