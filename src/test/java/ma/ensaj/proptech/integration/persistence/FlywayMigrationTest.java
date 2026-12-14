package ma.ensaj.proptech.integration.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@Tag("external")
class FlywayMigrationTest {

    @Test
    void testMigration() {

        Flyway flyway = Flyway.configure()
                .dataSource(
                    "jdbc:oracle:thin:@//localhost:1522/XEPDB1",
                    "proptech",
                    System.getenv("ORACLE_PASSWORD")
                )
                .locations("classpath:db/migration")
                .load();

        assertDoesNotThrow(() -> flyway.migrate());

        System.out.println("Migrations executees !");
    }
}
