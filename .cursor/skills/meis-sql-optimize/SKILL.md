---
name: meis-sql-optimize
description: Optimizes MEIS PostgreSQL queries with a measure-first EXPLAIN workflow, covering N+1 reads, ledger list joins, lifecycle projection SQL, and index changes through Flyway slots. Use when tuning SQL, reading EXPLAIN plans, fixing slow APIs, or adding indexes.
---

# MEIS SQL 优化

先测量再改写。附录 Q、附录 D.6 与 `meis-schema-dict` 优先。借鉴公开 PostgreSQL 优化流程，但不整包导入外部 Skill。

## 步骤

1. **定位**：确认慢在哪条 SQL、调用次数和总耗时。循环里的单条查询优先于单次大 SQL。
2. **取证**：只读语句用 `EXPLAIN (ANALYZE, BUFFERS)`。写语句只用 `EXPLAIN`，或放在会回滚的事务里。
3. **诊断**：看 Seq Scan、行数估计偏差、Nested Loop 放大、磁盘排序、以及 Java 侧按 ID 逐条查询。
4. **改写**：优先消除 N+1、让条件可走索引、列表先分页再对本页补名称。一次只改一类问题。
5. **索引**：有计划证据后再加。写入 `V2__indexes.sql`，并升结构版本。
6. **复核**：重跑计划或接口耗时，确认热点下降。测例须覆盖正常路径和空集合。

## 本库约束

- 库：PostgreSQL，多租户 schema。只读扫描可读 `tenant_demo`；写验证只写 `tenant_test`。
- `psql` 前设置 `PGPASSWORD`。含中文的 SQL 用 UTF8 文件 + `psql -f`。
- 读接口过滤已软删。列表禁止行级 N+1。
- 禁止未看计划就加索引，禁止对生产做无回滚的 `EXPLAIN ANALYZE` 写语句。

## 常用入口

- 台账列表：`AssetDeviceController.page`
- 设备历程投影：`DeviceLifecycleService.lifecycle`
- 历程图：`PurchaseHistoryGraphService`
