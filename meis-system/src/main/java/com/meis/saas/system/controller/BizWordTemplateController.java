package com.meis.saas.system.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * PLT-APPLY-01 / DEV-BATCH-02：院方 Word 套打模板配置。
 */
@RestController
@RequestMapping("/api/system/biz-word-template")
@RequiredArgsConstructor
public class BizWordTemplateController {
    private static final String TABLE = "biz_word_template";
    private static final Set<String> BIZ_TYPES = Set.of(
            "purchase_plan", "repair_high_apply", "purchase_param", "purchase_bargain");

    private final JdbcTemplate jdbc;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String biz_type) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "t"));
        List<Object> args = new ArrayList<>();
        if (biz_type != null && !biz_type.isBlank()) {
            where.append(" AND t.biz_type = ? ");
            args.add(biz_type.trim());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (t.title ILIKE ? OR t.file_name ILIKE ?) ");
            args.add(kw);
            args.add(kw);
        }
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM biz_word_template t " + where, Long.class, args.toArray());
        int offset = (query.getPage() - 1) * query.getSize();
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.getSize());
        pageArgs.add(offset);
        var rows = jdbc.queryForList(
                "SELECT t.* FROM biz_word_template t " + where
                        + " ORDER BY t.biz_type, t.updated_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return Result.ok(new PageResult<>(rows, total != null ? total : 0L, query.getPage(), query.getSize()));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(load(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "system", description = "新增 Word 模板")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        String bizType = normalizeBizType(body.get("biz_type"));
        String title = str(body.get("title"));
        String fileUrl = str(body.get("file_url"));
        if (title == null || title.isBlank()) throw new BizException(400, "请填写模板标题");
        if (fileUrl == null || fileUrl.isBlank()) throw new BizException(400, "请上传模板文件");
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, row);
        jdbc.update("""
                INSERT INTO biz_word_template (
                  id, biz_type, title, file_url, file_name, is_active, remark,
                  created_by, created_by_name, is_deleted
                ) VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?::uuid, ?, 0)
                """,
                id, bizType, title.trim(), fileUrl,
                str(body.get("file_name")),
                body.get("is_active") == null || Boolean.TRUE.equals(body.get("is_active"))
                        || "true".equalsIgnoreCase(String.valueOf(body.get("is_active"))),
                body.get("remark"),
                row.get("created_by"), row.get("created_by_name"));
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "create_channel");
        return Result.ok(load(id));
    }

    @PutMapping("/{id}")
    @Transactional
    @OperationLog(module = "system", description = "修改 Word 模板")
    public Result<Map<String, Object>> update(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        load(id);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (body.containsKey("biz_type")) {
            sets.add("biz_type = ?");
            args.add(normalizeBizType(body.get("biz_type")));
        }
        if (body.containsKey("title")) {
            sets.add("title = ?");
            args.add(str(body.get("title")));
        }
        if (body.containsKey("file_url")) {
            sets.add("file_url = ?");
            args.add(str(body.get("file_url")));
        }
        if (body.containsKey("file_name")) {
            sets.add("file_name = ?");
            args.add(str(body.get("file_name")));
        }
        if (body.containsKey("is_active")) {
            sets.add("is_active = ?");
            Object v = body.get("is_active");
            args.add(v == null || Boolean.TRUE.equals(v) || "true".equalsIgnoreCase(String.valueOf(v)));
        }
        if (body.containsKey("remark")) {
            sets.add("remark = ?");
            args.add(body.get("remark"));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE biz_word_template SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "update_channel");
        return Result.ok(load(id));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "system", description = "删除 Word 模板")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        load(id);
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(),
                com.meis.saas.common.ops.OpsClientChannel.of(body != null ? body : Map.of()));
        return Result.ok();
    }

    private Map<String, Object> load(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM biz_word_template WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "模板不存在");
        return rows.get(0);
    }

    private static String normalizeBizType(Object v) {
        String s = str(v);
        if (s == null || s.isBlank()) throw new BizException(400, "请选择业务类型");
        if (!BIZ_TYPES.contains(s)) {
            throw new BizException(400,
                    "业务类型须为 purchase_plan / repair_high_apply / purchase_param / purchase_bargain");
        }
        return s;
    }

    private static String str(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }
}
