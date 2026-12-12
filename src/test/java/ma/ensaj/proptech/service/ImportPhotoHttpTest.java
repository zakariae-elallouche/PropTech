package ma.ensaj.proptech.service;

import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.http.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import org.apache.catalina.startup.Tomcat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.support.StandardServletMultipartResolver;

import static ma.ensaj.proptech.testsupport.MetierFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class ImportPhotoHttpTest {
    // Vrai POST multipart sur loopback, sans Oracle ni serveur applicatif de production.
    @Test void importeTroisImagesEtRelitLesJpeg(@TempDir Path dossier) throws Exception {
        var serveur = new Tomcat();
        serveur.setBaseDir(dossier.toString());
        serveur.setPort(0);
        serveur.getConnector().setProperty("address", "127.0.0.1");
        var contexte = serveur.addContext("", dossier.toString());
        var servlet = Tomcat.addServlet(contexte, "photos", new HttpServlet() {
            @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
                var resolver = new StandardServletMultipartResolver();
                var multipart = resolver.resolveMultipart(req);
                TransactionSynchronizationManager.initSynchronization();
                try {
                    var stockage = new StockagePhoto(dossier.toString());
                    var offre = annonce(utilisateur(7L,"AGENT"), bien());
                    var doc = stockage.creer(offre, multipart.getFile("fichiers"));
                    res.getOutputStream().write(new StockagePhoto(dossier.toString()).lire(doc));
                } finally {
                    TransactionSynchronizationManager.clearSynchronization();
                    resolver.cleanupMultipart(multipart);
                }
            }
        });
        servlet.setMultipartConfigElement(new MultipartConfigElement(dossier.toString(), 5242880, 51L*1024*1024, 0));
        contexte.addServletMappingDecoded("/photos", "photos");
        try {
            serveur.start();
            var uri = URI.create("http://127.0.0.1:" + serveur.getConnector().getLocalPort() + "/photos");
            try (var client = HttpClient.newHttpClient()) {
                for (String ext : new String[]{"jpg", "png", "webp"}) {
                    String type = ext.equals("jpg") ? "jpeg" : ext;
                    byte[] image = ext.equals("jpg")
                            ? Files.readAllBytes(Path.of("src/main/resources/static/images/villa.jpg"))
                            : StockagePhotoTest.image(type).getBytes();
                    assertTrue(image.length > 0 && image.length < 5242880);
                    String nom = "a".repeat(185) + "." + ext;
                    String debut = "--proptech\r\nContent-Disposition: form-data; name=\"fichiers\"; filename=\"" +
                            nom + "\"\r\nContent-Type: image/" + type + "\r\n\r\n";
                    var corps = HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofString(debut),
                            HttpRequest.BodyPublishers.ofByteArray(image),
                            HttpRequest.BodyPublishers.ofString("\r\n--proptech--\r\n"));
                    var req = HttpRequest.newBuilder(uri).header("Content-Type","multipart/form-data; boundary=proptech")
                            .POST(corps).build();
                    var retour = client.send(req, HttpResponse.BodyHandlers.ofByteArray());
                    assertEquals(200, retour.statusCode(), ext);
                    assertNotNull(ImageIO.read(new ByteArrayInputStream(retour.body())), ext);
                }
            }
        } finally {
            serveur.stop();
            serveur.destroy();
        }
    }
}
