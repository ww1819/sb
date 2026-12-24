---
name: meis-browser-verify
description: Verifies MEIS Web UI changes in the browser end to end, including login, menu navigation, view-only drawers, and dialogs. Use when implementing or fixing Web layout, routing, forms, lists, or rendered data, or when delivery requires browser acceptance.
---

# MEIS 浏览器验收

改了 Web 的界面、布局、路由、状态或展示数据后，须在浏览器按真实用户路径走通，再宣布完成。单张截图不算验收。

## 准备

- Web：`http://localhost:5173/`。网关：`http://127.0.0.1:8080`。
- 登录：`admin` / `admin123`。
- 视口建议 1600×900。结束后清设备指标并 unlock。
- 直开深层路由会回到 dashboard。用 Ctrl+K、菜单搜索，或 SPA `router.push`。

## 操作

1. 走通本次改动的主路径：打开、填写、提交、再打开核对。
2. 核对其它读取同一状态的页面。
3. 覆盖空态、错误态、查看态。查看态不得留下新增、修改、删除及明细写入口。
4. 状态须中文；强业务外键须「编码 名称」。
5. 验收默认只读 `tenant_demo`。写操作只落 `tenant_test`。

## 本系统交互

- Element Plus 下拉若 `browser_click` 被拦截，改 DOM click。
- 查看按钮若被分页挡住，改 DOM click。
- 关闭组包或单据详情时，不要点到设备查看弹窗的「关闭」。
- 顶栏页签切换应保活；侧栏再开才刷新。

## 无法用浏览器时

用测试、curl 或渲染脚本做最接近的替代，并说明未能在浏览器核到的部分。
