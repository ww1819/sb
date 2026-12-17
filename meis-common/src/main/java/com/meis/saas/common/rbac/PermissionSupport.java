package com.meis.saas.common.rbac;

import com.meis.saas.common.exception.BizException;

import java.util.List;

/**
 * 业务动作权限码校验（ORTHO §5.10）。
 * <p>与前端 {@code usePermission} 对齐：buttons 为 null 时不拦（兼容未下发按钮列表的会话）；
 * 显式列表则须含对应码或 {@code *}。
 */
public final class PermissionSupport {
    private PermissionSupport() {}

    public static void requireButton(String code) {
        if (code == null || code.isBlank()) return;
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        List<String> buttons = ctx.getButtons();
        if (buttons == null) return;
        if (buttons.contains("*") || buttons.contains(code)) return;
        throw new BizException(403, "无操作权限：" + code);
    }
}
