package com.meis.saas.purchase.support;

import com.meis.saas.common.persistence.TableColumnCache;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** 为 SoftDeleteSupport / TableColumnCache 准备的 JdbcTemplate mock 基线。 */
final class PurchaseChainJdbcFixtures {
    private PurchaseChainJdbcFixtures() {}

    static JdbcTemplate mockJdbc(Function<String, List<Map<String, Object>>> bySql) {
        TableColumnCache.invalidate();
        JdbcTemplate jdbc = Mockito.mock(JdbcTemplate.class, (InvocationOnMock inv) -> {
            String method = inv.getMethod().getName();
            if ("queryForObject".equals(method)) {
                Object[] args = inv.getArguments();
                if (args.length >= 1 && String.valueOf(args[0]).contains("current_schema")) {
                    return "public";
                }
                return null;
            }
            if ("queryForList".equals(method)) {
                Object[] args = inv.getArguments();
                String sql = String.valueOf(args[0]);
                if (sql.contains("information_schema.columns")) {
                    // Class<T> overload returns List<String>
                    if (args.length >= 2 && args[1] instanceof Class) {
                        return List.of("is_deleted");
                    }
                    return List.of(Map.of("column_name", "is_deleted"));
                }
                List<Map<String, Object>> rows = bySql.apply(sql);
                return rows == null ? List.of() : rows;
            }
            return Mockito.RETURNS_DEFAULTS.answer(inv);
        });
        // 显式覆盖 information_schema 的 Class 重载，避免个别调用走不到 Answer
        when(jdbc.queryForList(
                contains("information_schema.columns"),
                eq(String.class),
                anyString()
        )).thenReturn(List.of("is_deleted"));
        when(jdbc.queryForObject(eq("SELECT current_schema()"), eq(String.class))).thenReturn("public");
        return jdbc;
    }
}
