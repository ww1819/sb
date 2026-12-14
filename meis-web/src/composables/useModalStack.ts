/** AppModal 嵌套叠层：同内容区内后开的弹窗更高，避免「添加设备」被父窗挡住 */

const BASE_Z = 100
const STEP = 10

let openCount = 0

export function acquireModalZIndex(): number {
  openCount += 1
  return BASE_Z + openCount * STEP
}

export function releaseModalZIndex(): void {
  openCount = Math.max(0, openCount - 1)
}

export function peekModalStackDepth(): number {
  return openCount
}
