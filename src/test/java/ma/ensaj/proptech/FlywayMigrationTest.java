package ma.ensaj.proptech;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@ma.ensaj.proptech.testsupport.InfrastructureExterneTest
@SpringBootTest
class FlywayMigrationTest {

    @Autowired
    private Flyway flyway;

    @Test
    void testMigration() {

        assertDoesNotThrow(() -> flyway.migrate());

        System.out.println("Migrations executees !");
    }
}
