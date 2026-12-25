import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/utils/status_labels.dart';
import '../../../shared/widgets/meis_list_card.dart';
import 'inventory_detail_page.dart';

/// MOB-17：科室盘点申请
class DeptInventoryApplyPage extends ConsumerStatefulWidget {
  const DeptInventoryApplyPage({super.key});

  @override
  ConsumerState<DeptInventoryApplyPage> createState() => _DeptInventoryApplyPageState();
}

class _DeptInventoryApplyPageState extends ConsumerState<DeptInventoryApplyPage> {
  List<Map<String, dynamic>> rows = [];
  var loading = true;

  ApiService get api => ref.read(apiServiceProvider);

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load() async {
    setState(() => loading = true);
    try {
      final page = await api.getPage('/asset/inventory/page', query: {
        'page': 1,
        'size': 50,
        'check_type': 'dept',
      });
      final raw = page['records'] ?? [];
      setState(() {
        rows = raw is List ? raw.map((e) => Map<String, dynamic>.from(e as Map)).toList() : [];
      });
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> create() async {
    final nameCtrl = TextEditingController();
    List<Map<String, dynamic>> depts = [];
    try {
      final data = await api.getData('/system/departments');
      depts = data is List ? data.map((e) => Map<String, dynamic>.from(e as Map)).toList() : [];
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      return;
    }
    if (!mounted) return;
    String? deptId = depts.isEmpty ? null : depts.first['id']?.toString();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setLocal) => AlertDialog(
          title: const Text('新建科室盘点申请'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: '盘点名称')),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                value: deptId,
                items: depts
                    .map((d) => DropdownMenuItem(
                          value: d['id']?.toString(),
                          child: Text('${d['dept_code'] ?? ''} ${d['dept_name'] ?? ''}'.trim()),
                        ))
                    .toList(),
                onChanged: (v) => setLocal(() => deptId = v),
                decoration: const InputDecoration(labelText: '科室'),
              ),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('保存')),
          ],
        ),
      ),
    );
    if (ok != true) return;
    if (nameCtrl.text.trim().isEmpty || deptId == null || deptId!.isEmpty) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('请填写盘点名称并选择科室')));
      }
      return;
    }
    try {
      final cand = await api.getPage('/asset/inventory/devices/candidates', query: {
        'page': 1,
        'size': 200,
        'deptId': deptId,
      });
      final raw = cand['records'] ?? [];
      final items = raw is List
          ? raw.map((e) {
              final d = Map<String, dynamic>.from(e as Map);
              return {
                'device_id': d['id'],
                'device_code': d['device_code'],
                'device_name': d['device_name'],
                'expected_location': d['location_detail'] ?? '',
              };
            }).toList()
          : [];
      await api.postData('/asset/inventory', {
        'check_name': nameCtrl.text.trim(),
        'check_year': DateTime.now().year,
        'check_type': 'dept',
        'dept_id': deptId,
        'status': 'planning',
        'audit_status': 'pending',
        'client': 'app',
        'items': items,
      });
      await load();
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  Future<void> openView(Map<String, dynamic> row) async {
    final id = row['id']?.toString();
    if (id == null) return;
    try {
      final data = await api.getData('/asset/inventory/$id');
      if (!mounted || data is! Map) return;
      final detail = Map<String, dynamic>.from(data);
      final items = detail['items'] is List ? detail['items'] as List : [];
      await showModalBottomSheet<void>(
        context: context,
        isScrollControlled: true,
        builder: (ctx) => DraggableScrollableSheet(
          expand: false,
          initialChildSize: 0.75,
          builder: (_, controller) => ListView(
            controller: controller,
            padding: const EdgeInsets.all(16),
            children: [
              Text('查看科室盘点', style: Theme.of(ctx).textTheme.titleMedium),
              const SizedBox(height: 8),
              Text('单号：${detail['check_no'] ?? '—'}'),
              Text('名称：${detail['check_name'] ?? '—'}'),
              Text('科室：${_deptLabel(detail)}'),
              Text('状态：${resolveStatusLabel('check_status', detail['status'])}'),
              Text('审核：${resolveStatusLabel('audit_status', detail['audit_status'])}'),
              const SizedBox(height: 12),
              const Text('明细', style: TextStyle(fontWeight: FontWeight.w600)),
              ...items.map((e) {
                final it = Map<String, dynamic>.from(e as Map);
                return ListTile(
                  dense: true,
                  title: Text('${it['device_code'] ?? ''} ${it['device_name'] ?? ''}'),
                  subtitle: Text(it['is_found'] == true || it['is_found'] == 1 ? '已盘到' : '未盘'),
                );
              }),
              const SizedBox(height: 12),
              FilledButton(
                onPressed: () {
                  Navigator.pop(ctx);
                  Navigator.push(
                    context,
                    MaterialPageRoute(builder: (_) => InventoryDetailPage(checkId: id)),
                  );
                },
                child: const Text('去盘点执行'),
              ),
            ],
          ),
        ),
      );
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  String _deptLabel(Map<String, dynamic> row) {
    final code = row['dept_code']?.toString().trim() ?? '';
    final name = row['dept_name']?.toString().trim() ?? '';
    final label = '$code $name'.trim();
    return label.isEmpty ? '—' : label;
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('科室盘点申请')),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: create,
        icon: const Icon(Icons.add),
        label: const Text('新建申请'),
      ),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : rows.isEmpty
              ? const Center(child: Text('暂无科室盘点申请', style: TextStyle(color: AppColors.textMuted)))
              : ListView.builder(
                  padding: const EdgeInsets.fromLTRB(AppSpacing.pageH, AppSpacing.md, AppSpacing.pageH, 88),
                  itemCount: rows.length,
                  itemBuilder: (_, i) {
                    final r = rows[i];
                    return MeisListCard(
                      onTap: () => openView(r),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text('${r['check_no'] ?? '—'} · ${r['check_name'] ?? ''}',
                              style: const TextStyle(fontWeight: FontWeight.w600)),
                          Text(
                            '${_deptLabel(r)} · ${resolveStatusLabel('check_status', r['status'])} · ${resolveStatusLabel('audit_status', r['audit_status'])}',
                            style: const TextStyle(color: AppColors.textSecondary, fontSize: 12),
                          ),
                        ],
                      ),
                    );
                  },
                ),
    );
  }
}
