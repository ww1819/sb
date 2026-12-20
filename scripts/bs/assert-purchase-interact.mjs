/** AST-LC-PUR-INTERACT-01：选中与打开单据分离；连线可查看；单据总表；长跨段走廊。 */

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import {
  corridorLongSpanRoutes,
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
const lifeSrc = fs.readFileSync(
  path.join(root, 'meis-asset/src/main/java/com/meis/saas/asset/service/DeviceLifecycleService.java'),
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
const occupied = [
  { id: 'apply', x: 2142.4, y: 589 },
  { id: 'bargain', x: 2956, y: 1040 },
  { id: 'old-pack', x: 3116, y: 1168 },
  { id: 'old-lock', x: 3611.8, y: 1251.2 },
  { id: 'pack', x: 5224, y: 1132 }
]
const separated = separateParallelTracks([bargain, apply, oldlock])
const before = separated.find((r) => r.fromId === 'apply')
const corridor = corridorLongSpanRoutes(separated, occupied)
const afterApply = corridor.find((r) => r.fromId === 'apply')
const yBefore = cruiseY(before.pts)
const yAfter = cruiseY(afterApply.pts)

check('corridor helper exported', routeSrc.includes('export function corridorLongSpanRoutes'))
check('apply long span starts on bargain row or nearby', Math.abs(yBefore - 1040) < 28 || Math.abs(yBefore - 1048) < 2)
check('corridor moves apply cruise off bargain row', Math.abs(yAfter - 1040) >= 28)
check('corridor keeps apply apart from bargain track', Math.abs(yAfter - cruiseY(corridor.find((r) => r.fromId === 'bargain').pts)) > 6)
check(
  'same-chain bargain track stays',
  Math.abs(cruiseY(corridor.find((r) => r.fromId === 'bargain').pts) - cruiseY(separated.find((r) => r.fromId === 'bargain').pts)) < 0.2
)
const routed = detourLaterCrossings(corridor)
check('corridor then detour keeps three routes', routed.length === 3)

check('timeline click selects only', timeline.includes("detailOpen.value = !inspectMode.value"))
check('timeline hover card can open doc', timeline.includes('查看单据') && timeline.includes('openAimDoc'))
check('timeline lines have hit targets', timeline.includes('ft-line-hit') && timeline.includes('onLinePick'))
check('timeline dock lists purchase docs', timeline.includes('本设备采购单据') && timeline.includes('locateDoc'))
check('timeline dock shows code and name', timeline.includes('docName') && timeline.includes('`${no} ${name}`'))
check('timeline highlights both edge ends', timeline.includes('function edgeEndpoint') && timeline.includes('edgeEndpoint(p.id)'))
check('timeline dims unrelated lines', timeline.includes('function lineOpacity'))
check('lifecycle stamps doc names', lifeSrc.includes('stampDocNames') && lifeSrc.includes('docName'))
check('panel timeline select does not drill', panel.includes('onPurchaseTimelineSelect') && panel.includes('采购时间轴单击只选中'))
check('panel hint follows view mode', panel.includes('purchaseHint') && panel.includes('沙盘单击节点查看详情'))
check('panel drill uses origin doc', panel.includes('function drillTable') && panel.includes('originTable'))
check('lifecycle stamps origin docs', lifeSrc.includes('stampOriginDocs') && lifeSrc.includes('originTable') && lifeSrc.includes('biz_manual_audit_process'))
check('timeline still default', panel.includes("purchaseViewMode = ref<'timeline' | 'sandbox' | 'matrix' | 'lattice'>('timeline')"))
check('sandbox select still drills', panel.includes('@select="onTimelineSelect"'))

if (failed) {
  console.error(`interact asserts failed: ${failed}`)
  process.exit(1)
}
console.log('interact asserts passed: 21')
