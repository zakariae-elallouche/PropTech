package ma.ensaj.proptech;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ma.ensaj.proptech.testsupport.InfrastructureExterneTest
@SpringBootTest
class MongoConnectionTest {

    @Value("${spring.data.mongodb.uri}")
    private String mongoUri;

    @Test
    void testConnection() {

        try (MongoClient client = MongoClients.create(
                mongoUri)) {

            Document result = client
                    .getDatabase(new com.mongodb.ConnectionString(mongoUri).getDatabase())
                    .runCommand(new Document("ping", 1));

            assertEquals(1.0, result.getDouble("ok"));

            System.out.println("Connexion MongoDB reussie !");
        }
    }
}
