---
name: meis-schema-dict
description: Applies MEIS schema changes through fixed Flyway slots, bumps structure version, and seeds dictionaries plus Web/App/mini-program catalogs. Use when adding tables or columns, changing enums or status codes, writing R__data_fix, or updating meis-schema-structure.properties.
---

# MEIS 迁库与字典

库表变更必须进固定迁库槽位，禁止碎片脚本。细则见 `docs/meis-requirements.md` 附录 D.6、F、PLT-MENU-01、PLT-DICT-SEED-01、PLT-SCHEMA-VER-01。

## 固定槽位

路径：`meis-tenant/src/main/resources/db/migrations/{public,tenant}/`

| 职责 | 文件 |
|------|------|
| 建表 | `V1__tables.sql` |
| 索引 | `V2__indexes.sql` |
| 业务补列 | tenant `R__columns_biz.sql`；七列 `R__columns_audit.sql` |
| 字典/回填 | tenant `R__data_fix.sql` |
| 菜单 | 仅 public `R__menus.sql` |

改 `V1__tables` / `V2__indexes` / `R__columns_audit` / `R__columns_biz` 后，同步把 `meis-schema-structure.properties` 与 `application.yml` 的结构版本 +1。

## 字典与中文

新增或扩展状态机、结果码、分类枚举时，同一变更须：

1. 写入 tenant `R__data_fix.sql` 字典种子。
2. 同步 `meis-web/src/i18n/statusCatalog.zh-CN.ts`、`meis-mobile/lib/shared/utils/status_labels.dart`、`meis-mp/src/utils/statusLabels.ts`。
3. 页面使用正确 `dictType`，避免 `未知(码)`。

`ensure-tenant-tables.ps1` 不跑 `R__data_fix.sql`。字典与回填靠 meis-tenant Flyway，改种子后须让 tenant 重新应用迁移。

## 新表通检

- 标准七列、软删、姓名快照、读接口过滤已软删。
- 主数据接入 `EntityChangeLogService`，快照字段写入附录 T.5。
- 多端写须加 `*_channel`；禁止把 android/ios 并入 channel 枚举。
