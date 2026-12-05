package com.meis.saas.purchase.support;

import com.meis.saas.common.excel.ExcelImportHelper;
import com.meis.saas.common.excel.ImportFieldDef;
import com.meis.saas.common.excel.ImportResult;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

/** PUR-DOC-GAP D8：集采目录主数据维护与导入。 */
@Service
@RequiredArgsConstructor
public class PurchaseCentralCatalogService {
    private static final String TABLE = "purchase_central_catalog";
    private static final List<ImportFieldDef> IMPORT_FIELDS = List.of(
            ImportFieldDef.builder().fieldKey("catalog_code").fieldLabel("目录编码").fieldType("string")
                    .targetColumn("catalog_code").required(true).sortOrder(1).extension(false).build(),
            ImportFieldDef.builder().fieldKey("catalog_name").fieldLabel("目录名称").fieldType("string")
                    .targetColumn("catalog_name").required(true).sortOrder(2).extension(false).build(),
            ImportFieldDef.builder().fieldKey("match_keyword").fieldLabel("匹配关键词").fieldType("string")
                    .targetColumn("match_keyword").required(false).sortOrder(3).extension(false).build(),
            ImportFieldDef.builder().fieldKey("category_name").fieldLabel("分类名称").fieldType("string")
                    .targetColumn("category_name").required(false).sortOrder(4).extension(false).build(),
            ImportFieldDef.builder().fieldKey("remark").fieldLabel("备注").fieldType("string")
                    .targetColumn("remark").required(false).sortOrder(5).extension(false).build()
    );

    private final JdbcTemplate jdbc;

    public PageResult<Map<String, Object>> page(PageQuery query, Boolean activeOnly) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "c"));
        List<Object> args = new ArrayList<>();
        if (Boolean.TRUE.equals(activeOnly)) {
            where.append(" AND COALESCE(c.is_active, true) = true ");
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (c.catalog_code ILIKE ? OR c.catalog_name ILIKE ? OR c.match_keyword ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM purchase_central_catalog c" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT c.* FROM purchase_central_catalog c
                """ + where + " ORDER BY c.catalog_code ASC LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_central_catalog WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "集采目录不存在");
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> save(Map<String, Object> body) {
        String code = blankToNull(body.get("catalog_code"));
        String name = blankToNull(body.get("catalog_name"));
        if (code == null || name == null) throw new BizException(400, "目录编码与名称必填");
        String client = OpsClientChannel.of(body);
        boolean hasId = body.get("id") != null && !body.get("id").toString().isBlank();
        UUID id = hasId ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        assertUniqueCode(code, hasId ? id : null);
        if (hasId) {
            get(id);
            String userId = SoftDeleteSupport.currentUserId();
            String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                    userId != null ? UUID.fromString(userId) : null);
            jdbc.update("""
                    UPDATE purchase_central_catalog SET
                      catalog_code=?, catalog_name=?, match_keyword=?, category_id=?::uuid, category_name=?,
                      is_active=?, remark=?,
                      updated_at=NOW(), updated_by=?::uuid, updated_by_name=?,
                      update_channel=COALESCE(?, update_channel)
                    WHERE id=?::uuid
                    """,
                    code, name, blankToNull(body.get("match_keyword")),
                    uuidOrNull(body.get("category_id")), blankToNull(body.get("category_name")),
                    boolOrDefault(body.get("is_active"), true), blankToNull(body.get("remark")),
                    userId, userName, client, id);
        } else {
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, audit);
            jdbc.update("""
                    INSERT INTO purchase_central_catalog (
                      id, catalog_code, catalog_name, match_keyword, category_id, category_name,
                      is_active, remark, created_by, created_by_name, is_deleted, create_channel
                    ) VALUES (
                      ?::uuid, ?, ?, ?, ?::uuid, ?,
                      ?, ?, ?::uuid, ?, 0, ?
                    )
                    """,
                    id, code, name, blankToNull(body.get("match_keyword")),
                    uuidOrNull(body.get("category_id")), blankToNull(body.get("category_name")),
                    boolOrDefault(body.get("is_active"), true), blankToNull(body.get("remark")),
                    audit.get("created_by"), audit.get("created_by_name"), client);
        }
        return get(id);
    }

    @Transactional
    public void delete(UUID id, Map<String, Object> body) {
        get(id);
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), OpsClientChannel.of(body));
    }

    public void writeTemplate(HttpServletResponse resp) throws IOException {
        ExcelImportHelper.writeTemplate(resp, "purchase_central_catalog_import.xlsx", IMPORT_FIELDS);
    }

    @Transactional
    public ImportResult importFile(MultipartFile file, Map<String, Object> body) throws IOException {
        String client = OpsClientChannel.of(body);
        List<Map<String, String>> rows = ExcelImportHelper.parseRows(file, IMPORT_FIELDS);
        ImportResult result = new ImportResult();
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> r = rows.get(i);
            try {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("catalog_code", r.get("catalog_code"));
                payload.put("catalog_name", r.get("catalog_name"));
                payload.put("match_keyword", r.get("match_keyword"));
                payload.put("category_name", r.get("category_name"));
                payload.put("remark", r.get("remark"));
                payload.put("is_active", true);
                payload.put("client", client);
                String code = blankToNull(r.get("catalog_code"));
                if (code != null) {
                    var exists = jdbc.queryForList(
                            "SELECT id FROM purchase_central_catalog WHERE catalog_code = ?"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + " LIMIT 1",
                            code);
                    if (!exists.isEmpty()) {
                        payload.put("id", exists.get(0).get("id").toString());
                    }
                }
                save(payload);
                result.addSuccess();
            } catch (Exception e) {
                result.addError(i + 2, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            }
        }
        return result;
    }

    private void assertUniqueCode(String code, UUID excludeId) {
        String sql = "SELECT COUNT(*)::int FROM purchase_central_catalog WHERE catalog_code = ?"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null);
        List<Object> args = new ArrayList<>();
        args.add(code);
        if (excludeId != null) {
            sql += " AND id <> ?::uuid";
            args.add(excludeId);
        }
        Integer n = jdbc.queryForObject(sql, Integer.class, args.toArray());
        if (n != null && n > 0) throw new BizException(400, "目录编码已存在：" + code);
    }

    private static String blankToNull(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static UUID uuidOrNull(Object v) {
        if (v == null || v.toString().isBlank()) return null;
        try {
            return UUID.fromString(v.toString());
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean boolOrDefault(Object v, boolean def) {
        if (v == null || (v instanceof String s && s.isBlank())) return def;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        String s = v.toString().trim().toLowerCase();
        if ("true".equals(s) || "1".equals(s) || "yes".equals(s) || "是".equals(s)) return true;
        if ("false".equals(s) || "0".equals(s) || "no".equals(s) || "否".equals(s)) return false;
        return def;
    }
}
