package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** PUR-APPLY-STATUS-FIELDS-01：主进度文案链 待提交→待受理→待审核 */
class PurchaseApplyFlowStageLabelTest {

    @Test
    void draft_isPendingSubmit() {
        assertEquals("待提交", label("draft", "none", "draft", "none", "normal"));
    }

    @Test
    void submittedUnaccepted_isPendingAccept() {
        assertEquals("待受理", label("submitted", "none", "pending", "none", "normal"));
    }

    @Test
    void acceptedPending_isPendingAudit() {
        assertEquals("待审核", label("submitted", "accepted", "pending", "none", "normal"));
    }

    @Test
    void withdrawn_notDraft() {
        assertEquals("已撤回", label("withdrawn", "none", "withdrawn", "none", "normal"));
    }

    @Test
    void suspended_overridesProgress() {
        assertEquals("已挂起", label("submitted", "accepted", "pending", "suspended", "normal"));
    }

    @Test
    void voided_overridesProgress() {
        assertEquals("已作废", label("submitted", "accepted", "approved", "none", "voided"));
    }

    private static String label(String submit, String accept, String approval, String suspend, String voidSt) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("submit_status", submit);
        row.put("accept_status", accept);
        row.put("approval_status", approval);
        row.put("suspend_status", suspend);
        row.put("void_status", voidSt);
        PurchasePageQueries.enrichFlowStageLabel(row);
        return String.valueOf(row.get("flow_stage_label"));
    }
}
