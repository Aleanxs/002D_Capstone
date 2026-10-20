package cl.furgonapp.tools;

import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;

/**
 * Copia los datos de la base local H2 a una base PostgreSQL vacía.
 *
 * Se ejecuta aparte de la aplicación (ver scripts/migrar-h2-a-postgres.ps1).
 * La base H2 se abre en solo lectura y no se modifica. Si PostgreSQL ya tiene
 * datos, no copia nada.
 */
public final class H2ToPostgres {

  // Orden de copia: primero las tablas de las que dependen las demás.
  static final List<String> TABLES = List.of(
    "app_user",
    "driver_profile",
    "vehicle",
    "coverage_area",
    "institution",
    "driver_institution",
    "guardian_institution",
    "driver_document",
    "media_asset",
    "quote",
    "transport_contract",
    "notification"
  );

  public static void main(String[] args) throws Exception {
    String h2Url = env(
      "H2_URL",
      "jdbc:h2:file:./data/furgonapp-accounts;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;IFEXISTS=TRUE;ACCESS_MODE_DATA=r"
    );
    String h2User = env("H2_USER", "sa");
    String h2Password = env("LOCAL_DATABASE_PASSWORD", "");
    String pgUrl = env("DATABASE_URL", "jdbc:postgresql://localhost:5432/furgonapp");
    String pgUser = env("DATABASE_USER", "furgonapp");
    String pgPassword = env("DATABASE_PASSWORD", "");

    System.out.println("Aplicando migraciones Flyway en PostgreSQL...");
    Flyway
      .configure()
      .dataSource(pgUrl, pgUser, pgPassword)
      .locations("classpath:db/migration")
      .load()
      .migrate();

    try (
      Connection source = DriverManager.getConnection(h2Url, h2User, h2Password);
      Connection target = DriverManager.getConnection(pgUrl, pgUser, pgPassword)
    ) {
      for (String table : TABLES) {
        long rows = count(target, table);
        if (rows > 0) {
          System.err.println(
            "PostgreSQL ya tiene datos en " + table + " (" + rows + " filas). " +
            "No se copió nada. Usa una base vacía."
          );
          System.exit(2);
        }
      }

      target.setAutoCommit(false);
      try {
        for (String table : TABLES) {
          int copied = copy(source, target, table);
          System.out.printf("  %-22s %d filas%n", table, copied);
        }
        for (String table : TABLES) {
          long expected = count(source, table);
          long actual = count(target, table);
          if (expected != actual) throw new IllegalStateException(
            table + ": H2 tiene " + expected + " filas y PostgreSQL " + actual
          );
        }
        target.commit();
      } catch (Exception e) {
        target.rollback();
        throw e;
      }
    }
    System.out.println("Copia terminada. La base H2 quedó intacta.");
  }

  static int copy(Connection source, Connection target, String table)
    throws SQLException {
    try (
      Statement read = source.createStatement();
      ResultSet rows = read.executeQuery("SELECT * FROM " + table)
    ) {
      ResultSetMetaData meta = rows.getMetaData();
      int columns = meta.getColumnCount();
      StringJoiner names = new StringJoiner(", ");
      StringJoiner marks = new StringJoiner(", ");
      for (int i = 1; i <= columns; i++) {
        names.add('"' + meta.getColumnLabel(i).toLowerCase(Locale.ROOT) + '"');
        marks.add("?");
      }
      String insert =
        "INSERT INTO " + table + " (" + names + ") VALUES (" + marks + ")";
      int count = 0;
      try (PreparedStatement write = target.prepareStatement(insert)) {
        while (rows.next()) {
          for (int i = 1; i <= columns; i++) {
            Object value = rows.getObject(i);
            if (value == null) write.setNull(i, Types.NULL);
            else write.setObject(i, value);
          }
          write.addBatch();
          if (++count % 200 == 0) write.executeBatch();
        }
        write.executeBatch();
      }
      return count;
    }
  }

  static long count(Connection connection, String table) throws SQLException {
    try (
      Statement s = connection.createStatement();
      ResultSet r = s.executeQuery("SELECT COUNT(*) FROM " + table)
    ) {
      r.next();
      return r.getLong(1);
    }
  }

  static String env(String name, String fallback) {
    String value = System.getenv(name);
    return value == null || value.isBlank() ? fallback : value;
  }
}
