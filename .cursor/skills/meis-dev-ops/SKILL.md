---
name: meis-dev-ops
description: Starts, stops, rebuilds, health-checks, and scans the MEIS local stack using scripts/bs. Use when backend or Web is down, after code changes that need a new jar, when running read-only scans or tenant_test write smoke, or when verifying gateway 8080 and Web 5173.
---

# MEIS 启停与扫描

脚本在 `scripts/bs/`。服务以 `java -jar *-1.0.0-SNAPSHOT.jar` 运行。

## 启停与打包

- 启动：`scripts/bs/start.ps1`（不自动 package）。
- 停止：`scripts/bs/stop.ps1`。
- 改后端后：先 `stop.ps1`，再 `scripts/bs/build.ps1` 或 `restart.ps1 -Build`，再启动。jar 被占用时 package 会失败，禁止继续跑旧包。
- Web：`meis-web` 下 `npm run dev`，默认 `http://localhost:5173/`。
- 健康检查：`scripts/bs/health-check.ps1`。网关默认 `http://127.0.0.1:8080`。
- Redis 与 PostgreSQL 须先可用。结构补全可由 start 调用 `ensure-tenant-tables.ps1`；该脚本不跑 `R__data_fix.sql`。

## 扫描

- 只读：`scripts/bs/scan-readonly.ps1`。默认可读 `tenant_demo`，禁止混入写操作。报告在 `reports/scan-*`。
- 写冒烟：`scripts/bs/scan-write-e2e.ps1`。只写 `tenant_test`，禁止写 `tenant_demo`。
- 登录默认 `admin` / `admin123`。

## 本机注意

- PowerShell 向 `psql -c` 传中文会 UTF8 失败；含中文 SQL 用 UTF8 文件 + `psql -f`，或 `U&'...'`。
- 查库前设置 `PGPASSWORD`。
- 直开深层前端路由会回到 dashboard，验收时用菜单搜索或 SPA 路由跳转。
