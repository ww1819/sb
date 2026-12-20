/** AST-LC-PUR-PARALLEL-01：非共用阶段平行不重合；汇入线只在节点处汇合。 */

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import {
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

let failed = 0
function check(name, ok) {
  if (!ok) {
    failed += 1
    console.error('FAIL', name)
  }
}

function horizYs(pts) {
  const ys = []
  for (let i = 0; i < pts.length - 1; i++) {
    if (Math.abs(pts[i].y - pts[i + 1].y) < 1.2 && Math.abs(pts[i].x - pts[i + 1].x) > 16) {
      ys.push(pts[i].y)
    }
  }
  return ys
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

const main = route('bargain', 'pack', 100, 40, 400, 80, 1, 0)
const overlay = route('apply', 'pack', 20, 10, 400, 80, 1, -1)
const restart = route('old-lock', 'pack', 180, 120, 400, 80, 1, -1)
check(
  'before separate, incoming lines share dest height',
  horizYs(main.pts).some((y) => Math.abs(y - 80) < 0.2) &&
    horizYs(overlay.pts).some((y) => Math.abs(y - 80) < 0.2)
)

const separated = separateParallelTracks([main, overlay, restart])
const mainAfter = separated.find((r) => r.fromId === 'bargain')
const overlayAfter = separated.find((r) => r.fromId === 'apply')
const restartAfter = separated.find((r) => r.fromId === 'old-lock')
const mainY = horizYs(mainAfter.pts)[0]
const overlayY = horizYs(overlayAfter.pts)[0]
const restartY = horizYs(restartAfter.pts)[0]
check('main chain keeps dest track', Math.abs(mainY - 80) < 0.2)
check('overlay cruise leaves dest track', Math.abs(overlayY - 80) > 6)
check('restart cruise leaves dest track', Math.abs(restartY - 80) > 6)
check('incoming tracks stay parallel apart', Math.abs(overlayY - restartY) > 6 && Math.abs(overlayY - mainY) > 6)
check(
  'lines join only near dest node',
  overlayAfter.pts[overlayAfter.pts.length - 1].y === 80 &&
    restartAfter.pts[restartAfter.pts.length - 1].y === 80
)

const chainA = route('a1', 'a2', 10, 50, 80, 50, 0, 0)
const chainB = route('a2', 'a3', 80, 50, 150, 50, 0, 1)
const continued = separateParallelTracks([chainA, chainB])
check(
  'same chain continue stays on one track',
  Math.abs(horizYs(continued[0].pts)[0] - 50) < 0.2 && Math.abs(horizYs(continued[1].pts)[0] - 50) < 0.2
)

check('timeline separates parallel tracks', timeline.includes('separateParallelTracks(fanRoutes)'))
check('timeline detours after separate', timeline.includes('detourLaterCrossings(corridorLongSpanRoutes(separateParallelTracks(fanRoutes), occupied))'))
check('timeline still default', panel.includes("purchaseViewMode = ref<'timeline' | 'sandbox' | 'matrix' | 'lattice'>('timeline')"))

if (failed) {
  console.error(`parallel asserts failed: ${failed}`)
  process.exit(1)
}
console.log('parallel asserts passed: 11')
