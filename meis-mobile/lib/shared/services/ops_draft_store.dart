import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/storage/sqlite_helper.dart';

/// App 运维执行弱网草稿（MOB-10）
class OpsDraftStore {
  OpsDraftStore(this._db);

  final SqliteHelper _db;
  static const _table = 'local_ops_draft';

  String draftId(String module, String itemId) => '${module}_$itemId';

  Future<Map<String, dynamic>?> get(String module, String itemId) async {
    final rows = await _db.query(
      _table,
      where: 'id = ?',
      whereArgs: [draftId(module, itemId)],
      limit: 1,
    );
    if (rows.isEmpty) return null;
    final m = Map<String, dynamic>.from(rows.first);
    final raw = m['payload_json']?.toString();
    if (raw != null && raw.isNotEmpty) {
      try {
        m['payload'] = jsonDecode(raw);
      } catch (_) {
        m['payload'] = <String, dynamic>{};
      }
    }
    return m;
  }

  Future<void> upsert({
    required String userId,
    required String module,
    required String executionId,
    required String itemId,
    required Map<String, dynamic> payload,
  }) async {
    await _db.upsert(_table, {
      'id': draftId(module, itemId),
      'user_id': userId,
      'module': module,
      'execution_id': executionId,
      'item_id': itemId,
      'payload_json': jsonEncode(payload),
      'updated_at': DateTime.now().toIso8601String(),
    });
  }

  Future<void> delete(String module, String itemId) async {
    await _db.delete(_table, where: 'id = ?', whereArgs: [draftId(module, itemId)]);
  }
}

final opsDraftStoreProvider = Provider<OpsDraftStore>((ref) {
  return OpsDraftStore(ref.watch(sqliteHelperProvider));
});
