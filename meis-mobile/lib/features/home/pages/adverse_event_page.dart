import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/utils/barcode_scan.dart';
import '../../../shared/widgets/app_snackbar.dart';
import '../../../shared/widgets/meis_section_label.dart';

/// P6：App 不良事件上报（对齐小程序 qc/adverse）
class AdverseEventPage extends ConsumerStatefulWidget {
  const AdverseEventPage({super.key, this.initialCode});

  final String? initialCode;

  @override
  ConsumerState<AdverseEventPage> createState() => _AdverseEventPageState();
}

class _AdverseEventPageState extends ConsumerState<AdverseEventPage> {
  final codeCtrl = TextEditingController();
  final typeCtrl = TextEditingController();
  final descCtrl = TextEditingController();
  final remarkCtrl = TextEditingController();
  Map<String, dynamic>? device;
  var severity = 'medium';
  var submitting = false;
  var lookingUp = false;

  static const _severities = [
    ('low', '低'),
    ('medium', '中'),
    ('high', '高'),
    ('critical', '危急'),
  ];

  @override
  void initState() {
    super.initState();
    final c = widget.initialCode?.trim();
    if (c != null && c.isNotEmpty) {
      codeCtrl.text = c;
      WidgetsBinding.instance.addPostFrameCallback((_) => lookup(c));
    }
  }

  @override
  void dispose() {
    codeCtrl.dispose();
    typeCtrl.dispose();
    descCtrl.dispose();
    remarkCtrl.dispose();
    super.dispose();
  }

  Future<void> scan() async {
    final code = await openBarcodeScanner(context);
    if (code == null) return;
    codeCtrl.text = code;
    await lookup(code);
  }

  Future<void> lookup(String code) async {
    final c = code.trim();
    if (c.isEmpty) {
      showAppSnackBar(context, '请输入设备编码', isError: true);
      return;
    }
    setState(() => lookingUp = true);
    try {
      final data = await ref.read(apiServiceProvider).getData('/asset/device/by-code/${Uri.encodeComponent(c)}');
      if (!mounted) return;
      setState(() {
        device = data is Map ? Map<String, dynamic>.from(data) : null;
        if (device != null) {
          codeCtrl.text = device!['device_code']?.toString() ?? c;
        }
      });
    } on ApiException catch (e) {
      if (mounted) {
        setState(() => device = null);
        showAppSnackBar(context, e.message, isError: true);
      }
    } catch (_) {
      if (mounted) {
        setState(() => device = null);
        showAppSnackBar(context, '设备不存在', isError: true);
      }
    } finally {
      if (mounted) setState(() => lookingUp = false);
    }
  }

  Future<void> submit() async {
    if (device == null || device!['id'] == null) {
      showAppSnackBar(context, '请先选择设备', isError: true);
      return;
    }
    if (descCtrl.text.trim().isEmpty) {
      showAppSnackBar(context, '请填写事件描述', isError: true);
      return;
    }
    setState(() => submitting = true);
    try {
      final user = ref.read(apiServiceProvider);
      await user.postData('/qc/adverse', {
        'device_id': device!['id'],
        'device_code': device!['device_code'],
        'device_name': device!['device_name'],
        'event_type': typeCtrl.text.trim().isEmpty ? null : typeCtrl.text.trim(),
        'severity_level': severity,
        'event_description': descCtrl.text.trim(),
        'remark': remarkCtrl.text.trim().isEmpty ? null : remarkCtrl.text.trim(),
        'client': 'app',
      });
      if (!mounted) return;
      showAppSnackBar(context, '已上报');
      Navigator.pop(context);
    } on ApiException catch (e) {
      if (mounted) showAppSnackBar(context, e.message, isError: true);
    } catch (_) {
      if (mounted) showAppSnackBar(context, '上报失败', isError: true);
    } finally {
      if (mounted) setState(() => submitting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('不良事件上报')),
      body: ListView(
        padding: const EdgeInsets.all(AppSpacing.pageH),
        children: [
          const MeisSectionLabel('设备'),
          Row(
            children: [
              Expanded(
                child: TextField(
                  controller: codeCtrl,
                  decoration: const InputDecoration(
                    labelText: '设备编码',
                    hintText: '扫码或手输',
                  ),
                  onSubmitted: lookup,
                ),
              ),
              const SizedBox(width: 8),
              IconButton.filledTonal(
                onPressed: lookingUp ? null : scan,
                icon: const Icon(Icons.qr_code_scanner),
                tooltip: '扫一扫',
              ),
              IconButton.filledTonal(
                onPressed: lookingUp ? null : () => lookup(codeCtrl.text),
                icon: lookingUp
                    ? const SizedBox(
                        width: 18,
                        height: 18,
                        child: CircularProgressIndicator(strokeWidth: 2),
                      )
                    : const Icon(Icons.search),
                tooltip: '查询',
              ),
            ],
          ),
          if (device != null) ...[
            const SizedBox(height: 12),
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: AppColors.pageBg,
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: AppColors.borderLight),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    device!['device_name']?.toString() ?? '—',
                    style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    '${device!['device_code'] ?? ''} · ${device!['dept_name'] ?? '—'}',
                    style: const TextStyle(fontSize: 12, color: AppColors.textSecondary),
                  ),
                ],
              ),
            ),
          ],
          const SizedBox(height: AppSpacing.lg),
          const MeisSectionLabel('事件信息'),
          TextField(
            controller: typeCtrl,
            decoration: const InputDecoration(
              labelText: '事件类型',
              hintText: '如：故障/伤害/近失',
            ),
          ),
          const SizedBox(height: 12),
          DropdownButtonFormField<String>(
            value: severity,
            decoration: const InputDecoration(labelText: '严重程度'),
            items: [
              for (final s in _severities)
                DropdownMenuItem(value: s.$1, child: Text(s.$2)),
            ],
            onChanged: (v) {
              if (v != null) setState(() => severity = v);
            },
          ),
          const SizedBox(height: 12),
          TextField(
            controller: descCtrl,
            maxLines: 4,
            maxLength: 800,
            decoration: const InputDecoration(
              labelText: '事件描述 *',
              hintText: '简要描述发生经过与后果',
              alignLabelWithHint: true,
            ),
          ),
          TextField(
            controller: remarkCtrl,
            decoration: const InputDecoration(labelText: '备注', hintText: '可选'),
          ),
          const SizedBox(height: AppSpacing.xl),
          FilledButton(
            onPressed: submitting ? null : submit,
            child: Text(submitting ? '提交中…' : '提交上报'),
          ),
        ],
      ),
    );
  }
}
