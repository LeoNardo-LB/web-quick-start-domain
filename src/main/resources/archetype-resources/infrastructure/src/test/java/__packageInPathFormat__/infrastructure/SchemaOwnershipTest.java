package ${package}.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * Context boundaries at the database level: same-context foreign keys are allowed,
 * cross-context keys are rejected. Ownership is declared in db/table-owners.properties.
 */
class SchemaOwnershipTest {

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"h2", "sqlite"})
    void productionSchemaUsesDeclaredOwnersAndKeepsForeignKeysInContext(String dialect) throws Exception {
        try (Connection connection = open(dialect)) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/schema.sql"));
            Map<String, String> owners = loadTableOwners();

            assertThat(lowerCase(tableNames(connection)))
                    .as("db tables and db/table-owners.properties")
                    .containsExactlyInAnyOrderElementsOf(owners.keySet());
            assertThat(crossContextReferences(connection, owners))
                    .as("foreign keys crossing table owners")
                    .isEmpty();
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"h2", "sqlite"})
    void crossContextForeignKeyIsRejected(String dialect) throws Exception {
        try (Connection connection = open(dialect); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE order_orders (id INTEGER PRIMARY KEY)");
            statement.execute("CREATE TABLE inventory_stock (id INTEGER PRIMARY KEY, order_id INTEGER,"
                    + " CONSTRAINT fk_cross FOREIGN KEY (order_id) REFERENCES order_orders(id))");

            Map<String, String> owners = Map.of("order_orders", "order", "inventory_stock", "inventory");

            assertThat(crossContextReferences(connection, owners))
                    .containsExactly("inventory_stock[inventory] -> order_orders[order]");
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"h2", "sqlite"})
    void sameContextForeignKeyIsAllowed(String dialect) throws Exception {
        try (Connection connection = open(dialect); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE inventory_stock (id INTEGER PRIMARY KEY)");
            statement.execute("CREATE TABLE inventory_reservation (id INTEGER PRIMARY KEY, stock_id INTEGER,"
                    + " CONSTRAINT fk_same FOREIGN KEY (stock_id) REFERENCES inventory_stock(id))");

            Map<String, String> owners = Map.of("inventory_stock", "inventory", "inventory_reservation", "inventory");

            assertThat(crossContextReferences(connection, owners)).isEmpty();
        }
    }

    private static Connection open(String dialect) throws SQLException {
        if (dialect.equals("sqlite")) {
            return DriverManager.getConnection("jdbc:sqlite::memory:");
        }
        return DriverManager.getConnection(
                "jdbc:h2:mem:ownership-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
    }

    private static Map<String, String> loadTableOwners() throws Exception {
        Properties properties = new Properties();
        try (InputStream input = new ClassPathResource("db/table-owners.properties").getInputStream()) {
            properties.load(input);
        }
        Map<String, String> owners = new TreeMap<>();
        for (String table : properties.stringPropertyNames()) {
            String owner = properties.getProperty(table).trim();
            assertThat(owner).as("owner of table %s", table).isNotBlank();
            owners.put(table.toLowerCase(Locale.ROOT), owner);
        }
        assertThat(owners).as("db/table-owners.properties").isNotEmpty();
        return owners;
    }

    private static Set<String> tableNames(Connection connection) throws SQLException {
        DatabaseMetaData metadata = connection.getMetaData();
        Set<String> names = new TreeSet<>();
        try (ResultSet tables = metadata.getTables(connection.getCatalog(), schema(connection), "%", new String[] {"TABLE"})) {
            while (tables.next()) {
                String name = tables.getString("TABLE_NAME");
                if (name != null && !name.toLowerCase(Locale.ROOT).startsWith("sqlite_")) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    private static Set<String> crossContextReferences(Connection connection, Map<String, String> owners)
            throws SQLException {
        DatabaseMetaData metadata = connection.getMetaData();
        Set<String> violations = new TreeSet<>();
        for (String table : tableNames(connection)) {
            try (ResultSet keys = metadata.getImportedKeys(connection.getCatalog(), schema(connection), table)) {
                while (keys.next()) {
                    String source = keys.getString("FKTABLE_NAME").toLowerCase(Locale.ROOT);
                    String target = keys.getString("PKTABLE_NAME").toLowerCase(Locale.ROOT);
                    String sourceOwner = owners.get(source);
                    String targetOwner = owners.get(target);
                    if (sourceOwner == null || targetOwner == null) {
                        violations.add(source + " -> " + target + " (undeclared table)");
                    } else if (!sourceOwner.equals(targetOwner)) {
                        violations.add(source + "[" + sourceOwner + "] -> " + target + "[" + targetOwner + "]");
                    }
                }
            }
        }
        return violations;
    }

    private static String schema(Connection connection) throws SQLException {
        return connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("sqlite")
                ? null
                : "PUBLIC";
    }

    private static Set<String> lowerCase(Set<String> names) {
        Set<String> normalized = new TreeSet<>();
        for (String name : names) {
            normalized.add(name.toLowerCase(Locale.ROOT));
        }
        return normalized;
    }
}
