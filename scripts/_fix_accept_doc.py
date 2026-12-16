# -*- coding: utf-8 -*-
"""Restore docs from second copy, repair \\a/\\t escape corruption, write ACCEPT-01."""
from pathlib import Path
import re

p = Path(r"d:\sb_project\sb\docs\meis-requirements.md")
raw = p.read_bytes()
bom = b"\xef\xbb\xbf"
t = raw.decode("utf-8-sig")

second = t.find("# MEIS", 1)
if second < 0:
    raise SystemExit("second copy not found")
clean = t[second:]

# Repair Python-string escape damage (\a \b \t \v ...)
clean = clean.replace("\x07", "a")  # \a
clean = clean.replace("\x08", "b")  # \b
clean = clean.replace("\x0b", "v")  # \v
clean = clean.replace("\x0c", "f")  # \f
# Only the known false tabs from \terminated / \trace
clean = clean.replace("\terminated", "terminated")
clean = clean.replace("\trace", "trace")

if re.search(r"[\x00-\x08\x0b\x0c\x0e-\x1f]", clean):
    bad = sorted(set(re.findall(r"[\x00-\x08\x0b\x0c\x0e-\x1f]", clean)))
    raise SystemExit(f"control remains: {bad!r}")

needle = "| 2.438 | 2026-12-16 | — | PUR-APPLY-SPLIT：驳回=审批、打回=处理；申请清出通过/确认/作废等高权限按钮 |"
row439 = "| 2.439 | 2026-12-16 | — | PUR-APPLY-ACCEPT-01：受理固化+处理只读仅关联台账+打回填报快照 |"
if "2.439" not in clean:
    if needle not in clean:
        raise SystemExit("2.438 row not found")
    clean = clean.replace(needle, row439 + "\n" + needle, 1)

anchor = "| **通过 / 驳回** | — | — | 有 |"
aidx = clean.rfind(anchor)
if aidx < 0:
    raise SystemExit("matrix anchor missing")
aline = clean.find("\n", aidx)
head = clean[: aline + 1]

section = """
**页签保活**：处理/申请页创建时冻结 `isHandle`，禁止依赖失活后 `route.path`（PLT-TAB-01），避免查看等按钮无响应。

#### PUR-APPLY-ACCEPT-01 受理固化 + 处理只读 + 打回快照（定稿 2026-12-16）

**状态**：已确认并落地。

| 概念 | 说明 |
|------|------|
| **受理** | 设备科预审固化科室填报；状态未受理/`none`、已受理/`accepted`；记 `accepted_at/by/by_name` + `accept_channel` |
| **确认** | 现有 `apply_confirm_status` 终锁（会签/审完后）；与受理划界 |
| **打回** | 处理侧退回科室；落 `return` 填报快照后 `rejected`，清空受理；重提后须再次受理 |

**处理详情**：头表+明细只读（禁止改数量/单价）；无「添加明细 / 从台账添加 / 保存」；行内仅 **关联台账 / 查看关联**（未确认未作废时可写关联）。

**门禁**：未受理不可系统审批通过、不可「审核完成」、不可写会签进程；后端 400「请先受理」。

**快照表** `purchase_plan_fill_snapshot`：`snapshot_type`=`accept`|`return`；`payload` JSONB（主表关键+明细）；不入 EntityChangeLog TRACKED，事件走 `DocChangeLog`（`accept` / `return`）。

**API**：`POST /purchase/plan/{id}/accept`；打回沿用 `reject-audit`（先快照）；`GET /purchase/plan/{id}/fill-snapshots`。
"""

out = head + section
assert out.count("# MEIS") == 1
assert "1.处理内不应该有这些功能" not in out
assert "audit_result=passed" in out
assert "aborted" in out
assert "2.439" in out

data = out.encode("utf-8")
if raw.startswith(bom):
    data = bom + data
p.write_bytes(data)
print("OK lines", out.count("\n") + 1)
print(out[-300:])
