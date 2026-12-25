import '../../core/models/auth_user.dart';

List<String> _menuList(AuthUser? user) {
  final menus = user?.permissions?['menus'];
  if (menus is! List) return const [];
  return menus.map((e) => e.toString()).toList();
}

/// 菜单权限判断（与 Web `usePermission.hasMenu` 对齐）
bool hasMenu(AuthUser? user, String code) {
  final menus = user?.permissions?['menus'];
  if (menus is! List) return true;
  final list = menus.map((e) => e.toString()).toList();
  if (list.contains('*')) return true;
  return list.contains(code);
}

/// 任一菜单码有权限即为 true
bool hasAnyMenu(AuthUser? user, Iterable<String> codes) {
  for (final c in codes) {
    if (hasMenu(user, c)) return true;
  }
  return false;
}

bool hasAnyMobMenu(AuthUser? user) {
  final menus = user?.permissions?['menus'];
  if (menus is! List) return false;
  return _menuList(user).any((c) => c.startsWith('mob_'));
}

/// MOB-14：优先判 `mob_*`；角色尚未持有任何移动码时回退 Web 码。
bool hasMobileMenu(
  AuthUser? user,
  String mobCode, {
  Iterable<String> webFallbacks = const [],
  bool visibleIfNoMobAndNoFallback = false,
}) {
  final menus = user?.permissions?['menus'];
  if (menus is! List) return true;
  final list = _menuList(user);
  if (list.contains('*')) return true;
  if (hasAnyMobMenu(user)) return list.contains(mobCode);
  if (webFallbacks.any(list.contains)) return true;
  return visibleIfNoMobAndNoFallback;
}
