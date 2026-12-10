import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

/** Force-apply public/R__menus.sql (dev: Flyway repair can skip changed R__). */
public class ApplyMenus {
  public static void main(String[] args) throws Exception {
    String url = args.length > 0 ? args[0] : "jdbc:postgresql://43.138.177.53:5432/meis";
    String user = args.length > 1 ? args[1] : "med";
    String pass = args.length > 2 ? args[2] : "med123456";
    Path sqlPath = args.length > 3
        ? Path.of(args[3])
        : Path.of("e:/sbworkspace/meis-tenant/src/main/resources/db/migrations/public/R__menus.sql");

    String sql = Files.readString(sqlPath, StandardCharsets.UTF_8);
    System.out.println("Applying " + sqlPath.toAbsolutePath() + " -> " + url);

    try (Connection c = DriverManager.getConnection(url, user, pass);
         Statement st = c.createStatement()) {
      c.setAutoCommit(false);
      st.execute(sql);
      c.commit();
      System.out.println("R__menus.sql applied OK");

      try (ResultSet rs = st.executeQuery(
          "SELECT menu_code, parent_code, menu_name, menu_type, sort_order "
              + "FROM public.sys_menu "
              + "WHERE menu_code IN ('warehouse_acceptance','warehouse_stock_mgmt','warehouse_entry','asset_stock_query') "
              + "   OR parent_code IN ('mod_warehouse','warehouse_acceptance','warehouse_stock_mgmt') "
              + "ORDER BY sort_order, menu_code")) {
        System.out.println("--- warehouse menu rows ---");
        while (rs.next()) {
          System.out.printf("%s | parent=%s | %s | %s | sort=%s%n",
              rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5));
        }
      }
    }
  }
}
