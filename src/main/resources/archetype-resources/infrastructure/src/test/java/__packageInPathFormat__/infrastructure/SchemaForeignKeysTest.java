package ${package}.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * Deliberately stricter than a cross-context FK check: this scaffold allows no database
 * foreign keys at all. Contexts meet through IDs, never through database constraints.
 */
class SchemaForeignKeysTest {

    @Test
    void productionSchemaHasNoForeignKeyConstraints() throws Exception {
        try (Connection connection = newDatabase("production-schema")) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/schema.sql"));

            assertThat(foreignKeyCount(connection))
                    .as("foreign keys in db/schema.sql; contexts must meet through IDs")
                    .isZero();
        }
    }

    @Test
    void detectorRecognisesForeignKeyConstraints() throws Exception {
        try (Connection connection = newDatabase("detector"); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE parent_table (id INT PRIMARY KEY)");
            statement.execute("CREATE TABLE child_table (id INT PRIMARY KEY, parent_id INT,"
                    + " CONSTRAINT fk_child_parent FOREIGN KEY (parent_id) REFERENCES parent_table(id))");

            assertThat(foreignKeyCount(connection)).isEqualTo(1);
        }
    }

    private static Connection newDatabase(String name) throws SQLException {
        return DriverManager.getConnection(
                "jdbc:h2:mem:" + name + "-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
    }

    private static int foreignKeyCount(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "SELECT COUNT(*) FROM INFORMATION_SCHEMA.REFERENTIAL_CONSTRAINTS"
                                + " WHERE CONSTRAINT_SCHEMA = 'PUBLIC'")) {
            result.next();
            return result.getInt(1);
        }
    }
}
