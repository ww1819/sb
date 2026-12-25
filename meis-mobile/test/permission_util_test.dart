import 'package:flutter_test/flutter_test.dart';
import 'package:meis_mobile/core/models/auth_user.dart';
import 'package:meis_mobile/shared/utils/permission_util.dart';

AuthUser userWith(List<String> menus) => AuthUser(
      token: 't',
      userId: 'u',
      username: 'admin',
      tenantId: 'tid',
      tenantCode: 'demo',
      schemaName: 'tenant_demo',
      permissions: {'menus': menus},
    );

void main() {
  test('mob codes win once any mob menu is granted', () {
    final user = userWith(['mob_repair', 'asset_device']);
    expect(hasMobileMenu(user, 'mob_repair', webFallbacks: const ['ops_repair']), isTrue);
    expect(hasMobileMenu(user, 'mob_device_lookup', webFallbacks: const ['asset_device']), isFalse);
  });

  test('falls back to web codes when role has no mob menus', () {
    final user = userWith(['purchase_front']);
    expect(hasMobileMenu(user, 'mob_purchase_front', webFallbacks: const ['purchase_front']), isTrue);
    expect(hasMobileMenu(user, 'mob_power_tag', webFallbacks: const ['power_tag']), isFalse);
  });

  test('legacy ungated entries stay visible before mob backfill', () {
    final user = userWith(['dashboard']);
    expect(
      hasMobileMenu(user, 'mob_repair', webFallbacks: const ['ops_repair'], visibleIfNoMobAndNoFallback: true),
      isTrue,
    );
  });
}
