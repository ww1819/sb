package com.meis.saas.common.doc;

import org.apache.poi.xwpf.usermodel.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 内置占位 Word 套打（PLT-APPLY-01）：标题 + 键值表；院方模板可用 ${字段} / {{字段}} 替换。
 */
public final class SimpleWordExport {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}|\\{\\{([^}]+)}}");

    private SimpleWordExport() {
    }

    public static byte[] buildKeyValueDoc(String title, List<Map.Entry<String, String>> rows) {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFParagraph titlePara = doc.createParagraph();
            titlePara.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun titleRun = titlePara.createRun();
            titleRun.setBold(true);
            titleRun.setFontSize(16);
            titleRun.setFontFamily("宋体");
            titleRun.setText(title == null ? "" : title);

            XWPFTable table = doc.createTable(Math.max(rows.size(), 1), 2);
            table.setWidth("100%");
            for (int i = 0; i < rows.size(); i++) {
                Map.Entry<String, String> row = rows.get(i);
                XWPFTableRow tr = table.getRow(i);
                setCell(tr.getCell(0), row.getKey());
                setCell(tr.getCell(1), row.getValue() == null ? "" : row.getValue());
            }
            if (rows.isEmpty()) {
                setCell(table.getRow(0).getCell(0), "（无内容）");
                setCell(table.getRow(0).getCell(1), "");
            }
            doc.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("生成 Word 失败: " + e.getMessage(), e);
        }
    }

    /** 院方 .docx 模板占位替换（段落与表格单元格）。 */
    public static byte[] fillPlaceholders(byte[] templateBytes, Map<String, String> values) {
        if (templateBytes == null || templateBytes.length == 0) {
            throw new IllegalArgumentException("模板为空");
        }
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(templateBytes));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (XWPFParagraph p : doc.getParagraphs()) {
                replaceInParagraph(p, values);
            }
            for (XWPFTable table : doc.getTables()) {
                for (XWPFTableRow row : table.getRows()) {
                    for (XWPFTableCell cell : row.getTableCells()) {
                        for (XWPFParagraph p : cell.getParagraphs()) {
                            replaceInParagraph(p, values);
                        }
                    }
                }
            }
            for (XWPFHeader header : doc.getHeaderList()) {
                for (XWPFParagraph p : header.getParagraphs()) {
                    replaceInParagraph(p, values);
                }
            }
            for (XWPFFooter footer : doc.getFooterList()) {
                for (XWPFParagraph p : footer.getParagraphs()) {
                    replaceInParagraph(p, values);
                }
            }
            doc.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("填充 Word 模板失败: " + e.getMessage(), e);
        }
    }

    private static void replaceInParagraph(XWPFParagraph paragraph, Map<String, String> values) {
        if (paragraph == null || values == null || values.isEmpty()) return;
        String text = paragraph.getText();
        if (text == null || text.isBlank()) return;
        if (!text.contains("${") && !text.contains("{{")) return;
        String replaced = replaceText(text, values);
        if (replaced.equals(text)) return;
        while (paragraph.getRuns().size() > 0) {
            paragraph.removeRun(0);
        }
        XWPFRun run = paragraph.createRun();
        run.setFontFamily("宋体");
        run.setFontSize(11);
        run.setText(replaced);
    }

    private static String replaceText(String text, Map<String, String> values) {
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String key = m.group(1) != null ? m.group(1).trim() : m.group(2).trim();
            String val = values.getOrDefault(key, "");
            m.appendReplacement(sb, Matcher.quoteReplacement(val));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static void setCell(XWPFTableCell cell, String text) {
        cell.removeParagraph(0);
        XWPFParagraph p = cell.addParagraph();
        XWPFRun run = p.createRun();
        run.setFontFamily("宋体");
        run.setFontSize(11);
        run.setText(text == null ? "" : text);
    }
}
