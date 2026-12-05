import java.sql.*;
public class PurchaseCleanupScan {
  public static void main(String[] a) throws Exception {
    String url = "jdbc:postgresql://" + a[0] + ":" + a[1] + "/" + a[2];
    try (Connection c = DriverManager.getConnection(url, a[3], a[4])) {
      String[] schemas = {"tenant_demo","tenant_hospdemo03","tenant_test"};
      for (String sch : schemas) {
        System.out.println("===== " + sch + " =====");
        try (Statement st = c.createStatement()) {
          st.execute("SET search_path TO " + sch);
          q(st, "cols device_id/code on plan_item",
            "SELECT column_name FROM information_schema.columns WHERE table_schema=current_schema() AND table_name='purchase_plan_item' AND column_name IN ('device_id','device_code') ORDER BY 1");
          q(st, "purchase_doc_item_device exists",
            "SELECT COUNT(*) AS n FROM information_schema.tables WHERE table_schema=current_schema() AND table_name='purchase_doc_item_device'");
          q(st, "plan_item rows with device_id",
            "SELECT COUNT(*) AS n FROM purchase_plan_item WHERE device_id IS NOT NULL");
          q(st, "plans overview",
            "SELECT plan_code, approval_status, COALESCE(apply_confirm_status,'') apply_confirm_status, COALESCE(void_status,'') void_status, " +
            "(SELECT COUNT(*) FROM purchase_plan_item i WHERE i.plan_id=p.id) items, " +
            "(SELECT COUNT(*) FROM biz_manual_audit_process m WHERE m.entity_type='purchase_plan' AND m.entity_id=p.id AND COALESCE(m.is_deleted,0)=0) audits, " +
            "(SELECT COUNT(*) FROM biz_manual_audit_process m WHERE m.entity_type='purchase_plan' AND m.entity_id=p.id AND COALESCE(m.is_deleted,0)=0 AND m.confirm_status='confirmed') audits_ok " +
            "FROM purchase_plan p WHERE COALESCE(p.is_deleted,0)=0 ORDER BY p.created_at DESC NULLS LAST LIMIT 25");
          q(st, "orphan audits",
            "SELECT COUNT(*) AS n FROM biz_manual_audit_process m WHERE m.entity_type='purchase_plan' AND COALESCE(m.is_deleted,0)=0 " +
            "AND NOT EXISTS (SELECT 1 FROM purchase_plan p WHERE p.id=m.entity_id AND COALESCE(p.is_deleted,0)=0)");
          q(st, "bad items",
            "SELECT COUNT(*) AS n FROM purchase_plan_item i JOIN purchase_plan p ON p.id=i.plan_id WHERE COALESCE(p.is_deleted,0)=0 AND (i.device_name IS NULL OR trim(i.device_name)='' OR COALESCE(i.quantity,0)<=0)");
          q(st, "link rows",
            "SELECT COUNT(*) AS n FROM purchase_doc_item_device WHERE COALESCE(is_deleted,0)=0");
        } catch (SQLException e) {
          System.out.println("ERR " + sch + ": " + e.getMessage());
        }
      }
    }
  }
  static void q(Statement st, String title, String sql) {
    System.out.println("-- " + title);
    try (ResultSet rs = st.executeQuery(sql)) {
      ResultSetMetaData md = rs.getMetaData();
      int cols = md.getColumnCount();
      int rows = 0;
      while (rs.next()) {
        rows++;
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= cols; i++) {
          if (i > 1) sb.append(" | ");
          sb.append(md.getColumnLabel(i)).append("=").append(rs.getString(i));
        }
        System.out.println(sb);
      }
      if (rows == 0) System.out.println("(0 rows)");
    } catch (SQLException e) {
      System.out.println("query fail: " + e.getMessage());
    }
  }
}