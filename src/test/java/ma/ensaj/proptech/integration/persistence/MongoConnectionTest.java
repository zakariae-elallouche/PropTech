package ma.ensaj.proptech.integration.persistence;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("external")
class MongoConnectionTest {

    @Test
    void testConnection() {

        try (MongoClient client = MongoClients.create(
                "mongodb://localhost:27017")) {

            Document result = client
                    .getDatabase("proptech")
                    .runCommand(new Document("ping", 1));

            assertEquals(1.0, result.getDouble("ok"));

            System.out.println("Connexion MongoDB reussie !");
        }
    }
}
