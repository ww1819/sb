package com.meis.saas.common.doc;

import org.springframework.jdbc.core.JdbcTemplate;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 院方 Word 模板读取（PLT-APPLY-01）：按 biz_type 取最新启用模板并下载字节。
 */
public final class BizWordTemplateSupport {
    private BizWordTemplateSupport() {
    }

    public static Map<String, Object> findActive(JdbcTemplate jdbc, String bizType) {
        if (bizType == null || bizType.isBlank()) return null;
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, biz_type, title, file_url, file_name
                FROM biz_word_template
                WHERE biz_type = ? AND is_active = TRUE AND COALESCE(is_deleted, 0) = 0
                ORDER BY updated_at DESC NULLS LAST, created_at DESC NULLS LAST
                LIMIT 1
                """, bizType.trim());
        return rows.isEmpty() ? null : rows.get(0);
    }

    public static byte[] download(String fileUrl) {
        if (fileUrl == null || fileUrl.isBlank()) return null;
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(fileUrl.trim()))
                    .timeout(Duration.ofSeconds(30))
                    .GET()
                    .build();
            HttpResponse<InputStream> resp = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (resp.statusCode() >= 400) return null;
            try (InputStream in = resp.body()) {
                return in.readAllBytes();
            }
        } catch (Exception e) {
            return null;
        }
    }

    /** 将键值行转为 ${中文标签} / ${key} 占位字典。 */
    public static Map<String, String> toPlaceholders(List<Map.Entry<String, String>> rows) {
        Map<String, String> map = new LinkedHashMap<>();
        if (rows == null) return map;
        for (Map.Entry<String, String> e : rows) {
            if (e.getKey() == null) continue;
            map.put(e.getKey(), e.getValue() == null ? "" : e.getValue());
        }
        return map;
    }

    /**
     * 优先院方模板占位替换；失败或无模板时回退内置键值表。
     */
    public static byte[] exportOrFallback(JdbcTemplate jdbc, String bizType, String title,
                                          List<Map.Entry<String, String>> rows) {
        Map<String, Object> tpl = findActive(jdbc, bizType);
        if (tpl != null && tpl.get("file_url") != null) {
            byte[] bytes = download(String.valueOf(tpl.get("file_url")));
            if (bytes != null && bytes.length > 0) {
                try {
                    return SimpleWordExport.fillPlaceholders(bytes, toPlaceholders(rows));
                } catch (Exception ignored) {
                    // fall through
                }
            }
        }
        return SimpleWordExport.buildKeyValueDoc(title, rows);
    }
}
