/** 菜单权限：menus 含 `*` 或具体码 */

export type PermissionUser = {
  permissions?: {
    menus?: string[]
    [key: string]: unknown
  } | null
  [key: string]: unknown
} | null | undefined

function menuList(user: PermissionUser): string[] {
  const menus = user?.permissions?.menus
  return Array.isArray(menus) ? menus : []
}

export function hasMenu(user: PermissionUser, code: string): boolean {
  const menus = user?.permissions?.menus
  if (!menus) return true
  if (menus.includes('*')) return true
  return menus.includes(code)
}

export function hasAnyMenu(user: PermissionUser, codes: string[]): boolean {
  return codes.some((c) => hasMenu(user, c))
}

export function hasAnyMobMenu(user: PermissionUser): boolean {
  const menus = user?.permissions?.menus
  if (!menus) return false
  return menus.some((c) => c.startsWith('mob_'))
}

/** MOB-14：优先判 `mob_*`；角色尚未持有任何移动码时回退 Web 码。 */
export function hasMobileMenu(
  user: PermissionUser,
  mobCode: string,
  webFallbacks: string[] = [],
  visibleIfNoMobAndNoFallback = false
): boolean {
  const menus = user?.permissions?.menus
  if (!menus) return true
  if (menus.includes('*')) return true
  if (hasAnyMobMenu(user)) return menus.includes(mobCode)
  if (webFallbacks.some((c) => menus.includes(c))) return true
  return visibleIfNoMobAndNoFallback
}

export { menuList }
