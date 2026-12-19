package com.meis.saas.common.ops;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 运维设备列表计数 SQL 须给计划/执行明细表加别名，才能拼接 pi/ei 软删条件。 */
class OpsDevicePageSupportSqlTest {

    @Test
    void countSqlUsesPlanAndExecutionItemAlias() throws Exception {
        Path src = Path.of("src/main/java/com/meis/saas/common/ops/OpsDevicePageSupport.java");
        if (!Files.exists(src)) {
            src = Path.of("meis-common/src/main/java/com/meis/saas/common/ops/OpsDevicePageSupport.java");
        }
        String text = Files.readString(src, StandardCharsets.UTF_8);
        assertTrue(text.contains("mod.planItem() + \" pi\""), "plan item count SQL missing alias pi");
        assertTrue(text.contains("mod.executionItem() + \" ei\""), "execution item count SQL missing alias ei");
        assertFalse(text.contains("FROM \" + mod.planItem()\n                        + \" WHERE"),
                "plan item count SQL must not omit alias");
    }
}
