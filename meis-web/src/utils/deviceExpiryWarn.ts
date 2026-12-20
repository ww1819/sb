import { ElMessage } from 'element-plus'
import http from '@/api/http'

/** 选设备时提示证照/培训到期，不拦截办理。 */
export async function warnDeviceExpiry(deviceId: unknown) {
  const id = deviceId == null ? '' : String(deviceId).trim()
  if (!id || id === 'undefined') return
  try {
    const { data } = await http.get(`/asset/expiry-board/device/${id}`)
    const payload = data?.data ?? data
    const msg = payload?.message
    if (payload?.warn && msg) {
      ElMessage.warning(String(msg))
    }
  } catch {
    /* 提示失败不阻断作业 */
  }
}
