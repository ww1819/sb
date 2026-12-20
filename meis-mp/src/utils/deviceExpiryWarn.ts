import { http } from '@/api/http'

/** 选设备时提示证照/培训到期，不拦截办理。 */
export async function warnDeviceExpiry(deviceId: unknown) {
  const id = deviceId == null ? '' : String(deviceId).trim()
  if (!id) return
  try {
    const data = await http.get<Record<string, unknown>>(`/asset/expiry-board/device/${id}`)
    if (data?.warn && data.message) {
      uni.showToast({ title: String(data.message), icon: 'none', duration: 3000 })
    }
  } catch {
    /* 提示失败不阻断作业 */
  }
}
