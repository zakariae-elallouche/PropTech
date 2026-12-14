package ma.ensaj.proptech.service;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.*;
import static ma.ensaj.proptech.testsupport.MetierFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class StockagePhotoTest {
    static MockMultipartFile image(String format) throws IOException {
        var sortie = new ByteArrayOutputStream();
        if (format.equals("webp")) {
            sortie.write(Base64.getDecoder().decode(
                "UklGRjoAAABXRUJQVlA4IC4AAADQAQCdASoEAAQAAUAmJaACdLoB+AADsAD+82mX/mwIGaH0wf+mkeNI8aR8poAA"));
        } else {
            ImageIO.write(new BufferedImage(4,4,BufferedImage.TYPE_INT_RGB), format, sortie);
        }
        return new MockMultipartFile("fichiers", "test." + format, "image/" + format, sortie.toByteArray());
    }

    @ParameterizedTest @ValueSource(strings={"jpeg","png","webp"})
    void reencodeLesTroisFormatsEnJpeg(String format) throws IOException {
        var donnees = StockagePhoto.normaliser(image(format));
        assertEquals(255, donnees[0] & 255);
        assertEquals(216, donnees[1] & 255);
        assertEquals(4, ImageIO.read(new ByteArrayInputStream(donnees)).getWidth());
    }

    @Test void refuseLeContenuDeguiseEtLesDepassements() throws IOException {
        for (byte[] octets : new byte[][]{image("png").getBytes(), "%PDF-".getBytes(), new byte[5242881]}) {
            var fichier = new MockMultipartFile("fichiers","photo.jpg","image/jpeg",octets);
            assertThrows(IllegalArgumentException.class, () -> StockagePhoto.normaliser(fichier));
        }
    }

    @ParameterizedTest @ValueSource(ints = {180, 181, 255})
    void accepteJpg45722OctetsAvecNomLong(int longueur) throws IOException {
        // Un segment de commentaire JPEG valide ajuste la taille sans modifier les pixels.
        byte[] jpeg = image("jpeg").getBytes();
        int commentaire = 45_722 - jpeg.length - 4;
        var sortie = new ByteArrayOutputStream();
        var flux = new DataOutputStream(sortie);
        flux.write(jpeg, 0, 2);
        flux.writeShort(0xFFFE);
        flux.writeShort(commentaire + 2);
        flux.write(new byte[commentaire]);
        flux.write(jpeg, 2, jpeg.length - 2);
        String nom = "Villa_9-Az".repeat(26).substring(0, longueur - 4) + ".jpg";
        var fichier = new MockMultipartFile("fichiers", nom, "image/jpeg", sortie.toByteArray());
        assertEquals(45_722, fichier.getSize());
        assertEquals(longueur, nom.length());
        var contenu = StockagePhoto.normaliser(fichier);
        assertEquals(4, ImageIO.read(new ByteArrayInputStream(contenu)).getWidth());
    }

    @Test void messagesDistinctsSelonLaCause() throws IOException {
        var jpg = image("jpeg").getBytes();
        verifierErreur("photo.jpg", new byte[5242881], "5 Mo");
        verifierErreur("photo.gif", jpg, "Format non accepté");
        verifierErreur("photo.jpg", image("png").getBytes(), "Format non accepté");
        verifierErreur("photo.jpg", new byte[]{1,2,3}, "Image illisible");
        verifierErreur("photo.jpg", new byte[0], "vide");
        verifierErreur("../photo.jpg", jpg, "Nom de photo interdit");
        verifierErreur("C:\\photo.jpg", jpg, "Nom de photo interdit");
    }

    private void verifierErreur(String nom, byte[] contenu, String motif) {
        var fichier = new MockMultipartFile("fichiers", nom, "image/jpeg", contenu);
        var erreur = assertThrows(IllegalArgumentException.class, () -> StockagePhoto.normaliser(fichier));
        assertTrue(erreur.getMessage().contains(motif), erreur.getMessage());
    }

    @Test void nomUnicodeRespecteLaColonneOracle(@TempDir Path racine) throws IOException {
        var photo = new MockMultipartFile("fichiers", "é".repeat(140) + ".jpg", "image/jpeg", image("jpeg").getBytes());
        TransactionSynchronizationManager.initSynchronization();
        try {
            var doc = new StockagePhoto(racine.toString()).creer(annonce(utilisateur(7L,"AGENT"),bien()), photo);
            assertEquals("photo.jpg", doc.getNomOriginal());
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }

    @Test void rollbackSupprimeLeFichierCree(@TempDir Path racine) throws IOException {
        var stockage = new StockagePhoto(racine.toString());
        TransactionSynchronizationManager.initSynchronization();
        try {
            var d = stockage.creer(annonce(utilisateur(7L,"AGENT"),bien()),image("jpeg"));
            assertTrue(Files.exists(racine.resolve(d.getCleStockage())));
            for (var action : TransactionSynchronizationManager.getSynchronizations())
                action.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            assertFalse(Files.exists(racine.resolve(d.getCleStockage())));
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }
}
