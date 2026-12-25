import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/utils/status_labels.dart';
import '../../../shared/widgets/meis_section_label.dart';

class _ParamItem {
  _ParamItem({String name = '', String requirement = '', this.isCore = false})
      : nameCtrl = TextEditingController(text: name),
        reqCtrl = TextEditingController(text: requirement);

  final TextEditingController nameCtrl;
  final TextEditingController reqCtrl;
  bool isCore;

  void dispose() {
    nameCtrl.dispose();
    reqCtrl.dispose();
  }
}

/// PUR-PARAM-MOB-01：参数单查看/编辑。查看态只读。
class PurchaseParamFormPage extends ConsumerStatefulWidget {
  const PurchaseParamFormPage({super.key, this.paramId, this.readonly = false});

  final String? paramId;
  final bool readonly;

  @override
  ConsumerState<PurchaseParamFormPage> createState() => _PurchaseParamFormPageState();
}

class _PurchaseParamFormPageState extends ConsumerState<PurchaseParamFormPage> {
  final deviceCtrl = TextEditingController();
  final specCtrl = TextEditingController();
  final remarkCtrl = TextEditingController();
  String planId = '';
  String planCode = '';
  String deptId = '';
  String deptName = '';
  String status = 'draft';
  List<_ParamItem> items = [];
  var loading = true;
  var saving = false;
  late bool readonly;

  ApiService get api => ref.read(apiServiceProvider);

  @override
  void initState() {
    super.initState();
    readonly = widget.readonly;
    load();
  }

  @override
  void dispose() {
    deviceCtrl.dispose();
    specCtrl.dispose();
    remarkCtrl.dispose();
    for (final it in items) {
      it.dispose();
    }
    super.dispose();
  }

  Future<void> load() async {
    if (widget.paramId == null) {
      setState(() => loading = false);
      return;
    }
    try {
      final data = await api.getData('/purchase/device-param/${widget.paramId}');
      final row = Map<String, dynamic>.from(data as Map);
      deviceCtrl.text = row['device_name']?.toString() ?? '';
      specCtrl.text = row['specification']?.toString() ?? '';
      remarkCtrl.text = row['remark']?.toString() ?? '';
      planId = row['plan_id']?.toString() ?? '';
      planCode = row['plan_code']?.toString() ?? '';
      deptId = row['dept_id']?.toString() ?? '';
      deptName = row['dept_name']?.toString() ?? '';
      status = row['status']?.toString() ?? 'draft';
      readonly = widget.readonly || status == 'submitted';
      final raw = row['items'] is List ? row['items'] as List : [];
      for (final it in items) {
        it.dispose();
      }
      items = raw.map((e) {
        final m = Map<String, dynamic>.from(e as Map);
        return _ParamItem(
          name: m['param_name']?.toString() ?? '',
          requirement: m['requirement']?.toString() ?? '',
          isCore: m['is_core'] == true || m['is_core'] == 1 || m['is_core']?.toString() == 'true',
        );
      }).toList();
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> save() async {
    if (readonly) return;
    if (planId.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('请选择采购申请')));
      return;
    }
    if (deviceCtrl.text.trim().isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('请填写设备名称')));
      return;
    }
    setState(() => saving = true);
    try {
      await api.postData('/purchase/device-param', {
        if (widget.paramId != null) 'id': widget.paramId,
        'plan_id': planId,
        'device_name': deviceCtrl.text.trim(),
        'specification': specCtrl.text.trim(),
        'dept_id': deptId.isEmpty ? null : deptId,
        'dept_name': deptName.isEmpty ? null : deptName,
        'remark': remarkCtrl.text.trim(),
        'client': 'app',
        'items': items
            .map((it) => {
                  'param_name': it.nameCtrl.text.trim(),
                  'requirement': it.reqCtrl.text.trim(),
                  'is_core': it.isCore,
                })
            .toList(),
      });
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已保存')));
      Navigator.pop(context, true);
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(readonly ? '查看设备参数' : '编辑设备参数')),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.all(AppSpacing.pageH),
              children: [
                Text('状态：${resolveStatusLabel('purchase_param_status', status)}'),
                const SizedBox(height: 8),
                Text('采购申请：${planCode.isEmpty ? '—' : planCode}'),
                Text('科室：${deptName.isEmpty ? '—' : deptName}'),
                const SizedBox(height: 12),
                TextField(
                  controller: deviceCtrl,
                  readOnly: readonly,
                  decoration: const InputDecoration(labelText: '设备名称', border: OutlineInputBorder()),
                ),
                const SizedBox(height: 12),
                TextField(
                  controller: specCtrl,
                  readOnly: readonly,
                  decoration: const InputDecoration(labelText: '规格型号', border: OutlineInputBorder()),
                ),
                const SizedBox(height: 12),
                TextField(
                  controller: remarkCtrl,
                  readOnly: readonly,
                  maxLines: 2,
                  decoration: const InputDecoration(labelText: '备注', border: OutlineInputBorder()),
                ),
                const SizedBox(height: 16),
                const MeisSectionLabel('参数明细'),
                ...items.asMap().entries.map((e) {
                  final it = e.value;
                  return Card(
                    child: Padding(
                      padding: const EdgeInsets.all(12),
                      child: Column(
                        children: [
                          TextField(
                            controller: it.nameCtrl,
                            readOnly: readonly,
                            decoration: const InputDecoration(labelText: '参数名称'),
                          ),
                          TextField(
                            controller: it.reqCtrl,
                            readOnly: readonly,
                            maxLines: 2,
                            decoration: const InputDecoration(labelText: '要求 / 指标'),
                          ),
                          SwitchListTile(
                            contentPadding: EdgeInsets.zero,
                            title: const Text('核心参数'),
                            value: it.isCore,
                            onChanged: readonly ? null : (v) => setState(() => it.isCore = v),
                          ),
                          if (!readonly)
                            Align(
                              alignment: Alignment.centerRight,
                              child: TextButton(
                                onPressed: () => setState(() {
                                  it.dispose();
                                  items.removeAt(e.key);
                                }),
                                child: const Text('删除本行'),
                              ),
                            ),
                        ],
                      ),
                    ),
                  );
                }),
                if (!readonly)
                  OutlinedButton(
                    onPressed: () => setState(() => items.add(_ParamItem())),
                    child: const Text('添加参数行'),
                  ),
                if (!readonly) ...[
                  const SizedBox(height: 16),
                  FilledButton(onPressed: saving ? null : save, child: Text(saving ? '保存中…' : '保存')),
                ],
              ],
            ),
    );
  }
}
