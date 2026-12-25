import 'package:sqflite/sqflite.dart';

/// MOB.8 本地业务表（schema v2）
Future<void> ensureMob8Tables(Database db) async {
  await db.execute('''
CREATE TABLE IF NOT EXISTS local_permission (
  user_id TEXT PRIMARY KEY NOT NULL,
  permissions_json TEXT NOT NULL,
  cached_at TEXT NOT NULL
)
''');
  await db.execute('''
CREATE TABLE IF NOT EXISTS local_device (
  id TEXT PRIMARY KEY NOT NULL,
  device_code TEXT,
  device_name TEXT,
  specification TEXT,
  serial_number TEXT,
  dept_id TEXT,
  dept_name TEXT,
  device_status TEXT,
  updated_at TEXT
)
''');
  await db.execute('''
CREATE INDEX IF NOT EXISTS idx_local_device_code ON local_device(device_code)
''');
  await db.execute('''
CREATE TABLE IF NOT EXISTS local_inventory_check (
  id TEXT PRIMARY KEY NOT NULL,
  check_no TEXT,
  check_name TEXT,
  status TEXT,
  audit_status TEXT,
  total_count INTEGER,
  checked_count INTEGER,
  payload_json TEXT,
  downloaded_at TEXT NOT NULL
)
''');
  await db.execute('''
CREATE TABLE IF NOT EXISTS local_inventory_item (
  id TEXT PRIMARY KEY NOT NULL,
  check_id TEXT NOT NULL,
  device_id TEXT,
  device_code TEXT,
  device_name TEXT,
  is_found INTEGER,
  need_reprint_label INTEGER,
  actual_location TEXT,
  row_version INTEGER DEFAULT 1,
  dirty INTEGER NOT NULL DEFAULT 0,
  payload_json TEXT
)
''');
  await db.execute('''
CREATE INDEX IF NOT EXISTS idx_local_inv_item_check ON local_inventory_item(check_id)
''');
}

/// MOB.12 报修本地草稿（schema v3）
Future<void> ensureMob12Tables(Database db) async {
  await db.execute('''
CREATE TABLE IF NOT EXISTS local_repair_draft (
  id TEXT PRIMARY KEY NOT NULL,
  user_id TEXT NOT NULL,
  device_id TEXT,
  device_code TEXT,
  device_name TEXT,
  payload_json TEXT NOT NULL,
  updated_at TEXT NOT NULL
)
''');
  await db.execute('''
CREATE INDEX IF NOT EXISTS idx_local_repair_user ON local_repair_draft(user_id)
''');
}

const _mob16DeviceColumns = <String, String>{
  'brand': 'TEXT',
  'model': 'TEXT',
  'udi_di': 'TEXT',
  'udi_pi': 'TEXT',
  'eq_class': 'TEXT',
  'risk_level': 'TEXT',
  'criticality': 'TEXT',
  'manage_dept_id': 'TEXT',
  'manage_dept_name': 'TEXT',
  'campus_id': 'TEXT',
  'campus_name': 'TEXT',
  'warehouse_id': 'TEXT',
  'warehouse_name': 'TEXT',
  'location_floor': 'TEXT',
  'room_number': 'TEXT',
  'location_detail': 'TEXT',
  'enable_date': 'TEXT',
  'expected_scrap_date': 'TEXT',
  'acquisition_mode': 'TEXT',
  'service_expiry_date': 'TEXT',
  'service_expiry_basis': 'TEXT',
};

/// MOB-16：本地台账补 G1 标量（schema v4）
Future<void> ensureMob16Tables(Database db) async {
  await ensureMob8Tables(db);
  final cols = await db.rawQuery('PRAGMA table_info(local_device)');
  final names = cols.map((c) => c['name']?.toString()).whereType<String>().toSet();
  for (final e in _mob16DeviceColumns.entries) {
    if (!names.contains(e.key)) {
      await db.execute('ALTER TABLE local_device ADD COLUMN ${e.key} ${e.value}');
    }
  }
}

/// MOB-10：运维执行弱网草稿（schema v4）
Future<void> ensureMob10Tables(Database db) async {
  await db.execute('''
CREATE TABLE IF NOT EXISTS local_ops_draft (
  id TEXT PRIMARY KEY NOT NULL,
  user_id TEXT NOT NULL,
  module TEXT,
  execution_id TEXT,
  item_id TEXT,
  payload_json TEXT NOT NULL,
  updated_at TEXT NOT NULL
)
''');
  await db.execute('''
CREATE INDEX IF NOT EXISTS idx_local_ops_draft_user ON local_ops_draft(user_id)
''');
}
