package ma.ensaj.proptech.integration.persistence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("external")
class OracleConnectionTest {

    @Test
    void testConnection() throws Exception {

        DriverManagerDataSource dataSource =
                new DriverManagerDataSource();

        dataSource.setDriverClassName(
                "oracle.jdbc.OracleDriver");

        dataSource.setUrl(
                "jdbc:oracle:thin:@//localhost:1522/XEPDB1");

        dataSource.setUsername("proptech");

        dataSource.setPassword(
                System.getenv("ORACLE_PASSWORD"));

        try (Connection connection =
                     dataSource.getConnection()) {

            assertTrue(connection.isValid(5));

            System.out.println(
                    "Connexion Oracle réussie !");
        }
    }
}
