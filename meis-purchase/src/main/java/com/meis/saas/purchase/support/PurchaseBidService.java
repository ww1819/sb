package com.meis.saas.purchase.support;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.rbac.PermissionSupport;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** PUR-STATUS-ORTHO-01 批次1 / 1.1：标包头（chain 继承组包 + void）。 */
@Service
@RequiredArgsConstructor
public class PurchaseBidService {
    private static final String TABLE = "purchase_bid";
    /** ④a～④e；与字典 purchase_method / Web catalog 主码对齐。 */
    static final Set<String> METHODS = Set.of(
            "public_bidding", "single_source", "invite_bid",
            "competitive_negotiation", "inquiry");
    /** ④a/④c 开评标长链。 */
    static final Set<String> OPEN_BID_METHODS = Set.of("public_bidding", "invite_bid");

    private final JdbcTemplate jdbc;
    private final PurchaseBizChainService bizChainService;
    private final DocChangeLogService docChangeLog;
    private final PurchaseDownstreamRefSupport downstreamRefSupport;

    public PageResult<Map<String, Object>> page(PageQuery query, String method, String publish,
                                                String selfCheck, String exec) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "b"));
        List<Object> args = new ArrayList<>();
        FilterCsvSupport.appendStrIn(where, args, "b.purchase_method", method);
        FilterCsvSupport.appendStrIn(where, args, "b.bid_publish_status", publish);
        FilterCsvSupport.appendStrIn(where, args, "b.self_check_status", selfCheck);
        FilterCsvSupport.appendStrIn(where, args, "b.bid_exec_status", exec);
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (b.bid_no ILIKE ? OR b.title ILIKE ? OR b.package_no ILIKE ? OR b.dept_name ILIKE ?) ");
            for (int i = 0; i < 4; i++) args.add(kw);
        }
        DataScopeHelper.append(where, args, jdbc, "b.created_by", "b.dept_id");
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_bid b" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT b.* FROM purchase_bid b
                """ + where + " ORDER BY b.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        com.meis.saas.common.persistence.ListAuditSupport.enrichAll(rows);
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        return load(id);
    }

    @Transactional
    public Map<String, Object> save(Map<String, Object> body) {
        boolean hasId = body.get("id") != null && !String.valueOf(body.get("id")).isBlank();
        UUID id = hasId ? UUID.fromString(String.valueOf(body.get("id"))) : UUID.randomUUID();
        if (hasId) {
            Map<String, Object> existing = load(id);
            assertEditable(existing);
        }
        String method = firstNonBlank(str(body.get("purchase_method")), "public_bidding");
        if (!METHODS.contains(method)) throw new BizException(400, "不支持的采购方式: " + method);
        String title = str(body.get("title"));
        UUID packageId = uuidOrNull(body.get("package_id"));
        String packageNo = null;
        UUID deptId = uuidOrNull(body.get("dept_id"));
        String deptName = str(body.get("dept_name"));
        Map<String, Object> pkg = null;
        UUID chainId = null;
        String chainNo = null;
        UUID attemptId = null;
        int attemptNo = 1;
        if (packageId != null) {
            pkg = loadLockedPackage(packageId);
            packageNo = str(pkg.get("package_no"));
            if (deptId == null) deptId = uuidOrNull(pkg.get("dept_id"));
            if (deptName == null || deptName.isBlank()) deptName = str(pkg.get("dept_name"));
            if (title == null || title.isBlank()) title = "标包-" + packageNo;
            chainId = uuidOrNull(pkg.get("chain_id"));
            chainNo = str(pkg.get("chain_no"));
        }
        String remark = str(body.get("remark"));
        String client = OpsClientChannel.of(body);

        if (hasId) {
            List<String> sets = new ArrayList<>();
            List<Object> args = new ArrayList<>();
            sets.add("title = ?");
            args.add(title);
            sets.add("purchase_method = ?");
            args.add(method);
            sets.add("package_id = ?::uuid");
            args.add(packageId);
            sets.add("package_no = ?");
            args.add(packageNo);
            sets.add("dept_id = ?::uuid");
            args.add(deptId);
            sets.add("dept_name = ?");
            args.add(deptName);
            sets.add("remark = ?");
            args.add(remark);
            SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
            args.add(id);
            jdbc.update("UPDATE purchase_bid SET " + String.join(", ", sets)
                    + " WHERE id = ?::uuid"
                    + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
            SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "update_channel");
            ensureBidChain(id, packageId, client);
        } else {
            if (packageId == null) throw new BizException(400, "请关联已锁定组包");
            if (chainId == null) {
                Map<String, Object> resolved = resolveChainFromPackage(packageId, client);
                if (resolved != null) {
                    chainId = uuidOrNull(resolved.get("id"));
                    chainNo = str(resolved.get("chain_no"));
                    // 回写组包缺链
                    if (chainId != null) {
                        jdbc.update("""
                                UPDATE purchase_package SET chain_id = ?::uuid, chain_no = ?, updated_at = NOW()
                                WHERE id = ?::uuid AND (chain_id IS NULL OR COALESCE(TRIM(chain_no), '') = '')
                                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", null),
                                chainId, chainNo, packageId);
                    }
                }
            }
            if (chainId != null) {
                Map<String, Object> open = bizChainService.findOpenAttempt(chainId);
                if (open != null) {
                    attemptId = uuidOrNull(open.get("id"));
                    if (open.get("attempt_no") instanceof Number n) attemptNo = n.intValue();
                }
            }
            String bidNo = nextNo();
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, audit);
            jdbc.update("""
                    INSERT INTO purchase_bid (
                      id, bid_no, title, package_id, package_no, purchase_method,
                      bid_publish_status, bid_exec_status, self_check_status, suspend_status, void_status,
                      chain_id, chain_no, attempt_id, attempt_no,
                      dept_id, dept_name, remark,
                      created_by, created_by_name, is_deleted
                    ) VALUES (
                      ?::uuid, ?, ?, ?::uuid, ?, ?,
                      'unpublished', 'none', 'draft', 'none', 'normal',
                      ?::uuid, ?, ?::uuid, ?,
                      ?::uuid, ?, ?,
                      ?::uuid, ?, 0
                    )
                    """,
                    id, bidNo, title, packageId, packageNo, method,
                    chainId, chainNo, attemptId, attemptNo,
                    deptId, deptName, remark,
                    audit.get("created_by"), audit.get("created_by_name"));
            SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "create_channel");
            com.meis.saas.common.persistence.RecordModeSupport.stamp(jdbc, TABLE, id, body);
            jdbc.update("""
                    UPDATE purchase_plan SET purchase_phase = 'bidding', updated_at = NOW()
                    WHERE id IN (
                      SELECT plan_id FROM purchase_package_item
                      WHERE package_id = ?::uuid AND COALESCE(is_deleted,0)=0 AND plan_id IS NOT NULL
                    ) AND COALESCE(is_deleted,0)=0
                      AND COALESCE(purchase_phase,'none') IN ('none','bargaining','packaged','bidding')
                    """, packageId);
        }
        return get(id);
    }

    @Transactional
    public Map<String, Object> voidBid(UUID id, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        if ("voided".equals(str(row.get("void_status")))) throw new BizException(400, "已作废");
        downstreamRefSupport.assertBidNotReferenced(id);
        touch(id, "void_status", "voided", body);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(),
                "update_channel", "void_channel");
        Map<String, Object> voided = get(id);
        docChangeLog.event("purchase", "purchase_bid", id, str(voided.get("bid_no")),
                "void", OpsClientChannel.of(body), "标包作废");
        return voided;
    }

    private void ensureBidChain(UUID bidId, UUID packageId, String client) {
        Map<String, Object> row = load(bidId);
        if (row.get("chain_id") != null && str(row.get("chain_no")) != null && !str(row.get("chain_no")).isBlank()) {
            return;
        }
        if (packageId == null) packageId = uuidOrNull(row.get("package_id"));
        if (packageId == null) return;
        Map<String, Object> chain = resolveChainFromPackage(packageId, client);
        if (chain == null) return;
        UUID chainId = uuidOrNull(chain.get("id"));
        String chainNo = str(chain.get("chain_no"));
        UUID attemptId = null;
        Integer attemptNo = null;
        if (chainId != null) {
            Map<String, Object> open = bizChainService.findOpenAttempt(chainId);
            if (open != null) {
                attemptId = uuidOrNull(open.get("id"));
                if (open.get("attempt_no") instanceof Number n) attemptNo = n.intValue();
            }
        }
        jdbc.update("""
                UPDATE purchase_bid SET
                  chain_id = ?::uuid, chain_no = ?,
                  attempt_id = COALESCE(attempt_id, ?::uuid),
                  attempt_no = COALESCE(?, attempt_no),
                  updated_at = NOW()
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                chainId, chainNo, attemptId, attemptNo, bidId);
    }

    private Map<String, Object> resolveChainFromPackage(UUID packageId, String client) {
        List<Map<String, Object>> pkgs = jdbc.queryForList(
                "SELECT chain_id, chain_no FROM purchase_package WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", null), packageId);
        if (!pkgs.isEmpty() && pkgs.get(0).get("chain_id") != null) {
            UUID cid = uuidOrNull(pkgs.get(0).get("chain_id"));
            if (cid != null) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", cid);
                m.put("chain_no", pkgs.get(0).get("chain_no"));
                return m;
            }
        }
        List<Map<String, Object>> plans = jdbc.queryForList("""
                SELECT plan_id FROM purchase_package_item
                WHERE package_id = ?::uuid AND plan_id IS NOT NULL
                  AND COALESCE(is_deleted,0)=0
                ORDER BY sort_order ASC LIMIT 1
                """, packageId);
        if (plans.isEmpty()) return null;
        UUID planId = uuidOrNull(plans.get(0).get("plan_id"));
        if (planId == null) return null;
        return bizChainService.ensureFromPlan(planId, client);
    }

    @Transactional
    public Map<String, Object> selfCheck(UUID id, String action, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        assertNotVoidSuspended(row);
        if ("published".equals(str(row.get("bid_publish_status")))) {
            throw new BizException(400, "已发布不可改自查");
        }
        String cur = str(row.get("self_check_status"));
        String next = switch (action) {
            case "submit" -> {
                PermissionSupport.requireButton("pur_self_check_submit");
                if (!"draft".equals(cur) && !"returned".equals(cur)) {
                    throw new BizException(400, "仅草稿或退回可提交自查");
                }
                yield "submitted";
            }
            case "pass" -> {
                PermissionSupport.requireButton("pur_self_check_pass");
                if (!"submitted".equals(cur)) throw new BizException(400, "仅已交自查可通过");
                yield "passed";
            }
            case "return" -> {
                PermissionSupport.requireButton("pur_self_check_pass");
                if (!"submitted".equals(cur)) throw new BizException(400, "仅已交自查可退回");
                yield "returned";
            }
            case "reopen-draft" -> {
                if (!"returned".equals(cur)) throw new BizException(400, "仅退回可改回草稿");
                yield "draft";
            }
            default -> throw new BizException(400, "未知自查动作");
        };
        touch(id, "self_check_status", next, body);
        Map<String, Object> out = get(id);
        String ev = switch (action) {
            case "submit" -> "self_check_submit";
            case "pass" -> "self_check_pass";
            case "return" -> "self_check_return";
            default -> null;
        };
        if (ev != null) {
            docChangeLog.event("purchase", "purchase_bid", id, str(out.get("bid_no")),
                    ev, OpsClientChannel.of(body), "标包办内自查");
        }
        return out;
    }

    @Transactional
    public Map<String, Object> publish(UUID id, Map<String, Object> body) {
        PermissionSupport.requireButton("pur_bid_publish");
        Map<String, Object> row = load(id);
        assertNotVoidSuspended(row);
        if ("published".equals(str(row.get("bid_publish_status")))) {
            throw new BizException(400, "已发布");
        }
        // 标包自查必做
        if (!"passed".equals(str(row.get("self_check_status")))) {
            throw new BizException(400, "发布前须办内自查通过");
        }
        UUID userId = currentUserUuid();
        String userName = userId != null ? SoftDeleteSupport.resolveUserDisplayName(jdbc, userId) : null;
        jdbc.update("""
                UPDATE purchase_bid SET
                  bid_publish_status = 'published',
                  published_at = NOW(), published_by = ?::uuid, published_by_name = ?,
                  updated_at = NOW(), updated_by = ?::uuid, updated_by_name = ?
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                userId, userName, userId, userName, id);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(),
                "update_channel", "publish_channel");
        Map<String, Object> published = get(id);
        String bidNo = str(published.get("bid_no"));
        String client = OpsClientChannel.of(body);
        // AST-LC-DURATION：发布前点亮「招标前」，发布后进入「招标中」
        docChangeLog.event("purchase", "purchase_bid", id, bidNo, "bid_pre", client, "招标前");
        docChangeLog.event("purchase", "purchase_bid", id, bidNo, "bid_publish", client, "标包发布");
        docChangeLog.event("purchase", "purchase_bid", id, bidNo, "bid_ing", client, "招标中");
        return published;
    }

    /**
     * 推进 {@code bid_exec_status}（与 publish 正交）。
     * ④a/④c：none→clarifying?→bidding→opened→evaluating→awarded；
     * ④b/④d/④e：none→bidding→awarded（谈判/询价中统一落 bidding）。
     */
    @Transactional
    public Map<String, Object> advanceExec(UUID id, String target, Map<String, Object> body) {
        PermissionSupport.requireButton("pur_bid_exec");
        Map<String, Object> row = load(id);
        assertNotVoidSuspended(row);
        if (!"published".equals(str(row.get("bid_publish_status")))) {
            throw new BizException(400, "须先发布后再推进执行");
        }
        String method = firstNonBlank(str(row.get("purchase_method")), "public_bidding");
        String cur = firstNonBlank(str(row.get("bid_exec_status")), "none");
        String next = firstNonBlank(target, null);
        if (next == null || next.isBlank()) {
            throw new BizException(400, "请指定目标执行状态");
        }
        List<String> allowed = allowedExecNext(method, cur);
        if (!allowed.contains(next)) {
            throw new BizException(400, "当前执行状态「" + cur + "」不可推进到「" + next
                    + "」（允许：" + String.join("/", allowed.isEmpty() ? List.of("无") : allowed) + "）");
        }
        touch(id, "bid_exec_status", next, body);
        Map<String, Object> advanced = get(id);
        String bidNo = str(advanced.get("bid_no"));
        String client = OpsClientChannel.of(body);
        // AST-LC-DURATION：clarifying/bidding→招标中；开标前写招标完成
        switch (next) {
            case "clarifying" -> {
                docChangeLog.event("purchase", "purchase_bid", id, bidNo, "clarify", client, "澄清答疑");
                docChangeLog.event("purchase", "purchase_bid", id, bidNo, "bid_ing", client, "招标中");
            }
            case "bidding" ->
                    docChangeLog.event("purchase", "purchase_bid", id, bidNo, "bid_ing", client, "招标中");
            case "opened" -> {
                docChangeLog.event("purchase", "purchase_bid", id, bidNo, "bid_done", client, "招标完成");
                docChangeLog.event("purchase", "purchase_bid", id, bidNo, "bid_open", client, "开标");
            }
            case "evaluating" ->
                    docChangeLog.event("purchase", "purchase_bid", id, bidNo, "bid_eval", client, "评标");
            case "awarded" ->
                    docChangeLog.event("purchase", "purchase_bid", id, bidNo, "phase_award", client, "定标");
            default ->
                    docChangeLog.event("purchase", "purchase_bid", id, bidNo, "bid_exec", client, "执行推进 → " + next);
        }
        return advanced;
    }

    /** 无库：给定方式与当前执行态，返回可推进目标（测例/UI 共用）。 */
    static List<String> allowedExecNext(String method, String current) {
        String cur = current == null || current.isBlank() ? "none" : current;
        boolean openBid = OPEN_BID_METHODS.contains(method);
        if (openBid) {
            return switch (cur) {
                case "none" -> List.of("clarifying", "bidding");
                case "clarifying" -> List.of("bidding");
                case "bidding" -> List.of("opened");
                case "opened" -> List.of("evaluating");
                case "evaluating" -> List.of("awarded");
                default -> List.of();
            };
        }
        return switch (cur) {
            case "none" -> List.of("bidding");
            case "bidding" -> List.of("awarded");
            default -> List.of();
        };
    }

    /**
     * AST-LC-DURATION-FILL-02：公示/预审/谈判打点（不改 exec 轴；谈判仅短链方式）。
     */
    @Transactional
    public Map<String, Object> milestone(UUID id, String eventType, Map<String, Object> body) {
        PermissionSupport.requireButton("pur_bid_exec");
        String et = eventType == null ? "" : eventType.trim();
        if (!Set.of("notice", "prequal", "negotiate").contains(et)) {
            throw new BizException(400, "不支持的标包历程事件：" + et);
        }
        Map<String, Object> row = load(id);
        assertNotVoidSuspended(row);
        if (!"published".equals(str(row.get("bid_publish_status")))) {
            throw new BizException(400, "须先发布后再记录历程点");
        }
        String method = firstNonBlank(str(row.get("purchase_method")), "public_bidding");
        if ("negotiate".equals(et) && OPEN_BID_METHODS.contains(method)) {
            throw new BizException(400, "公开/邀请招标请用澄清与执行推进，勿记谈判点");
        }
        String client = OpsClientChannel.of(body);
        String remark = null;
        if (body != null && body.get("remark") != null && !String.valueOf(body.get("remark")).isBlank()) {
            remark = String.valueOf(body.get("remark")).trim();
        }
        if (remark == null) {
            remark = switch (et) {
                case "notice" -> "公示";
                case "prequal" -> "预审";
                case "negotiate" -> "谈判";
                default -> et;
            };
        }
        docChangeLog.event("purchase", TABLE, id, str(row.get("bid_no")), et, client, remark);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(), "update_channel");
        return get(id);
    }

    @Transactional
    public Map<String, Object> suspend(UUID id, boolean resume, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        if ("voided".equals(str(row.get("void_status")))) throw new BizException(400, "已作废");
        if (!resume && "suspended".equals(str(row.get("suspend_status")))) {
            throw new BizException(400, "已挂起");
        }
        if (resume && !"suspended".equals(str(row.get("suspend_status")))) {
            throw new BizException(400, "未挂起无需恢复");
        }
        touch(id, "suspend_status", resume ? "none" : "suspended", body);
        Map<String, Object> out = get(id);
        docChangeLog.event("purchase", "purchase_bid", id, str(out.get("bid_no")),
                resume ? "resume" : "suspend", OpsClientChannel.of(body),
                resume ? "招标恢复" : "招标挂起");
        return out;
    }

    @Transactional
    public void delete(UUID id, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        if ("voided".equals(str(row.get("void_status")))) {
            throw new BizException(400, "已作废请保留追溯，勿软删");
        }
        if ("published".equals(str(row.get("bid_publish_status")))) {
            throw new BizException(400, "已发布不可删除，请作废以释放占用");
        }
        downstreamRefSupport.assertBidNotReferenced(id);
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(),
                OpsClientChannel.of(body != null ? body : Map.of()));
    }

    private Map<String, Object> loadLockedPackage(UUID packageId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM purchase_package WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", null), packageId);
        if (rows.isEmpty()) throw new BizException(404, "组包单不存在");
        Map<String, Object> pkg = rows.get(0);
        if (!"locked".equals(str(pkg.get("package_lock_status")))) {
            throw new BizException(400, "仅已锁定组包可建标包");
        }
        if ("suspended".equals(str(pkg.get("suspend_status")))) {
            throw new BizException(400, "组包已挂起");
        }
        if ("voided".equals(str(pkg.get("void_status")))) {
            throw new BizException(400, "组包已作废");
        }
        return pkg;
    }

    private void touch(UUID id, String col, String value, Map<String, Object> body) {
        UUID userId = currentUserUuid();
        String userName = userId != null ? SoftDeleteSupport.resolveUserDisplayName(jdbc, userId) : null;
        jdbc.update("UPDATE purchase_bid SET " + col + " = ?, updated_at = NOW(), updated_by = ?::uuid, updated_by_name = ? WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                value, userId, userName, id);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(), "update_channel");
    }

    private Map<String, Object> load(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM purchase_bid WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "标包不存在");
        return rows.get(0);
    }

    private void assertEditable(Map<String, Object> row) {
        assertNotVoidSuspended(row);
        if ("published".equals(str(row.get("bid_publish_status")))) {
            throw new BizException(400, "已发布不可改");
        }
    }

    private void assertNotVoidSuspended(Map<String, Object> row) {
        if ("voided".equals(str(row.get("void_status")))) throw new BizException(400, "已作废");
        if ("suspended".equals(str(row.get("suspend_status")))) throw new BizException(400, "已挂起，请先恢复");
    }

    private String nextNo() {
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String like = "BID-" + day + "%";
        Long n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_bid WHERE bid_no LIKE ?", Long.class, like);
        return "BID-" + day + String.format("%04d", (n == null ? 0 : n) + 1);
    }

    private UUID currentUserUuid() {
        String uid = TenantContext.getUserId();
        if (uid == null || uid.isBlank()) return null;
        try {
            return UUID.fromString(uid);
        } catch (Exception e) {
            return null;
        }
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String firstNonBlank(String... vals) {
        if (vals == null) return null;
        for (String v : vals) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }

    private static UUID uuidOrNull(Object o) {
        if (o == null) return null;
        String s = String.valueOf(o).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        return UUID.fromString(s);
    }
}
