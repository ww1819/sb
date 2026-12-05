package com.meis.saas.common.doc;

import org.apache.poi.xwpf.usermodel.*;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

/**
 * 内置占位 Word 套打（PLT-APPLY-01）：标题 + 键值表；院方模板可后换。
 */
public final class SimpleWordExport {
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

    private static void setCell(XWPFTableCell cell, String text) {
        cell.removeParagraph(0);
        XWPFParagraph p = cell.addParagraph();
        XWPFRun run = p.createRun();
        run.setFontFamily("宋体");
        run.setFontSize(11);
        run.setText(text == null ? "" : text);
    }
}
