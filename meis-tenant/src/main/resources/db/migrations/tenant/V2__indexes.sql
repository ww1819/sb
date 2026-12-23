-- MEIS indexes: CREATE INDEX + COMMENT ON INDEX（槽位 V2__indexes.sql）

CREATE INDEX idx_op_log_user ON sys_operation_log(user_id);
COMMENT ON INDEX idx_op_log_user IS '索引：操作日志.关联用户';

CREATE INDEX idx_op_log_time ON sys_operation_log(created_at DESC);
COMMENT ON INDEX idx_op_log_time IS '索引：操作日志.创建时间';

CREATE INDEX idx_category_parent ON medical_device_category(parent_code);
COMMENT ON INDEX idx_category_parent IS '索引：医疗器械分类.上级分类编码';

CREATE INDEX idx_device_dept ON medical_device(dept_id);
COMMENT ON INDEX idx_device_dept IS '索引：医疗设备台账.所属科室';

CREATE INDEX idx_device_status ON medical_device(device_status);
COMMENT ON INDEX idx_device_status IS '索引：医疗设备台账.设备运行状态';

CREATE INDEX idx_device_category ON medical_device(category_id);
COMMENT ON INDEX idx_device_category IS '索引：医疗设备台账.设备分类';

CREATE INDEX idx_device_enable_date ON medical_device(enable_date);
COMMENT ON INDEX idx_device_enable_date IS '索引：医疗设备台账.启用日期';

CREATE INDEX idx_check_item_device ON inventory_check_item(device_id);
COMMENT ON INDEX idx_check_item_device IS '索引：资产盘点明细.关联设备';

CREATE INDEX idx_wo_device ON repair_workorder(device_id);
COMMENT ON INDEX idx_wo_device IS '索引：维修工单.关联设备';

CREATE INDEX idx_wo_status ON repair_workorder(status);
COMMENT ON INDEX idx_wo_status IS '索引：维修工单.状态';

CREATE INDEX idx_wo_report_time ON repair_workorder(report_time DESC);
COMMENT ON INDEX idx_wo_report_time IS '索引：维修工单.报修时间';

CREATE INDEX idx_wo_assigned_user ON repair_workorder(assigned_user_id);
COMMENT ON INDEX idx_wo_assigned_user IS '索引：维修工单.指派负责人';

CREATE INDEX idx_maint_plan_device ON maintenance_plan(device_id);
COMMENT ON INDEX idx_maint_plan_device IS '索引：保养计划.关联设备';

CREATE INDEX idx_maint_plan_due ON maintenance_plan(next_due_date);
COMMENT ON INDEX idx_maint_plan_due IS '索引：保养计划.下次到期日';

CREATE INDEX idx_maint_record_device ON maintenance_record(device_id);
COMMENT ON INDEX idx_maint_record_device IS '索引：保养执行记录.关联设备';

CREATE INDEX idx_maint_record_time ON maintenance_record(execute_start_time DESC);
COMMENT ON INDEX idx_maint_record_time IS '索引：保养执行记录.执行开始时间';

CREATE INDEX idx_adverse_event_device ON adverse_event(device_id);
COMMENT ON INDEX idx_adverse_event_device IS '索引：adverse event.关联设备';

CREATE INDEX idx_adverse_event_time ON adverse_event(report_time DESC);
COMMENT ON INDEX idx_adverse_event_time IS '索引：adverse event.报修时间';

CREATE INDEX idx_metrology_device ON metrology_record(device_id);
COMMENT ON INDEX idx_metrology_device IS '索引：metrology record.关联设备';

CREATE INDEX idx_metrology_due ON metrology_record(next_due_date);
COMMENT ON INDEX idx_metrology_due IS '索引：metrology record.下次到期日';

CREATE INDEX idx_metrology_type_parent ON metrology_type(parent_id);
COMMENT ON INDEX idx_metrology_type_parent IS '索引：metrology type.上级类型';

CREATE INDEX idx_metrology_type_group ON metrology_type(classification_group);
COMMENT ON INDEX idx_metrology_type_group IS '索引：metrology type.分类维度';

CREATE INDEX idx_perf_test_device ON performance_test(device_id);
COMMENT ON INDEX idx_perf_test_device IS '索引：performance test.关联设备';

CREATE INDEX idx_usage_device ON device_usage_record(device_id);
COMMENT ON INDEX idx_usage_device IS '索引：device usage record.关联设备';

CREATE INDEX idx_usage_date ON device_usage_record(usage_date DESC);
COMMENT ON INDEX idx_usage_date IS '索引：device usage record.usage日期';

CREATE INDEX idx_cost_device ON device_cost_record(device_id);
COMMENT ON INDEX idx_cost_device IS '索引：device cost record.关联设备';

CREATE INDEX idx_cost_date ON device_cost_record(cost_date DESC);
COMMENT ON INDEX idx_cost_date IS '索引：device cost record.cost日期';

CREATE INDEX idx_cost_type ON device_cost_record(cost_type);
COMMENT ON INDEX idx_cost_type IS '索引：device cost record.cost type';

CREATE INDEX idx_benefit_device ON device_benefit_summary(device_id);
COMMENT ON INDEX idx_benefit_device IS '索引：device benefit summary.关联设备';

CREATE INDEX idx_benefit_period ON device_benefit_summary(summary_year, summary_month);
COMMENT ON INDEX idx_benefit_period IS '索引：device benefit summary.summary year';

CREATE INDEX idx_dict_type ON sys_dict(dict_type);
COMMENT ON INDEX idx_dict_type IS '索引：sys dict.dict type';

CREATE INDEX idx_notification_user ON sys_notification USING GIN(target_users);
COMMENT ON INDEX idx_notification_user IS '索引：sys notification.通知目标用户列表';

CREATE INDEX idx_notification_created ON sys_notification(created_at DESC);
COMMENT ON INDEX idx_notification_created IS '索引：sys notification.创建时间';

CREATE INDEX IF NOT EXISTS idx_purchase_acceptance_status ON purchase_acceptance(acceptance_status);
COMMENT ON INDEX idx_purchase_acceptance_status IS '索引：安装验收.安装验收状态';

CREATE INDEX IF NOT EXISTS idx_acceptance_member_acc ON purchase_acceptance_member(acceptance_id);
COMMENT ON INDEX idx_acceptance_member_acc IS '索引：purchase acceptance member.安装验收单';
CREATE INDEX IF NOT EXISTS idx_acceptance_device_acc ON purchase_acceptance_device(acceptance_id);
COMMENT ON INDEX idx_acceptance_device_acc IS '索引：安装验收设备明细.安装验收单';

CREATE INDEX IF NOT EXISTS idx_bidder_project ON purchase_bidder(project_id);
COMMENT ON INDEX idx_bidder_project IS '索引：purchase bidder.采购项目';

CREATE INDEX IF NOT EXISTS idx_plan_item_bid_supplier_item ON purchase_plan_item_bid_supplier(plan_item_id);
COMMENT ON INDEX idx_plan_item_bid_supplier_item IS '索引：计划明细招标供应商.计划明细';

CREATE INDEX IF NOT EXISTS idx_contract_item_contract ON purchase_contract_item(contract_id);
COMMENT ON INDEX idx_contract_item_contract IS '索引：采购合同设备明细.合同';

CREATE INDEX IF NOT EXISTS idx_complaint_project ON purchase_complaint(project_id);
COMMENT ON INDEX idx_complaint_project IS '索引：purchase complaint.采购项目';

CREATE INDEX IF NOT EXISTS idx_project_event ON purchase_project_event(project_id);
COMMENT ON INDEX idx_project_event IS '索引：purchase project event.采购项目';

CREATE INDEX IF NOT EXISTS idx_purchase_alert_type ON purchase_alert_snapshot(alert_type);
COMMENT ON INDEX idx_purchase_alert_type IS '索引：purchase alert snapshot.alert type';

CREATE INDEX IF NOT EXISTS idx_supplier_pinyin_code ON supplier(pinyin_code);
COMMENT ON INDEX idx_supplier_pinyin_code IS '索引：供应商.拼音简码（检索）';

CREATE INDEX IF NOT EXISTS idx_manufacturer_pinyin_code ON manufacturer(pinyin_code);
COMMENT ON INDEX idx_manufacturer_pinyin_code IS '索引：生产厂商.拼音简码（检索）';

CREATE INDEX IF NOT EXISTS idx_device_next_calibration ON medical_device(next_calibration_date);
COMMENT ON INDEX idx_device_next_calibration IS '索引：医疗设备台账.下次检定日期';

CREATE INDEX IF NOT EXISTS idx_device_service_expiry ON medical_device(service_expiry_date);
COMMENT ON INDEX idx_device_service_expiry IS '索引：医疗设备台账.使用年限到期日';

CREATE INDEX IF NOT EXISTS idx_wo_event_wo ON repair_workorder_event(workorder_id, created_at);
COMMENT ON INDEX idx_wo_event_wo IS '索引：维修工单事件.工单+时间';

CREATE INDEX IF NOT EXISTS idx_wo_process_wo ON repair_workorder_process(workorder_id, created_at);
COMMENT ON INDEX idx_wo_process_wo IS '索引：维修工单流程记录.工单+时间';

CREATE INDEX IF NOT EXISTS idx_power_reading_tag_read_at ON power_current_reading(tag_id, read_at DESC);
COMMENT ON INDEX idx_power_reading_tag_read_at IS '索引：电流读数.标签+读取时间';

CREATE INDEX IF NOT EXISTS idx_power_reading_station_read_at ON power_current_reading(station_id, read_at DESC);
COMMENT ON INDEX idx_power_reading_station_read_at IS '索引：电流读数.基站+读取时间';

CREATE INDEX IF NOT EXISTS idx_power_tag_bind_log_tag ON power_tag_bind_log(tag_id, bound_at DESC);
COMMENT ON INDEX idx_power_tag_bind_log_tag IS '索引：标签绑定历史.标签+绑定时间';

CREATE INDEX IF NOT EXISTS idx_sys_entity_change_log_entity
    ON sys_entity_change_log (entity_type, entity_id, created_at DESC);
COMMENT ON INDEX idx_sys_entity_change_log_entity IS '索引：实体变更记录.类型+实体+时间';

CREATE INDEX IF NOT EXISTS idx_wo_segment_wo ON repair_workorder_segment(workorder_id, started_at);
COMMENT ON INDEX idx_wo_segment_wo IS '索引：维修进程段.工单+开始时间';

CREATE INDEX IF NOT EXISTS idx_wo_segment_user_seg ON repair_workorder_segment_user(segment_id);
COMMENT ON INDEX idx_wo_segment_user_seg IS '索引：进程段参与工程师.段';
CREATE INDEX IF NOT EXISTS idx_wo_segment_user_uid ON repair_workorder_segment_user(user_id);
COMMENT ON INDEX idx_wo_segment_user_uid IS '索引：进程段参与工程师.用户';

CREATE INDEX IF NOT EXISTS idx_wo_segment_part_seg ON repair_workorder_segment_part(segment_id);
COMMENT ON INDEX idx_wo_segment_part_seg IS '索引：维修进程段配件.关联进程段';

CREATE INDEX IF NOT EXISTS idx_wo_event_device ON repair_workorder_event(device_id);
CREATE INDEX IF NOT EXISTS idx_wo_process_device ON repair_workorder_process(device_id);
CREATE INDEX IF NOT EXISTS idx_wo_segment_device ON repair_workorder_segment(device_id);
CREATE INDEX IF NOT EXISTS idx_wo_segment_part_device ON repair_workorder_segment_part(device_id);
CREATE INDEX IF NOT EXISTS idx_spare_part_pinyin_code ON spare_part(pinyin_code);
COMMENT ON INDEX idx_spare_part_pinyin_code IS '索引：配件档案.拼音简码';

CREATE INDEX IF NOT EXISTS idx_medical_device_pinyin_code ON medical_device(pinyin_code);
COMMENT ON INDEX idx_medical_device_pinyin_code IS '索引：设备台账.拼音简码（检索）';

CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_plan_item_order_no
    ON purchase_plan_item(order_no) WHERE order_no IS NOT NULL;
COMMENT ON INDEX uk_purchase_plan_item_order_no IS '唯一：采购计划明细.订单号';

CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_plan_item_bidding_no
    ON purchase_plan_item(bidding_no) WHERE bidding_no IS NOT NULL;
COMMENT ON INDEX uk_purchase_plan_item_bidding_no IS '唯一：采购计划明细.招标单号';

-- ---------- 附录 W.6：明细业务单号查询索引（2026-07-22） ----------
CREATE INDEX IF NOT EXISTS idx_entry_item_entry_no ON device_entry_item(entry_no);
CREATE INDEX IF NOT EXISTS idx_outbound_item_outbound_no ON device_outbound_item(outbound_no);
CREATE INDEX IF NOT EXISTS idx_return_item_return_no ON device_return_item(return_no);
CREATE INDEX IF NOT EXISTS idx_goods_return_item_return_no ON device_goods_return_item(return_no);
CREATE INDEX IF NOT EXISTS idx_inv_check_item_check_no ON inventory_check_item(check_no);
CREATE INDEX IF NOT EXISTS idx_wo_event_wo_no ON repair_workorder_event(wo_no);
CREATE INDEX IF NOT EXISTS idx_wo_process_wo_no ON repair_workorder_process(wo_no);
CREATE INDEX IF NOT EXISTS idx_wo_segment_wo_no ON repair_workorder_segment(wo_no);
CREATE INDEX IF NOT EXISTS idx_spare_usage_wo_no ON spare_part_usage(wo_no);
CREATE INDEX IF NOT EXISTS idx_metrology_exec_item_exec_no ON metrology_execution_item(execution_no);
CREATE INDEX IF NOT EXISTS idx_shared_fee_loan_no ON shared_device_fee(loan_no);
CREATE INDEX IF NOT EXISTS idx_shared_fee_device ON shared_device_fee(device_id);

-- ---------- 附录 W.6 P2 索引（2026-07-22） ----------
CREATE INDEX IF NOT EXISTS idx_contract_item_contract_code ON purchase_contract_item(contract_code);
CREATE INDEX IF NOT EXISTS idx_acceptance_item_acceptance_no ON purchase_acceptance_item(acceptance_no);
CREATE INDEX IF NOT EXISTS idx_maint_exec_result_exec_no ON maintenance_execution_result(execution_no);
CREATE INDEX IF NOT EXISTS idx_pm_exec_result_exec_no ON pm_execution_result(execution_no);
CREATE INDEX IF NOT EXISTS idx_insp_exec_result_exec_no ON inspection_execution_result(execution_no);
CREATE INDEX IF NOT EXISTS idx_metro_exec_result_exec_no ON metrology_execution_result(execution_no);
CREATE INDEX IF NOT EXISTS idx_wo_segment_user_wo_no ON repair_workorder_segment_user(wo_no);
CREATE INDEX IF NOT EXISTS idx_insp_record_device_code ON inspection_record(device_code);

-- ---------- AST-WRN-02：设备维保信息主从 ----------
CREATE INDEX IF NOT EXISTS idx_device_warranty_dates ON device_warranty(start_date, end_date);
COMMENT ON INDEX idx_device_warranty_dates IS '索引：维保信息.起止日期';
CREATE INDEX IF NOT EXISTS idx_device_warranty_supplier ON device_warranty(supplier_id);
COMMENT ON INDEX idx_device_warranty_supplier IS '索引：维保信息.维保公司';
CREATE INDEX IF NOT EXISTS idx_device_warranty_device_warranty ON device_warranty_device(warranty_id);
COMMENT ON INDEX idx_device_warranty_device_warranty IS '索引：维保覆盖设备.维保头';
CREATE INDEX IF NOT EXISTS idx_device_warranty_device_device ON device_warranty_device(device_id);
COMMENT ON INDEX idx_device_warranty_device_device IS '索引：维保覆盖设备.设备';
CREATE UNIQUE INDEX IF NOT EXISTS uk_device_warranty_device_active
    ON device_warranty_device(warranty_id, device_id) WHERE is_deleted = 0;
COMMENT ON INDEX uk_device_warranty_device_active IS '唯一：同一维保包内设备不重复（未软删）';

-- ---------- AST-OWN-01 / AST-PART-01 / AST-LOC-01 ----------
CREATE INDEX IF NOT EXISTS idx_own_period_device ON device_ownership_period(device_id);
COMMENT ON INDEX idx_own_period_device IS '索引：归属区间.设备';
CREATE INDEX IF NOT EXISTS idx_own_period_from ON device_ownership_period(effective_from);
COMMENT ON INDEX idx_own_period_from IS '索引：归属区间.生效起';
CREATE INDEX IF NOT EXISTS idx_own_period_confirm ON device_ownership_period(confirm_status);
COMMENT ON INDEX idx_own_period_confirm IS '索引：归属区间.确认状态';

CREATE INDEX IF NOT EXISTS idx_part_repl_device ON device_part_replacement(device_id);
COMMENT ON INDEX idx_part_repl_device IS '索引：非维修换件.设备';
CREATE INDEX IF NOT EXISTS idx_part_repl_replaced_at ON device_part_replacement(replaced_at);
COMMENT ON INDEX idx_part_repl_replaced_at IS '索引：非维修换件.更换时间';
CREATE INDEX IF NOT EXISTS idx_part_repl_confirm ON device_part_replacement(confirm_status);
COMMENT ON INDEX idx_part_repl_confirm IS '索引：非维修换件.确认状态';

CREATE INDEX IF NOT EXISTS idx_loc_period_device ON device_location_period(device_id);
COMMENT ON INDEX idx_loc_period_device IS '索引：位置区间.设备';
CREATE INDEX IF NOT EXISTS idx_loc_period_from ON device_location_period(effective_from);
COMMENT ON INDEX idx_loc_period_from IS '索引：位置区间.生效起';
CREATE INDEX IF NOT EXISTS idx_loc_period_confirm ON device_location_period(confirm_status);
COMMENT ON INDEX idx_loc_period_confirm IS '索引：位置区间.确认状态';

-- ---------- AST-GAP-REVIEW-01：证照/培训/档案/UDI 史 ----------
CREATE INDEX IF NOT EXISTS idx_device_license_device ON device_license(device_id);
COMMENT ON INDEX idx_device_license_device IS '索引：设备证照.设备';
CREATE INDEX IF NOT EXISTS idx_device_license_type ON device_license(license_type);
COMMENT ON INDEX idx_device_license_type IS '索引：设备证照.类型';
CREATE INDEX IF NOT EXISTS idx_device_license_expiry ON device_license(expiry_date);
COMMENT ON INDEX idx_device_license_expiry IS '索引：设备证照.有效期';

CREATE INDEX IF NOT EXISTS idx_device_training_device ON device_training_auth(device_id);
COMMENT ON INDEX idx_device_training_device IS '索引：培训授权.设备';
CREATE INDEX IF NOT EXISTS idx_device_training_user ON device_training_auth(user_id);
COMMENT ON INDEX idx_device_training_user IS '索引：培训授权.人员';
CREATE INDEX IF NOT EXISTS idx_device_training_expiry ON device_training_auth(expiry_date);
COMMENT ON INDEX idx_device_training_expiry IS '索引：培训授权.有效期';

CREATE INDEX IF NOT EXISTS idx_device_archive_device ON device_archive_file(device_id);
COMMENT ON INDEX idx_device_archive_device IS '索引：设备档案.设备';
CREATE INDEX IF NOT EXISTS idx_device_archive_type ON device_archive_file(archive_type);
COMMENT ON INDEX idx_device_archive_type IS '索引：设备档案.类型';

CREATE INDEX IF NOT EXISTS idx_device_udi_hist_device ON device_udi_history(device_id);
COMMENT ON INDEX idx_device_udi_hist_device IS '索引：UDI 历史.设备';
CREATE INDEX IF NOT EXISTS idx_device_udi_hist_from ON device_udi_history(effective_from);
COMMENT ON INDEX idx_device_udi_hist_from IS '索引：UDI 历史.生效起';
CREATE INDEX IF NOT EXISTS idx_ext_asset_disp_device ON external_asset_disposition(device_id);
COMMENT ON INDEX idx_ext_asset_disp_device IS '索引：外部处置.设备';
CREATE INDEX IF NOT EXISTS idx_ext_asset_disp_sync ON external_asset_disposition(sync_status);
COMMENT ON INDEX idx_ext_asset_disp_sync IS '索引：外部处置.同步状态';

-- AST-DUP-03：仓单/盘点活跃明细业务键唯一
CREATE UNIQUE INDEX IF NOT EXISTS uk_outbound_item_device_alive
    ON device_outbound_item (outbound_id, device_id)
    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_return_item_device_alive
    ON device_return_item (return_id, device_id)
    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_goods_return_item_device_alive
    ON device_goods_return_item (return_id, device_id)
    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_inventory_item_device_alive
    ON inventory_check_item (check_id, device_id)
    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL;
COMMENT ON INDEX uk_outbound_item_device_alive IS '唯一：出库明细未删行(outbound_id,device_id)';
COMMENT ON INDEX uk_return_item_device_alive IS '唯一：退库明细未删行(return_id,device_id)';
COMMENT ON INDEX uk_goods_return_item_device_alive IS '唯一：退货明细未删行(return_id,device_id)';
COMMENT ON INDEX uk_inventory_item_device_alive IS '唯一：盘点明细未删行(check_id,device_id)';

-- PUR-TRACE-SLOT-01
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_unit_slot_no ON purchase_unit_slot(slot_no) WHERE is_deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_unit_slot_chain_seq ON purchase_unit_slot(chain_id, unit_seq) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_unit_slot_chain ON purchase_unit_slot(chain_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_unit_slot_plan ON purchase_unit_slot(plan_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_unit_slot_device ON purchase_unit_slot(device_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_unit_slot_pre ON purchase_unit_slot(pre_device_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_unit_slot_serial ON purchase_unit_slot(serial_number) WHERE is_deleted = 0;

-- SYS-USER-DEPT-PERIOD-01
CREATE INDEX IF NOT EXISTS idx_user_dept_period_user ON sys_user_dept_period(user_id);
COMMENT ON INDEX idx_user_dept_period_user IS '索引：人员科室区间.工作人员';
CREATE INDEX IF NOT EXISTS idx_user_dept_period_from ON sys_user_dept_period(effective_from);
COMMENT ON INDEX idx_user_dept_period_from IS '索引：人员科室区间.生效起';
CREATE INDEX IF NOT EXISTS idx_user_dept_period_confirm ON sys_user_dept_period(confirm_status);
COMMENT ON INDEX idx_user_dept_period_confirm IS '索引：人员科室区间.确认状态';
CREATE INDEX IF NOT EXISTS idx_user_dept_period_dept ON sys_user_dept_period(dept_id);
COMMENT ON INDEX idx_user_dept_period_dept IS '索引：人员科室区间.科室';

-- SYS-USER-WH-PERIOD-01
CREATE INDEX IF NOT EXISTS idx_user_wh_period_user ON sys_user_warehouse_period(user_id);
COMMENT ON INDEX idx_user_wh_period_user IS '索引：人员仓库区间.工作人员';
CREATE INDEX IF NOT EXISTS idx_user_wh_period_from ON sys_user_warehouse_period(effective_from);
COMMENT ON INDEX idx_user_wh_period_from IS '索引：人员仓库区间.生效起';
CREATE INDEX IF NOT EXISTS idx_user_wh_period_confirm ON sys_user_warehouse_period(confirm_status);
COMMENT ON INDEX idx_user_wh_period_confirm IS '索引：人员仓库区间.确认状态';
CREATE INDEX IF NOT EXISTS idx_user_wh_period_wh ON sys_user_warehouse_period(warehouse_id);
COMMENT ON INDEX idx_user_wh_period_wh IS '索引：人员仓库区间.仓库';

-- AST-MANAGE-DEPT-PERIOD-01 / SYS-MASTER-ORG-PERIOD-01
CREATE INDEX IF NOT EXISTS idx_dev_mgr_dept_period_dev ON device_manage_dept_period(device_id);
CREATE INDEX IF NOT EXISTS idx_dev_mgr_dept_period_from ON device_manage_dept_period(effective_from);
CREATE INDEX IF NOT EXISTS idx_dev_mgr_dept_period_confirm ON device_manage_dept_period(confirm_status);
CREATE INDEX IF NOT EXISTS idx_dev_status_period_dev ON device_status_period(device_id);
CREATE INDEX IF NOT EXISTS idx_dev_status_period_from ON device_status_period(effective_from);
CREATE INDEX IF NOT EXISTS idx_dev_status_period_confirm ON device_status_period(confirm_status);
CREATE INDEX IF NOT EXISTS idx_dept_campus_period_dept ON department_campus_period(dept_id);
CREATE INDEX IF NOT EXISTS idx_dept_parent_period_dept ON department_parent_period(dept_id);
CREATE INDEX IF NOT EXISTS idx_dept_manager_period_dept ON department_manager_period(dept_id);
CREATE INDEX IF NOT EXISTS idx_wh_campus_period_wh ON warehouse_campus_period(warehouse_id);
CREATE INDEX IF NOT EXISTS idx_wh_dept_period_wh ON warehouse_dept_period(warehouse_id);
CREATE INDEX IF NOT EXISTS idx_wh_manager_period_wh ON warehouse_manager_period(warehouse_id);


