package ma.ensaj.proptech;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import javax.sql.DataSource;

import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.assertTrue;

@ma.ensaj.proptech.testsupport.InfrastructureExterneTest
@SpringBootTest
class OracleConnectionTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void testConnection() throws Exception {

        try (Connection connection =
                     dataSource.getConnection()) {

            assertTrue(connection.isValid(5));

            System.out.println(
                    "Connexion Oracle réussie !");
        }
    }
}
