package com.meis.saas.asset.support;

/**
 * WH-UI-35 / TRACE-LINK：报废列表台数与设备摘要（纯规则，可单测）。
 */
public final class DeviceScrapListSummary {
    private DeviceScrapListSummary() {}

    public record Result(long itemCount, String deviceSummary) {}

    /**
     * @param itemCount     明细行数；0 表示无明细
     * @param deviceCodesCsv 明细设备编码逗号串（已按编码排序）
     * @param deviceNamesCsv 明细设备名称逗号串
     * @param headerDeviceId 头表 device_id（可为 null）
     * @param headerCode     头表 device_code
     * @param headerName     头表 device_name
     */
    public static Result summarize(
            long itemCount,
            String deviceCodesCsv,
            String deviceNamesCsv,
            Object headerDeviceId,
            String headerCode,
            String headerName
    ) {
        if (itemCount > 0) {
            String codes = deviceCodesCsv == null ? "" : deviceCodesCsv.trim();
            String names = deviceNamesCsv == null ? "" : deviceNamesCsv.trim();
            String[] codeArr = codes.isBlank() ? new String[0] : codes.split(",");
            String summary;
            if (codeArr.length <= 2) {
                summary = codes.isBlank() ? names : codes;
            } else {
                summary = codeArr[0] + "、" + codeArr[1] + " 等" + itemCount + "台";
            }
            if (summary == null || summary.isBlank()) {
                summary = itemCount + "台";
            }
            return new Result(itemCount, summary);
        }
        String code = blankToNull(headerCode);
        String name = blankToNull(headerName);
        if (headerDeviceId != null || code != null) {
            return new Result(1L, code != null ? code : (name != null ? name : "1台"));
        }
        return new Result(0L, "—");
    }

    private static String blankToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
