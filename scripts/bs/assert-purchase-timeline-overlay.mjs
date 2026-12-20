/** AST-LC-PUR-OVERLAY-01：采购轴跨段虚线绘制规则。 */

import { purchaseOverlayStroke } from '../../meis-web/src/utils/purchaseTimelineOverlay.ts'

const cases = [
  ['ref_apply', { domain: 'purchase', showCrossDash: false }, 'solid-new-chain'],
  ['restart_pack', { domain: 'purchase', showCrossDash: false }, 'solid-new-chain'],
  ['repack', { domain: 'purchase', showCrossDash: false }, 'solid-new-chain'],
  ['restart_bid', { domain: 'purchase', showCrossDash: false }, 'skip'],
  ['restart_accept', { domain: 'purchase', showCrossDash: false }, 'skip'],
  ['ref_apply', { domain: 'purchase', showCrossDash: true }, 'dash-ref'],
  ['restart_pack', { domain: 'purchase', showCrossDash: true }, 'dash-restart'],
  ['restart_bid', { domain: 'purchase', showCrossDash: true }, 'dash-restart'],
  ['restart_accept', { domain: 'purchase', showCrossDash: true }, 'dash-restart'],
  ['ref_apply', { domain: 'hospital', showCrossDash: false }, 'dash-ref'],
  ['restart_pack', { domain: 'hospital', showCrossDash: false }, 'dash-restart'],
  ['fail', { domain: 'purchase', showCrossDash: false }, 'skip'],
  ['', { domain: 'purchase', showCrossDash: false }, 'solid-new-chain']
]

let failed = 0
for (const [et, opts, expect] of cases) {
  const got = purchaseOverlayStroke(et, opts)
  if (got !== expect) {
    failed++
    console.error(`FAIL edge=${et} domain=${opts.domain} dash=${opts.showCrossDash} got=${got} expect=${expect}`)
  }
}

if (failed) {
  console.error(`overlay asserts failed: ${failed}/${cases.length}`)
  process.exit(1)
}
console.log(`overlay asserts passed: ${cases.length}`)
