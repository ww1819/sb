import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'api_service.dart';

/// PLT-HW-OPT-01：租户硬件能力开关
class FeatureCapability {
  const FeatureCapability({this.lock = true, this.power = true});

  final bool lock;
  final bool power;

  factory FeatureCapability.fromMap(Map<String, dynamic>? m) {
    if (m == null) return const FeatureCapability();
    return FeatureCapability(
      lock: m['lock'] != false,
      power: m['power'] != false,
    );
  }
}

final featureCapabilityProvider = FutureProvider<FeatureCapability>((ref) async {
  try {
    final api = ref.read(apiServiceProvider);
    final data = await api.getData('/system/features');
    if (data is Map<String, dynamic>) {
      return FeatureCapability.fromMap(data);
    }
    if (data is Map) {
      return FeatureCapability.fromMap(Map<String, dynamic>.from(data));
    }
  } catch (_) {
    /* 默认开启，避免开关接口失败时误藏入口 */
  }
  return const FeatureCapability();
});
