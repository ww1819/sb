import { http } from '@/api/http'

/** PLT-HW-OPT-01：租户能力开关缓存 */
let cache: Record<string, boolean> | null = null
let loading: Promise<Record<string, boolean>> | null = null

export async function loadFeatures(force = false): Promise<Record<string, boolean>> {
  if (!force && cache) return cache
  if (!force && loading) return loading
  loading = http
    .get<Record<string, boolean>>('/system/features')
    .then((data) => {
      cache = data || { lock: true, power: true }
      return cache
    })
    .catch(() => {
      cache = { lock: true, power: true }
      return cache
    })
    .finally(() => {
      loading = null
    })
  return loading
}

export function featureEnabled(name: 'lock' | 'power', fallback = true): boolean {
  if (!cache) return fallback
  const v = cache[name]
  return v === undefined ? fallback : !!v
}

export function clearFeaturesCache() {
  cache = null
}
