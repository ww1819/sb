/** AST-LC-PUR-HOP-JOIN-01 回归：汇入线沿途不再交叉，也不再画跳点。 */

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

const bargain = route('bargain', 'pack', 2958.6, 1048.6, 5224, 1132, 1, 0)
const apply = route('apply', 'pack', 2142.4, 589, 5224, 1132, 1, -1)
const oldlock = route('old-lock', 'pack', 3611.8, 1251.2, 5224, 1132, 1, -1)
const routed = detourLaterCrossings(separateParallelTracks([bargain, apply, oldlock]))
check(
  'shared dest routes no longer cross away from node',
  hits(routed[0], routed[1]).every((p) => Math.hypot(p.x - 5224, p.y - 1132) <= 56) &&
    hits(routed[0], routed[2]).every((p) => Math.hypot(p.x - 5224, p.y - 1132) <= 56) &&
    hits(routed[1], routed[2]).every((p) => Math.hypot(p.x - 5224, p.y - 1132) <= 56)
)
check('timeline no longer hops shared dest crossings', !timeline.includes('hopLaterCrossings('))

if (failed) {
  console.error(`hop-join asserts failed: ${failed}`)
  process.exit(1)
}
console.log('hop-join asserts passed: 2')
