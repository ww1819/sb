import type { RouteLocationNormalizedLoaded } from 'vue-router'

/** 历程缺口跳转建单时标记为补录 */
export function applyHistoryRecordMode<T extends Record<string, unknown>>(
  payload: T,
  route: RouteLocationNormalizedLoaded
): T {
  if (String(route.query.fromHistory || '') === '1') {
    payload.record_mode = 'backfill'
    payload.fromHistory = '1'
  }
  return payload
}
