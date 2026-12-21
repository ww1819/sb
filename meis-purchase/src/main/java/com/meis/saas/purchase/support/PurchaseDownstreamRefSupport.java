package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * PUR-DOC-REF-GATE-01：按正式外键认定有效下游。已作废、已取消、已软删不算引用。
 */
@Component
@RequiredArgsConstructor
public class PurchaseDownstreamRefSupport {
    private final JdbcTemplate jdbc;

    public void assertApplyNotReferenced(UUID planId) {
        if (applyHasLiveDownstream(planId)) {
            throw new BizException(400, "已进入下游采购流程，不可作废");
        }
    }

    public void assertPackageNotReferenced(UUID packageId) {
        if (packageHasLiveBid(packageId)) {
            throw new BizException(400, "组包已被标包引用，不可作废");
        }
    }

    public void assertBidNotReferenced(UUID bidId) {
        if (bidHasLiveContract(bidId)) {
            throw new BizException(400, "标包已被合同引用，不可作废");
        }
    }

    public void assertPlanItemNotReferencedByContract(UUID planItemId) {
        if (planItemHasLiveContract(planItemId)) {
            throw new BizException(400, "该明细已被合同引用，不可流标或未通过");
        }
    }

    public void assertContractNotReferenced(UUID contractId) {
        if (contractHasLiveDownstream(contractId)) {
            throw new BizException(400, "合同已被验收或入库引用，不可终止");
        }
    }

    public void assertAcceptanceNotReferenced(UUID acceptanceId) {
        if (acceptanceHasLiveDownstream(acceptanceId)) {
            throw new BizException(400, "验收已被预台账或入库引用，不可删除");
        }
    }

    public boolean applyHasLiveDownstream(UUID planId) {
        if (planId == null) return false;
        if (count("""
                SELECT COUNT(*)::int FROM purchase_package_item i
                JOIN purchase_package p ON p.id = i.package_id
                WHERE i.plan_id = ?::uuid
                  AND COALESCE(p.void_status, 'normal') <> 'voided'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", "p"), planId) > 0) {
            return true;
        }
        if (tableExists("purchase_plan_item_bargain_supplier") && count("""
                SELECT COUNT(*)::int FROM purchase_plan_item_bargain_supplier s
                JOIN purchase_plan_item i ON i.id = s.plan_item_id
                WHERE (s.plan_id = ?::uuid OR i.plan_id = ?::uuid)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item_bargain_supplier", "s")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i"),
                planId, planId) > 0) {
            return true;
        }
        if (tableExists("purchase_plan_item_bid_supplier") && count("""
                SELECT COUNT(*)::int FROM purchase_plan_item_bid_supplier s
                JOIN purchase_plan_item i ON i.id = s.plan_item_id
                WHERE i.plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item_bid_supplier", "s")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i"), planId) > 0) {
            return true;
        }
        if (count("""
                SELECT COUNT(*)::int FROM purchase_project pj
                WHERE pj.plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj"), planId) > 0) {
            return true;
        }
        if (count("""
                SELECT COUNT(*)::int FROM purchase_contract c
                WHERE (
                    c.package_id IN (
                      SELECT i.package_id FROM purchase_package_item i
                      WHERE i.plan_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "i") + """
                    )
                    OR c.project_id IN (
                      SELECT pj.id FROM purchase_project pj
                      WHERE pj.plan_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                    )
                    OR c.id IN (
                      SELECT ci.contract_id FROM purchase_contract_item ci
                      JOIN purchase_plan_item pi ON pi.id = ci.plan_item_id
                      WHERE pi.plan_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", "ci")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "pi") + """
                    )
                  )
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"),
                planId, planId, planId) > 0) {
            return true;
        }
        if (TableColumnCache.hasColumn(jdbc, "purchase_acceptance", "plan_id") && count("""
                SELECT COUNT(*)::int FROM purchase_acceptance a
                WHERE a.plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a"), planId) > 0) {
            return true;
        }
        if (count("""
                SELECT COUNT(*)::int FROM purchase_acceptance a
                JOIN purchase_contract c ON c.id = a.contract_id
                WHERE (
                    c.package_id IN (
                      SELECT i.package_id FROM purchase_package_item i
                      WHERE i.plan_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "i") + """
                    )
                    OR c.project_id IN (
                      SELECT pj.id FROM purchase_project pj WHERE pj.plan_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                    )
                    OR c.id IN (
                      SELECT ci.contract_id FROM purchase_contract_item ci
                      JOIN purchase_plan_item pi ON pi.id = ci.plan_item_id
                      WHERE pi.plan_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", "ci")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "pi") + """
                    )
                  )
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"),
                planId, planId, planId) > 0) {
            return true;
        }
        if (TableColumnCache.hasColumn(jdbc, "device_entry", "plan_id") && count("""
                SELECT COUNT(*)::int FROM device_entry e
                WHERE e.plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", "e"), planId) > 0) {
            return true;
        }
        return count("""
                SELECT COUNT(*)::int FROM device_entry e
                JOIN purchase_contract c ON c.id = e.contract_id
                WHERE (
                    c.package_id IN (
                      SELECT i.package_id FROM purchase_package_item i
                      WHERE i.plan_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "i") + """
                    )
                    OR c.project_id IN (
                      SELECT pj.id FROM purchase_project pj WHERE pj.plan_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                    )
                    OR c.id IN (
                      SELECT ci.contract_id FROM purchase_contract_item ci
                      JOIN purchase_plan_item pi ON pi.id = ci.plan_item_id
                      WHERE pi.plan_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", "ci")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "pi") + """
                    )
                  )
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", "e")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"),
                planId, planId, planId) > 0;
    }

    public boolean packageHasLiveBid(UUID packageId) {
        if (packageId == null) return false;
        return count("""
                SELECT COUNT(*)::int FROM purchase_bid b
                WHERE b.package_id = ?::uuid
                  AND COALESCE(b.void_status, 'normal') <> 'voided'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_bid", "b"), packageId) > 0;
    }

    public boolean bidHasLiveContract(UUID bidId) {
        if (bidId == null) return false;
        return count("""
                SELECT COUNT(*)::int FROM purchase_contract c
                WHERE c.bid_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"), bidId) > 0;
    }

    public boolean planItemHasLiveContract(UUID planItemId) {
        if (planItemId == null) return false;
        // 合同可挂明细 plan_item_id / package_item_id，也可只挂标包或组包；均按正式外键认定
        if (count("""
                SELECT COUNT(*)::int FROM purchase_contract_item ci
                JOIN purchase_contract c ON c.id = ci.contract_id
                WHERE ci.plan_item_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", "ci")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"), planItemId) > 0) {
            return true;
        }
        if (TableColumnCache.hasColumn(jdbc, "purchase_contract_item", "package_item_id") && count("""
                SELECT COUNT(*)::int FROM purchase_contract_item ci
                JOIN purchase_contract c ON c.id = ci.contract_id
                JOIN purchase_package_item pi ON pi.id = ci.package_item_id
                WHERE pi.plan_item_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", "ci")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "pi"), planItemId) > 0) {
            return true;
        }
        if (TableColumnCache.hasColumn(jdbc, "purchase_contract", "bid_id") && count("""
                SELECT COUNT(*)::int FROM purchase_contract c
                JOIN purchase_bid b ON b.id = c.bid_id
                JOIN purchase_package_item pi ON pi.package_id = b.package_id
                WHERE pi.plan_item_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_bid", "b")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "pi"), planItemId) > 0) {
            return true;
        }
        return TableColumnCache.hasColumn(jdbc, "purchase_contract", "package_id") && count("""
                SELECT COUNT(*)::int FROM purchase_contract c
                JOIN purchase_package_item pi ON pi.package_id = c.package_id
                WHERE pi.plan_item_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "pi"), planItemId) > 0;
    }

    public boolean contractHasLiveDownstream(UUID contractId) {
        if (contractId == null) return false;
        if (count("""
                SELECT COUNT(*)::int FROM purchase_acceptance a
                WHERE a.contract_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a"), contractId) > 0) {
            return true;
        }
        return count("""
                SELECT COUNT(*)::int FROM device_entry e
                WHERE e.contract_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", "e"), contractId) > 0;
    }

    public boolean acceptanceHasLiveDownstream(UUID acceptanceId) {
        if (acceptanceId == null) return false;
        if (tableExists("purchase_pre_device") && count("""
                SELECT COUNT(*)::int FROM purchase_pre_device p
                WHERE p.acceptance_id = ?::uuid
                  AND COALESCE(p.status, '') <> 'cancelled'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", "p"), acceptanceId) > 0) {
            return true;
        }
        if (TableColumnCache.hasColumn(jdbc, "device_entry", "acceptance_id") && count("""
                SELECT COUNT(*)::int FROM device_entry e
                WHERE e.acceptance_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", "e"), acceptanceId) > 0) {
            return true;
        }
        Integer entryId = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_acceptance a
                WHERE a.id = ?::uuid AND a.entry_id IS NOT NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a"),
                Integer.class, acceptanceId);
        return entryId != null && entryId > 0;
    }

    private boolean tableExists(String table) {
        return TableColumnCache.hasTable(jdbc, table);
    }

    private int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }
}
