import 'package:flutter_test/flutter_test.dart';
import 'package:meis_mobile/shared/utils/status_labels.dart';

void main() {
  test('risk_level and duplicate-safe catalog resolve Chinese labels', () {
    expect(resolveStatusLabel('risk_level', 'high'), '高风险');
    expect(resolveStatusLabel('apply_confirm_status', 'confirmed'), '已确认');
    expect(resolveStatusLabel('power_station_status', 'online'), '在线');
    expect(entityChangeActionLabel('update'), '修改');
    expect(inventoryCheckStatusLabel('in_progress'), '盘点中');
    expect(resolveStatusLabelAny(const ['ops_execution_status', 'maintain_exec_status'], 'pending'), '待执行');
    expect(resolveStatusLabel('ops_source_type', 'from_plan'), '计划生成');
    expect(resolveStatusLabel('ops_source_type', 'ad_hoc'), '直开');
    expect(resolveStatusLabel('lock_status', 'closed'), '合扣锁闭');
    expect(resolveStatusLabel('purchase_param_status', 'submitted'), '已提交');
    expect(resolveStatusLabel('scrap_status', 'approved'), '已批准');
  });

  test('unknown code stays marked instead of raw silent pass-through', () {
    expect(resolveStatusLabel('risk_level', 'no_such'), '未知(no_such)');
    expect(resolveStatusLabel('risk_level', null), '—');
  });
}
