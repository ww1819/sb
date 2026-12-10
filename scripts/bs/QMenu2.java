import java.sql.*;

public class QMenu2 {
  public static void main(String[] a) throws Exception {
    try (Connection c = DriverManager.getConnection("jdbc:postgresql://43.138.177.53:5432/meis", "med", "med123456");
         Statement st = c.createStatement();
         ResultSet rs = st.executeQuery(
             "SELECT menu_code, parent_code, menu_name, menu_type, sort_order, is_active FROM public.sys_menu "
                 + "WHERE menu_code LIKE 'warehouse_%' OR menu_code = 'asset_stock_query' "
                 + "OR parent_code IN ('mod_warehouse','warehouse_ops','warehouse_acceptance','warehouse_stock_mgmt') "
                 + "ORDER BY menu_code")) {
      while (rs.next()) {
        System.out.printf("%-28s parent=%-24s %-8s %-10s sort=%s active=%s%n",
            rs.getString(1), rs.getString(2), rs.getString(4), rs.getString(3),
            rs.getString(5), rs.getString(6));
      }
    }
    System.out.println("--- tenant_menu warehouse_ops ---");
    try (Connection c = DriverManager.getConnection("jdbc:postgresql://43.138.177.53:5432/meis", "med", "med123456");
         Statement st = c.createStatement();
         ResultSet rs = st.executeQuery(
             "SELECT t.code, tm.menu_code FROM public.sys_tenant_menu tm "
                 + "JOIN public.sys_tenant t ON t.id = tm.tenant_id "
                 + "WHERE tm.menu_code IN ('warehouse_ops','warehouse_acceptance','warehouse_stock_mgmt') "
                 + "ORDER BY t.code, tm.menu_code")) {
      while (rs.next()) System.out.println(rs.getString(1) + " -> " + rs.getString(2));
    }
  }
}
