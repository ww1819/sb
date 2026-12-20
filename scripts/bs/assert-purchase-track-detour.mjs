/** AST-LC-PUR-TRACK-DETOUR-01：上中下轨道消交叉，剩余交叉绕开，不画跳点。 */

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import {
  detourLaterCrossings,
  fanThenParallel,
  separateParallelTracks
} from '../../meis-web/src/utils/purchaseTimelineRoute.ts'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const timeline = fs.readFileSync(
  path.join(root, 'meis-web/src/components/purchase/PurchaseHistoryFreezeTimeline.vue'),
  'utf8'
)
const panel = fs.readFileSync(
  path.join(root, 'meis-web/src/components/asset/tabs/DeviceLifecyclePanel.vue'),
  'utf8'
)
const routeSrc = fs.readFileSync(
  path.join(root, 'meis-web/src/utils/purchaseTimelineRoute.ts'),
  'utf8'
)

let failed = 0
function check(name, ok) {
  if (!ok) {
    failed += 1
    console.error('FAIL', name)
  }
}

function route(fromId, toId, x1, y1, x2, y2, chainIndex, laterKey) {
  return {
    pts: fanThenParallel(x1, y1, x2, y2),
    fromId,
    toId,
    chainIndex,
    laterKey,
    x1,
    y1,
    x2,
    y2
  }
}

function hits(a, b) {
  const out = []
  for (let i = 0; i < a.pts.length - 1; i++) {
    for (let j = 0; j < b.pts.length - 1; j++) {
      const A = a.pts[i]
      const B = a.pts[i + 1]
      const C = b.pts[j]
      const D = b.pts[j + 1]
      const rX = B.x - A.x
      const rY = B.y - A.y
      const sX = D.x - C.x
      const sY = D.y - C.y
      const den = rX * sY - rY * sX
      if (Math.abs(den) < 1e-8) continue
      const t = ((C.x - A.x) * sY - (C.y - A.y) * sX) / den
      const u = ((C.x - A.x) * rY - (C.y - A.y) * rX) / den
      if (t > 0.02 && t < 0.98 && u > 0.02 && u < 0.98) out.push({ x: A.x + t * rX, y: A.y + t * rY })
    }
  }
  return out
}

function cruiseY(pts) {
  let best = null
  for (let i = 0; i < pts.length - 1; i++) {
    if (Math.abs(pts[i].y - pts[i + 1].y) < 1.2 && Math.abs(pts[i].x - pts[i + 1].x) > 16) {
      const len = Math.abs(pts[i].x - pts[i + 1].x)
      if (!best || len > best.len) best = { y: pts[i].y, len }
    }
  }
  return best ? best.y : pts[0]?.y
}

const bargain = route('bargain', 'pack', 2958.6, 1048.6, 5224, 1132, 1, 0)
const apply = route('apply', 'pack', 2142.4, 589, 5224, 1132, 1, -1)
const oldlock = route('old-lock', 'pack', 3611.8, 1251.2, 5224, 1132, 1, -1)
const routed = detourLaterCrossings(separateParallelTracks([bargain, apply, oldlock]))
const afterBargain = routed.find((r) => r.fromId === 'bargain')
const afterApply = routed.find((r) => r.fromId === 'apply')
const afterOld = routed.find((r) => r.fromId === 'old-lock')
const yBargain = cruiseY(afterBargain.pts)
const yApply = cruiseY(afterApply.pts)
const yOld = cruiseY(afterOld.pts)

check('three incoming routes kept', !!afterBargain && !!afterApply && !!afterOld)
check('upper start takes upper track', yApply < yBargain)
check('lower start takes lower track', yOld > yBargain)
check('tracks stay parallel apart', Math.abs(yApply - yBargain) > 6 && Math.abs(yOld - yBargain) > 6)
check(
  'demo incoming lines no longer cross',
  hits(afterBargain, afterApply).length === 0 &&
    hits(afterBargain, afterOld).length === 0 &&
    hits(afterApply, afterOld).length === 0
)
check(
  'no hop bump on demo routes',
  afterBargain.pts.length <= 5 && afterApply.pts.length <= 6 && afterOld.pts.length <= 6
)
check(
  'lines still join at dest height',
  afterBargain.pts[afterBargain.pts.length - 1].y === 1132 &&
    afterApply.pts[afterApply.pts.length - 1].y === 1132 &&
    afterOld.pts[afterOld.pts.length - 1].y === 1132
)

const early = {
  pts: [
    { x: 0, y: 40 },
    { x: 100, y: 40 }
  ],
  fromId: 'a1',
  toId: 'a2',
  chainIndex: 0,
  laterKey: 0,
  x1: 0,
  y1: 40,
  x2: 100,
  y2: 40
}
const lateCross = {
  pts: [
    { x: 50, y: 0 },
    { x: 50, y: 80 }
  ],
  fromId: 'b1',
  toId: 'b2',
  chainIndex: 1,
  laterKey: 0,
  x1: 50,
  y1: 0,
  x2: 50,
  y2: 80
}
const detoured = detourLaterCrossings([early, lateCross])
const lateAfter = detoured.find((r) => r.fromId === 'b1')
check('remaining crossing detours later line', !!lateAfter && lateAfter.pts.length > 2)
check('detour removes the crossing', hits(detoured[0], detoured[1]).length === 0)

check('route source detours instead of hopping timeline', routeSrc.includes('detourLaterCrossings') && routeSrc.includes('cruiseCandidates'))
check(
  'timeline uses corridor then detour after separate',
  timeline.includes('detourLaterCrossings(corridorLongSpanRoutes(separateParallelTracks(fanRoutes), occupied))')
)
check('timeline no longer hops', !timeline.includes('hopLaterCrossings('))
check('timeline still default', panel.includes("purchaseViewMode = ref<'timeline' | 'sandbox' | 'matrix' | 'lattice'>('timeline')"))

if (failed) {
  console.error(`track-detour asserts failed: ${failed}`)
  process.exit(1)
}
console.log('track-detour asserts passed: 14')
