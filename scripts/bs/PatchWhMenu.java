import java.sql.*;

public class PatchWhMenu {
  public static void main(String[] a) throws Exception {
    String url = "jdbc:postgresql://43.138.177.53:5432/meis?connectTimeout=8&socketTimeout=15";
    try (Connection c = DriverManager.getConnection(url, "med", "med123456");
         Statement st = c.createStatement()) {
      st.execute(
          "INSERT INTO public.sys_menu (menu_code,parent_code,menu_name,menu_type,path,icon,sort_order,is_active) "
              + "VALUES ('warehouse_ops','mod_warehouse','库房管理','group',NULL,NULL,2,TRUE) "
              + "ON CONFLICT (menu_code) DO UPDATE SET parent_code=EXCLUDED.parent_code, menu_name=EXCLUDED.menu_name, "
              + "menu_type=EXCLUDED.menu_type, sort_order=EXCLUDED.sort_order, is_active=EXCLUDED.is_active");
      st.execute("UPDATE public.sys_menu SET parent_code='warehouse_ops', sort_order=1 WHERE menu_code='warehouse_goods_return'");
      st.execute("UPDATE public.sys_menu SET parent_code='warehouse_ops', sort_order=2 WHERE menu_code='warehouse_outbound'");
      st.execute("UPDATE public.sys_menu SET parent_code='warehouse_ops', sort_order=3 WHERE menu_code='warehouse_return'");
      st.execute("UPDATE public.sys_menu SET parent_code='warehouse_stock_mgmt', sort_order=2 WHERE menu_code='warehouse_inventory'");
      st.execute("UPDATE public.sys_menu SET parent_code='warehouse_stock_mgmt', sort_order=1 WHERE menu_code='asset_stock_query'");
      st.execute("INSERT INTO public.sys_package_menu (package_code, menu_code) VALUES ('flagship','warehouse_ops'),('standard','warehouse_ops') ON CONFLICT DO NOTHING");
      st.execute(
          "INSERT INTO public.sys_tenant_menu (tenant_id, menu_code) "
              + "SELECT t.id, 'warehouse_ops' FROM public.sys_tenant t WHERE t.status='active' ON CONFLICT DO NOTHING");
      try (ResultSet rs = st.executeQuery(
          "SELECT menu_code,parent_code,menu_name,menu_type,sort_order FROM public.sys_menu "
              + "WHERE menu_code IN ('warehouse_ops','warehouse_acceptance','warehouse_stock_mgmt','warehouse_entry',"
              + "'warehouse_goods_return','warehouse_outbound','warehouse_return','warehouse_inventory','asset_stock_query') "
              + "ORDER BY sort_order, menu_code")) {
        while (rs.next()) {
          System.out.printf("%s | parent=%s | %s | %s | sort=%s%n",
              rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5));
        }
      }
    }
  }
}
