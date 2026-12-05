import java.sql.*;
public class PurchaseCleanupScan2 {
  public static void main(String[] a) throws Exception {
    String url = "jdbc:postgresql://" + a[0] + ":" + a[1] + "/" + a[2];
    try (Connection c = DriverManager.getConnection(url, a[3], a[4])) {
      for (String sch : new String[]{"tenant_demo","tenant_hospdemo03","tenant_test"}) {
        System.out.println("===== " + sch + " =====");
        try (Statement st = c.createStatement()) {
          st.execute("SET search_path TO " + sch);
          q(st, "deprecated cols gone",
            "SELECT COUNT(*) AS n FROM information_schema.columns WHERE table_schema=current_schema() AND table_name='purchase_plan_item' AND column_name IN ('device_id','device_code')");
          q(st, "link table",
            "SELECT COUNT(*) AS n FROM information_schema.tables WHERE table_schema=current_schema() AND table_name='purchase_doc_item_device'");
          q(st, "active plans",
            "SELECT plan_code, approval_status, apply_confirm_status, " +
            "(SELECT COUNT(*) FROM purchase_plan_item i WHERE i.plan_id=p.id) items, " +
            "(SELECT COUNT(*) FROM biz_manual_audit_process m WHERE m.entity_type='purchase_plan' AND m.entity_id=p.id AND COALESCE(m.is_deleted,0)=0) audits " +
            "FROM purchase_plan p WHERE COALESCE(p.is_deleted,0)=0 ORDER BY plan_code");
        }
      }
    }
  }
  static void q(Statement st, String title, String sql) throws Exception {
    System.out.println("-- " + title);
    try (ResultSet rs = st.executeQuery(sql)) {
      ResultSetMetaData md = rs.getMetaData();
      int cols = md.getColumnCount(); int rows=0;
      while (rs.next()) {
        rows++;
        StringBuilder sb=new StringBuilder();
        for (int i=1;i<=cols;i++){ if(i>1)sb.append(" | "); sb.append(md.getColumnLabel(i)).append("=").append(rs.getString(i)); }
        System.out.println(sb);
      }
      if(rows==0) System.out.println("(0)");
    }
  }
}