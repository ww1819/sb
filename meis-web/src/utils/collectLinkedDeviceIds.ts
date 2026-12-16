/** 从明细行收集已关联/待关联台账 ID（本单去重用） */
export function collectLinkedDeviceIds(
  items: Record<string, unknown>[] | undefined | null
): string[] {
  const set = new Set<string>()
  for (const it of items ?? []) {
    const ids = it.linked_device_ids
    if (Array.isArray(ids)) {
      for (const id of ids) {
        if (id != null && String(id).trim()) set.add(String(id))
      }
    }
    for (const key of ['_pending_links', 'linked_devices'] as const) {
      const rows = it[key]
      if (!Array.isArray(rows)) continue
      for (const r of rows) {
        const id = (r as Record<string, unknown>)?.device_id
        if (id != null && String(id).trim()) set.add(String(id))
      }
    }
  }
  return [...set]
}
