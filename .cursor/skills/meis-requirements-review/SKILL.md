---
name: meis-requirements-review
description: Reviews MEIS requirements before coding, clarifies ambiguity, writes confirmed specs into docs/meis-requirements.md, and dual-writes reusable conventions. Use when the user asks to add, change, introduce, or evaluate a feature, workflow, skill, or convention, or when a request is still unconfirmed.
---

# MEIS 需求审查

附录 Q 与 `.cursor/rules/requirements-delivery-flow.mdc` 优先。本 Skill 只写审查步骤，不改交付顺序。

## 何时先停

有风险、歧义、漏洞或与现有架构冲突时，先提醒并澄清，**不要直接开发**。

## 步骤

1. 判断需求是否合理、可落地。
2. 主需求本身 OK、但常连带相邻能力时，主动提醒衍生项；确认后再写入文档或第 7 章待开发池。
3. 适合固化为约定时，确认后写入附录 Q，并双写 `docs/reusable-engineering-conventions.md`。
4. 同一思路可提升其他模块时，先提示范围；确认后再批量修补。
5. 用户确认后，把定稿写入 `docs/meis-requirements.md`（附录或对应章节），再开发。
6. 合理但暂缓的需求记入第 7 章，编号 `BACKLOG-{模块}-{序号}`。

## 禁止

- 未确认就改业务代码。
- 用外部工作流替换「审查 → 文档 → 开发 → 自检」。
- 整包导入公开 Skill 合集。后续若再引入其他 Skill，须先审查并写入文档。

## 咨询类请求

只问方案、语言或可行性、且未要求改系统时：答复结论即可，不写文档、不改代码。
