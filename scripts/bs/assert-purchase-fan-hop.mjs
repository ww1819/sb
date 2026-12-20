/** AST-LC-PUR-FAN-HOP-01：射线平行散开与后来线电路式跳开。 */

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import {
  fanThenParallel,
  detourLaterCrossings,
  polylinePath,
  sharesRouteNode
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
const sandbox = fs.readFileSync(
  path.join(root, 'meis-web/src/utils/purchaseSandboxLayout.ts'),
  'utf8'
)

let failed = 0
function check(name, ok) {
  if (!ok) {
    failed += 1
    console.error('FAIL', name)
  }
}

const same = fanThenParallel(10, 40, 90, 40)
check('same height two points', same.length === 2)
check('same height stays level', same.every((p) => Math.abs(p.y - 40) < 0.2))

const fan = fanThenParallel(10, 20, 120, 56)
check('fan has bend', fan.length === 3)
check('fan first ray is diagonal', Math.abs(fan[1].x - fan[0].x) > 1 && Math.abs(fan[1].y - fan[0].y) > 1)
check('fan then parallel at target height', Math.abs(fan[1].y - 56) < 0.2 && Math.abs(fan[2].y - 56) < 0.2)
check('fan path uses sharp lines', polylinePath(fan).includes(' L ') && !polylinePath(fan).includes(' Q '))

const early = {
  pts: [
    { x: 0, y: 40 },
    { x: 100, y: 40 }
  ],
  fromId: 'a1',
  toId: 'a2',
  chainIndex: 0,
  laterKey: 0
}
const lateCross = {
  pts: [
    { x: 50, y: 0 },
    { x: 50, y: 80 }
  ],
  fromId: 'b1',
  toId: 'b2',
  chainIndex: 1,
  laterKey: 0
}
const routed = detourLaterCrossings([early, lateCross])
const earlyAfter = routed.find((r) => r.fromId === 'a1')
const lateAfter = routed.find((r) => r.fromId === 'b1')
check('early line keeps original pts', !!earlyAfter && earlyAfter.pts.length === 2)
check('later line detours at crossing', !!lateAfter && lateAfter.pts.length > 2)
check(
  'later detour leaves the crossing',
  !!lateAfter && lateAfter.pts.some((p) => Math.abs(p.x - 50) > 2 || Math.abs(p.y - 40) > 2)
)

const lateShare = {
  pts: [
    { x: 0, y: 40 },
    { x: 50, y: 0 },
    { x: 100, y: 0 }
  ],
  fromId: 'a1',
  toId: 'c2',
  chainIndex: 1,
  laterKey: 1
}
check('shared node detected', sharesRouteNode(early, lateShare))
const shared = detourLaterCrossings([early, lateShare])
const sharedLate = shared.find((r) => r.fromId === 'a1' && r.toId === 'c2')
check('shared node fan does not detour at source', !!sharedLate && sharedLate.pts.length === 3)

check('timeline imports fan route', timeline.includes("from '@/utils/purchaseTimelineRoute'"))
check('timeline uses fanThenParallel', timeline.includes('fanThenParallel(a.x, a.y, b.x, b.y)'))
check('timeline detours later crossings', timeline.includes('detourLaterCrossings(corridorLongSpanRoutes(separateParallelTracks(fanRoutes), occupied))'))
check('timeline no longer hops', !timeline.includes('hopLaterCrossings('))
check('flat purchase no longer jogs hop channel', timeline.includes('purchaseSpread && oblique ? (k % 2 === 0 ? hopChannel : -hopChannel) : 0'))
check('hospital keeps ortho path', timeline.includes('function orthoPath'))
check('timeline still default', panel.includes("purchaseViewMode = ref<'timeline' | 'sandbox' | 'matrix' | 'lattice'>('timeline')"))
check('sandbox still lifts crossings', sandbox.includes('late.cruiseZ = early.cruiseZ + MIN_GAP'))

if (failed) {
  console.error(`fan-hop asserts failed: ${failed}`)
  process.exit(1)
}
console.log('fan-hop asserts passed: 17')
