package com.meis.saas.common.result;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Result<T> {
    private boolean success;
    private String message;
    private Integer code;
    private T data;
    private Long timestamp;
    /** 非硬拦预警（PUR-DOC-GAP D5/D8 等）；空则不下发 */
    private java.util.List<String> warnings;

    public static <T> Result<T> ok(T data) {
        Result<T> r = new Result<>();
        r.success = true;
        r.code = 0;
        r.message = "ok";
        r.data = data;
        r.timestamp = System.currentTimeMillis();
        return r;
    }

    public Result<T> withWarnings(java.util.List<String> list) {
        if (list != null && !list.isEmpty()) {
            this.warnings = list;
        }
        return this;
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> fail(String message) {
        Result<T> r = new Result<>();
        r.success = false;
        r.code = 500;
        r.message = message;
        r.timestamp = System.currentTimeMillis();
        return r;
    }

    public static <T> Result<T> fail(int code, String message) {
        Result<T> r = fail(message);
        r.code = code;
        return r;
    }
}
