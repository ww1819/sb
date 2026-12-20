/** AST-LC-PUR-OVERLAY-01：采购轴跨段虚线默关；新开链实线接上一节点 */

export type PurchaseOverlayStroke = 'skip' | 'solid-new-chain' | 'dash-ref' | 'dash-restart'

export function isCrossOverlayEdge(edgeType: string | null | undefined): boolean {
  const et = String(edgeType || 'ref_apply')
  return et === 'ref_apply' || et === 'repack' || et.startsWith('restart_')
}

/** 新开历程链接上一节点：申请分叉、跨链重组。同链再招/再验不在此列。 */
export function isNewChainAttachEdge(edgeType: string | null | undefined): boolean {
  const et = String(edgeType || '')
  return et === 'ref_apply' || et === 'restart_pack' || et === 'repack'
}

export function purchaseOverlayStroke(
  edgeType: string | null | undefined,
  opts: { domain?: string; showCrossDash?: boolean }
): PurchaseOverlayStroke {
  const et = String(edgeType || 'ref_apply')
  if (!isCrossOverlayEdge(et)) return 'skip'
  const hospital = opts.domain === 'hospital'
  const showDash = hospital || !!opts.showCrossDash
  if (showDash) return et === 'ref_apply' ? 'dash-ref' : 'dash-restart'
  return isNewChainAttachEdge(et) ? 'solid-new-chain' : 'skip'
}
