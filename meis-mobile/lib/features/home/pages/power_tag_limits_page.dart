import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';

/// MOB-15：维护绑定设备待机电流上下限
class PowerTagLimitsPage extends ConsumerStatefulWidget {
  const PowerTagLimitsPage({super.key, required this.tagId});

  final String tagId;

  @override
  ConsumerState<PowerTagLimitsPage> createState() => _PowerTagLimitsPageState();
}

class _PowerTagLimitsPageState extends ConsumerState<PowerTagLimitsPage> {
  final maxCtrl = TextEditingController();
  final minCtrl = TextEditingController();
  Map<String, dynamic>? tag;
  var loading = true;
  var saving = false;
  String? error;

  ApiService get api => ref.read(apiServiceProvider);

  @override
  void initState() {
    super.initState();
    load();
  }

  @override
  void dispose() {
    maxCtrl.dispose();
    minCtrl.dispose();
    super.dispose();
  }

  Future<void> load() async {
    setState(() {
      loading = true;
      error = null;
    });
    try {
      final data = await api.getData('/power/tag/${widget.tagId}');
      final row = Map<String, dynamic>.from(data as Map);
      if (row['device_id'] == null || row['device_id'].toString().isEmpty) {
        throw ApiException('该标签未关联设备，无法维护待机电流');
      }
      maxCtrl.text = row['standby_current_max_ma']?.toString() ?? '';
      minCtrl.text = row['standby_current_min_ma']?.toString() ?? '';
      setState(() => tag = row);
    } on ApiException catch (e) {
      setState(() => error = e.message);
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> save() async {
    final max = num.tryParse(maxCtrl.text.trim());
    final min = num.tryParse(minCtrl.text.trim());
    if (max == null || min == null) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('请填写待机电流上下限')));
      return;
    }
    setState(() => saving = true);
    try {
      await api.putData('/power/tag/${widget.tagId}/standby-limits', {
        'standby_current_max_ma': max,
        'standby_current_min_ma': min,
      });
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已回写设备台账')));
      Navigator.pop(context, true);
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final code = tag?['device_code']?.toString() ?? '';
    final name = tag?['device_name']?.toString() ?? '';
    return Scaffold(
      appBar: AppBar(title: const Text('待机电流上下限')),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : error != null
              ? Center(child: Text(error!))
              : ListView(
                  padding: const EdgeInsets.all(AppSpacing.pageH),
                  children: [
                    Text('关联设备：${[code, name].where((e) => e.isNotEmpty).join(' ')}'),
                    const SizedBox(height: 8),
                    const Text('上下限为设备台账属性，保存后回写台账。', style: TextStyle(fontSize: 12)),
                    const SizedBox(height: 16),
                    TextField(
                      controller: maxCtrl,
                      keyboardType: const TextInputType.numberWithOptions(decimal: true),
                      decoration: const InputDecoration(labelText: '待机电流上限(mA)', border: OutlineInputBorder()),
                    ),
                    const SizedBox(height: 12),
                    TextField(
                      controller: minCtrl,
                      keyboardType: const TextInputType.numberWithOptions(decimal: true),
                      decoration: const InputDecoration(labelText: '待机电流下限(mA)', border: OutlineInputBorder()),
                    ),
                    const SizedBox(height: 20),
                    FilledButton(onPressed: saving ? null : save, child: Text(saving ? '保存中…' : '保存到设备台账')),
                  ],
                ),
    );
  }
}
