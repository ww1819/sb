---
name: meis-delivery-qa
description: Runs MEIS delivery self-check in the required order: CRUD and interaction gap scan, baseline check, then tests including error cases. Use when finishing a feature, fixing a defect, or preparing delivery writeback for MEIS backend, Web, App, or mini-program.
---

# MEIS 交付自检

顺序固定，不得跳过测例直接标完成。细则见 `docs/meis-requirements.md` 附录 Q、PLT-DELIVER-QA-01、附录 E，以及约定包 §1.5 / §7。

## 固定顺序

1. **CRUD / 交互缺口扫描并修补**
   - 后端：列表/详情、创建、更新、删除、校验、权限、软删、关联约束、错误返回；读接口过滤已软删。
   - 前端：操作入口、表单/抽屉、只读与可编边界、按钮显隐、提示、字典/外键中文、与 API 契约一致。
   - 「查看」须真只读；业务单据须齐新增、修改、查看，有明细的还须齐明细增删改。
   - 状态/枚举须中文；强业务主数据外键须「编码 名称」。
2. **基线检查**
   - 新表通检、审计姓名、单据冗余、途径列、结构版本、主数据变更快照。
   - 库表变更必须进固定迁库槽位。
   - Web 与移动端已共有功能的字段或分支扩展须同批改已有入口的端。
3. **补全测例并跑通**
   - 后端单测/模块测试优先，须含异常与错误处理。
   - 前端有测则同批。失败修到绿再收口。
   - PowerShell 下 Maven `-Dtest=A,B` 的逗号须加引号。

## 收口

- 改过界面或交互时，继续读 `meis-browser-verify`。
- 需要启停、打包、扫描时，继续读 `meis-dev-ops`。
- 发现缺口当场修补后再结束。
- 文档状态改为已交付；缺口入 BACKLOG 须点名。
- 用户未要求时不要 commit。
