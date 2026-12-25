import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/services/ops_draft_store.dart';
import '../../../shared/utils/image_pick.dart';
import '../../../shared/utils/status_labels.dart';
import '../../../shared/widgets/meis_list_card.dart';
import '../../../shared/widgets/meis_section_label.dart';
import '../../../shared/widgets/meis_status_chip.dart';
import '../../auth/providers/auth_provider.dart';
import 'ops_hub_page.dart';
import 'signature_pad_page.dart';

class OpsExecDetailPage extends ConsumerStatefulWidget {
  const OpsExecDetailPage({
    super.key,
    required this.config,
    required this.executionId,
    required this.itemId,
  });

  final OpsModuleConfig config;
  final String executionId;
  final String itemId;

  @override
  ConsumerState<OpsExecDetailPage> createState() => _OpsExecDetailPageState();
}

class _OpsExecDetailPageState extends ConsumerState<OpsExecDetailPage> {
  Map<String, dynamic>? exec;
  Map<String, dynamic>? item;
  List<_ResultRow> results = [];
  List<String> itemPhotos = [];
  String? signatureUrl;
  var loading = true;
  var saving = false;
  var hasLocalDraft = false;

  OpsModuleConfig get cfg => widget.config;
  ApiService get api => ref.read(apiServiceProvider);

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load() async {
    setState(() => loading = true);
    try {
      final data = await api.getData('${cfg.executionBase}/${widget.executionId}');
      if (data is! Map) throw ApiException('执行单无效');
      final map = Map<String, dynamic>.from(data);
      final items = map['items'] is List ? map['items'] as List : [];
      Map<String, dynamic>? found;
      for (final it in items) {
        if (it is Map && it['id']?.toString() == widget.itemId) {
          found = Map<String, dynamic>.from(it);
          break;
        }
      }
      if (found == null) throw ApiException('明细不存在');
      final itemMap = found;
      final rawResults = itemMap['results'] is List ? itemMap['results'] as List : [];
      setState(() {
        exec = map;
        item = itemMap;
        itemPhotos = _asUrlList(itemMap['photos']);
        signatureUrl = itemMap['signature_url']?.toString();
        results = rawResults.map((e) {
          final m = Map<String, dynamic>.from(e as Map);
          return _ResultRow(
            id: m['id']?.toString() ?? '',
            name: m['item_name']?.toString() ?? '检查项',
            content: m['item_content']?.toString() ?? '',
            status: m['result_status']?.toString() ?? 'pending',
            value: m['result_value']?.toString() ?? '',
            remark: m['remark']?.toString() ?? '',
            photos: _asUrlList(m['photos']),
            rowVersion: (m['row_version'] as num?)?.toInt() ?? 1,
          );
        }).toList();
      });
      await _restoreDraft();
    } on ApiException catch (e) {
      final restored = await _restoreDraft(allowWithoutServer: true);
      if (!restored && mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Map<String, dynamic> _draftPayload() => {
        'itemPhotos': itemPhotos,
        'signatureUrl': signatureUrl,
        'results': results
            .map((r) => {
                  'id': r.id,
                  'name': r.name,
                  'content': r.content,
                  'status': r.status,
                  'value': r.value,
                  'remark': r.remark,
                  'photos': r.photos,
                  'rowVersion': r.rowVersion,
                })
            .toList(),
      };

  Future<void> saveLocalDraft() async {
    final userId = ref.read(authProvider).user?.userId;
    if (userId == null) return;
    await ref.read(opsDraftStoreProvider).upsert(
          userId: userId,
          module: cfg.module,
          executionId: widget.executionId,
          itemId: widget.itemId,
          payload: _draftPayload(),
        );
    if (mounted) {
      setState(() => hasLocalDraft = true);
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已保存本地草稿')));
    }
  }

  Future<bool> _restoreDraft({bool allowWithoutServer = false}) async {
    final draft = await ref.read(opsDraftStoreProvider).get(cfg.module, widget.itemId);
    final payload = draft?['payload'];
    if (payload is! Map) {
      if (mounted) setState(() => hasLocalDraft = false);
      return false;
    }
    final map = Map<String, dynamic>.from(payload);
    final rawResults = map['results'] is List ? map['results'] as List : [];
    if (!mounted) return true;
    setState(() {
      hasLocalDraft = true;
      itemPhotos = _asUrlList(map['itemPhotos']);
      signatureUrl = map['signatureUrl']?.toString();
      if (rawResults.isNotEmpty) {
        results = rawResults.map((e) {
          final m = Map<String, dynamic>.from(e as Map);
          return _ResultRow(
            id: m['id']?.toString() ?? '',
            name: m['name']?.toString() ?? '检查项',
            content: m['content']?.toString() ?? '',
            status: m['status']?.toString() ?? 'pending',
            value: m['value']?.toString() ?? '',
            remark: m['remark']?.toString() ?? '',
            photos: _asUrlList(m['photos']),
            rowVersion: (m['rowVersion'] as num?)?.toInt() ?? 1,
          );
        }).toList();
      }
      if (allowWithoutServer && item == null) {
        item = {'id': widget.itemId, 'status': 'pending'};
        exec = {'status': 'in_progress'};
      }
    });
    return true;
  }

  List<String> _asUrlList(dynamic raw) {
    if (raw is List) {
      return raw.map((e) => e.toString()).where((s) => s.isNotEmpty && s != 'null').toList();
    }
    return [];
  }

  bool get headerEditable {
    final st = exec?['status']?.toString();
    return st == 'draft' || st == 'in_progress' || st == 'pending';
  }

  /// OPS.16.17 / 16.22：头表可编且明细未确认才可改
  bool get editable {
    final itemSt = item?['status']?.toString();
    return headerEditable && itemSt != 'confirmed';
  }

  bool get canConfirmItem {
    final itemSt = item?['status']?.toString();
    return headerEditable && itemSt != 'confirmed';
  }

  String get completeLabel {
    return item?['status']?.toString() == 'completed' ? '保存修改' : '完成本设备项';
  }

  Future<void> ensureStarted() async {
    final st = exec?['status']?.toString();
    if (st == 'draft' || st == 'pending') {
      await api.postData('${cfg.executionBase}/${widget.executionId}/start', {'client': 'app'});
    }
  }

  Future<String?> uploadImage(ImageSource source) async {
    final file = await pickImageWithPermission(
      context,
      source: source,
      usage: '拍照上传',
    );
    if (file == null) return null;
    return api.uploadFile(file.path, filename: file.name);
  }

  Future<void> addResultPhoto(_ResultRow r) async {
    if (!editable || r.photos.length >= 6) return;
    try {
      final url = await uploadImage(ImageSource.camera);
      if (url == null) return;
      setState(() => r.photos = [...r.photos, url]);
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }

  Future<void> addItemPhoto() async {
    if (!editable || itemPhotos.length >= 6) return;
    try {
      final url = await uploadImage(ImageSource.camera);
      if (url == null) return;
      setState(() => itemPhotos = [...itemPhotos, url]);
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }

  Future<void> sign() async {
    if (!editable) return;
    final path = await Navigator.push<String>(
      context,
      MaterialPageRoute(builder: (_) => const SignaturePadPage()),
    );
    if (path == null) return;
    try {
      final url = await api.uploadFile(path, filename: 'signature.png');
      setState(() => signatureUrl = url);
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }

  Future<void> complete() async {
    if (!editable) return;
    final failWithoutPhoto = results.any((r) => r.status == 'fail' && r.photos.isEmpty);
    if (failWithoutPhoto) {
      final cont = await showDialog<bool>(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('异常项未拍照'),
          content: const Text('存在异常检查项尚未拍照，是否仍完成？'),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('去拍照')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('仍完成')),
          ],
        ),
      );
      if (cont != true) return;
    }
    setState(() => saving = true);
    try {
      await ensureStarted();
      final hasFail = results.any((r) => r.status == 'fail');
      await api.postData('${cfg.executionBase}/item/${widget.itemId}/complete', {
        'client': 'app',
        'overall_result': hasFail ? 'fail' : 'pass',
        'photos': itemPhotos,
        'signature_url': signatureUrl,
        'results': results
            .map((r) => {
                  'id': r.id,
                  'result_status': r.status == 'pending' ? 'pass' : r.status,
                  'result_value': r.value.isEmpty ? (r.status == 'fail' ? '不合格' : '合格') : r.value,
                  'remark': r.remark,
                  'photos': r.photos,
                })
            .toList(),
      });
      await ref.read(opsDraftStoreProvider).delete(cfg.module, widget.itemId);
      if (mounted) {
        setState(() => hasLocalDraft = false);
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已完成本设备项')));
      }
      await load();
    } on ApiException catch (e) {
      await saveLocalDraft();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('提交失败，已写入本地草稿：${e.message}')));
      }
    } finally {
      if (mounted) setState(() => saving = false);
    }
  }

  Future<void> confirmItem() async {
    if (!canConfirmItem) return;
    final st = item?['status']?.toString() ?? '';
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('确认明细'),
        content: Text(
          st == 'completed'
              ? '确认该设备执行结果？'
              : '结果未填完也可确认，将自动记为已完成再确认。是否继续？',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('确认')),
        ],
      ),
    );
    if (ok != true) return;
    setState(() => saving = true);
    try {
      await api.postData('${cfg.executionBase}/item/${widget.itemId}/confirm', {'client': 'app'});
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已确认')));
      }
      await load();
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => saving = false);
    }
  }

  Widget photoRow(List<String> urls, {VoidCallback? onAdd, void Function(int)? onRemove}) {
    return Wrap(
      spacing: 8,
      runSpacing: 8,
      children: [
        ...urls.asMap().entries.map((e) => Stack(
              children: [
                Image.network(e.value, width: 64, height: 64, fit: BoxFit.cover,
                    errorBuilder: (_, __, ___) => const SizedBox(width: 64, height: 64, child: Icon(Icons.broken_image))),
                if (onRemove != null && editable)
                  Positioned(
                    right: 0,
                    top: 0,
                    child: InkWell(
                      onTap: () => onRemove(e.key),
                      child: const CircleAvatar(radius: 10, child: Icon(Icons.close, size: 12)),
                    ),
                  ),
              ],
            )),
        if (onAdd != null && editable)
          OutlinedButton.icon(onPressed: onAdd, icon: const Icon(Icons.camera_alt), label: const Text('拍照')),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: Text(exec?['execution_no']?.toString() ?? '执行明细'),
      ),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.fromLTRB(
                AppSpacing.pageH,
                AppSpacing.md,
                AppSpacing.pageH,
                AppSpacing.xl,
              ),
              children: [
                if (hasLocalDraft)
                  const Padding(
                    padding: EdgeInsets.only(bottom: 8),
                    child: Text('存在未回传本地草稿，完成后将自动清除。', style: TextStyle(color: AppColors.warning)),
                  ),
                MeisListCard(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Expanded(
                            child: Text(
                              '${item?['device_name'] ?? ''} · ${item?['device_code'] ?? ''}',
                              style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15),
                            ),
                          ),
                          const SizedBox(width: 8),
                          MeisStatusChip(
                            '${opsExecStatusLabel(exec?['status'])} / ${opsExecItemStatusLabel(item?['status'])}',
                            emphasize: item?['status']?.toString() == 'confirmed',
                          ),
                        ],
                      ),
                      const SizedBox(height: 8),
                      Text(
                        '制单途径：${_channelLabel(exec?['create_channel'])} · 提交途径：${_channelLabel(exec?['submit_channel'])} · 修改途径：${_channelLabel(exec?['update_channel'])}',
                        style: const TextStyle(fontSize: 12, color: AppColors.textSecondary, height: 1.4),
                      ),
                      Text(
                        '审核途径：${_channelLabel(exec?['audit_channel'])}${_optionalChannel('删除途径', exec?['delete_channel'])}',
                        style: const TextStyle(fontSize: 12, color: AppColors.textSecondary, height: 1.4),
                      ),
                      Text(
                        '审核人：${_blankDash(exec?['auditor_name'])} · 审核时间：${_blankDash(exec?['audited_at'])}',
                        style: const TextStyle(fontSize: 12, color: AppColors.textSecondary, height: 1.4),
                      ),
                      Text(
                        '执行途径：${_channelLabel(item?['execution_channel'])} · 修改途径：${_channelLabel(item?['update_channel'])} · 确认途径：${_channelLabel(item?['confirm_channel'])}',
                        style: const TextStyle(fontSize: 12, color: AppColors.textSecondary, height: 1.4),
                      ),
                      if (item?['status']?.toString() == 'confirmed')
                        const Padding(
                          padding: EdgeInsets.only(top: 8),
                          child: Text(
                            '已确认，不可再修改',
                            style: TextStyle(color: AppColors.warning, fontSize: 13),
                          ),
                        ),
                    ],
                  ),
                ),
                const MeisSectionLabel('检查项'),
                ...results.map((r) => MeisListCard(
                      padding: const EdgeInsets.fromLTRB(14, 12, 14, 10),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(r.name, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15)),
                          if (r.content.isNotEmpty)
                            Padding(
                              padding: const EdgeInsets.only(top: 4),
                              child: Text(
                                r.content,
                                style: const TextStyle(fontSize: 12, color: AppColors.textSecondary),
                              ),
                            ),
                          const SizedBox(height: 8),
                          SegmentedButton<String>(
                            segments: const [
                              ButtonSegment(value: 'pass', label: Text('合格')),
                              ButtonSegment(value: 'fail', label: Text('异常')),
                              ButtonSegment(value: 'na', label: Text('不适用')),
                            ],
                            selected: {r.status == 'pending' ? 'pass' : r.status},
                            onSelectionChanged: !editable ? null : (s) => setState(() => r.status = s.first),
                          ),
                          if (editable) ...[
                            TextFormField(
                              initialValue: r.value,
                              decoration: const InputDecoration(labelText: '结果值'),
                              onChanged: (v) => r.value = v,
                            ),
                            TextFormField(
                              initialValue: r.remark,
                              decoration: const InputDecoration(labelText: '备注'),
                              onChanged: (v) => r.remark = v,
                            ),
                          ],
                          const SizedBox(height: 8),
                          const Text('检查项照片', style: TextStyle(fontSize: 12, color: AppColors.textSecondary)),
                          photoRow(
                            r.photos,
                            onAdd: () => addResultPhoto(r),
                            onRemove: (i) => setState(() => r.photos = [...r.photos]..removeAt(i)),
                          ),
                        ],
                      ),
                    )),
                const MeisSectionLabel('设备现场照片'),
                photoRow(
                  itemPhotos,
                  onAdd: addItemPhoto,
                  onRemove: (i) => setState(() => itemPhotos = [...itemPhotos]..removeAt(i)),
                ),
                const MeisSectionLabel('执行签名'),
                if (signatureUrl != null)
                  Padding(
                    padding: const EdgeInsets.only(bottom: AppSpacing.sm),
                    child: Image.network(signatureUrl!, height: 80, fit: BoxFit.contain,
                        errorBuilder: (_, __, ___) => const Text('签名已上传')),
                  ),
                if (editable)
                  OutlinedButton.icon(
                    onPressed: sign,
                    icon: const Icon(Icons.draw),
                    label: Text(signatureUrl == null ? '手写签名' : '重签'),
                  ),
                if (editable) ...[
                  const SizedBox(height: AppSpacing.lg),
                  OutlinedButton(
                    onPressed: saving ? null : saveLocalDraft,
                    child: const Text('保存本地草稿'),
                  ),
                  const SizedBox(height: AppSpacing.sm),
                  FilledButton(
                    onPressed: saving ? null : complete,
                    child: saving
                        ? const SizedBox(width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2))
                        : Text(hasLocalDraft ? '回传并$completeLabel' : completeLabel),
                  ),
                ],
                if (canConfirmItem) ...[
                  const SizedBox(height: AppSpacing.sm),
                  OutlinedButton(
                    onPressed: saving ? null : confirmItem,
                    child: const Text('确认本设备项'),
                  ),
                ],
              ],
            ),
    );
  }

  String _channelLabel(Object? raw) {
    final v = raw?.toString().trim() ?? '';
    if (v.isEmpty) return '—';
    const map = {'web': 'Web', 'app': 'App', 'mp': '小程序'};
    return map[v] ?? v;
  }

  String _optionalChannel(String label, Object? raw) {
    final v = raw?.toString().trim() ?? '';
    if (v.isEmpty) return '';
    return ' · $label：${_channelLabel(raw)}';
  }

  String _blankDash(Object? raw) {
    final v = raw?.toString().trim() ?? '';
    return v.isEmpty ? '—' : v;
  }
}

class _ResultRow {
  _ResultRow({
    required this.id,
    required this.name,
    required this.content,
    required this.status,
    required this.value,
    required this.remark,
    required this.photos,
    required this.rowVersion,
  });

  final String id;
  final String name;
  final String content;
  String status;
  String value;
  String remark;
  List<String> photos;
  final int rowVersion;
}
