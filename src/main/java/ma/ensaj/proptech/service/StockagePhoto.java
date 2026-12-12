package ma.ensaj.proptech.service;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import ma.ensaj.proptech.entity.*;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;

@Component
public class StockagePhoto {
    private static final int MAX = 5 * 1024 * 1024;
    private static final String TAILLE = "Cette photo dépasse la limite de 5 Mo.";
    private static final String FORMAT = "Format non accepté. Choisissez une image JPG, PNG ou WebP.";
    private static final String DOSSIER = "photos-annonces/";
    private final String racine;

    // Distinguer les refus explicites des erreurs internes des décodeurs ImageIO.
    private static final class ImageRefusee extends IllegalArgumentException {
        ImageRefusee(String message) { super(message); }
    }

    public StockagePhoto(@Value("${proptech.documents.racine:}") String racine) {
        this.racine = racine;
    }

    private Path chemin(String cle) throws IOException {
        if (!cle.matches("photos-annonces/[0-9a-f-]{36}[.]jpg") || racine.isBlank() || !Path.of(racine).isAbsolute())
            throw new IOException("Stockage photo invalide");
        Path dossier = Path.of(racine).toRealPath().resolve(DOSSIER);
        if (Files.isSymbolicLink(dossier)) throw new IOException("Répertoire interdit");
        return dossier.resolve(cle.substring(DOSSIER.length()));
    }

    // Décoder puis réencoder élimine les métadonnées privées et le contenu ajouté au fichier.
    static byte[] normaliser(MultipartFile fichier) {
        String nom = Objects.toString(fichier.getOriginalFilename(), "");
        if (fichier.getSize() > MAX) throw new IllegalArgumentException(TAILLE);
        if (fichier.isEmpty()) throw new IllegalArgumentException("Image illisible : le fichier est vide.");
        if (nom.contains("/") || nom.contains("\\") || nom.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Nom de photo interdit. Renommez le fichier sans chemin ni caractère de contrôle.");
        String format = switch (nom.substring(nom.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)) {
            case "jpg", "jpeg" -> "jpeg";
            case "png" -> "png";
            case "webp" -> "webp";
            default -> throw new IllegalArgumentException(FORMAT);
        };
        if (!nom.contains(".") || !("image/" + format).equalsIgnoreCase(fichier.getContentType()))
            throw new IllegalArgumentException("Format non accepté : le type déclaré ne correspond pas à l’extension.");
        byte[] donnees;
        try (var flux = fichier.getInputStream()) {
            donnees = flux.readNBytes(MAX + 1);
        } catch (IOException e) {
            throw new IllegalArgumentException("Stockage temporaire indisponible. Réessayez l’import.", e);
        }
        if (donnees.length > MAX) throw new IllegalArgumentException(TAILLE);
        try {
            if (format.equals("webp") && donnees.length > 20 && donnees[12] == 'V' && donnees[15] == 'X'
                    && (donnees[20] & 2) != 0) throw new ImageRefusee("Format non accepté : WebP animé.");
            if (format.equals("png")) {
                var chunks = java.nio.ByteBuffer.wrap(donnees);
                for (int i = 8; i <= donnees.length - 12; ) {
                    int longueur = chunks.getInt(i);
                    if (longueur < 0 || longueur > donnees.length - i - 12) throw new IOException();
                    if (chunks.getInt(i + 4) == 0x6163544C) throw new ImageRefusee("Format non accepté : PNG animé.");
                    i += longueur + 12;
                }
            }
            try (var entree = new MemoryCacheImageInputStream(new ByteArrayInputStream(donnees))) {
                var lecteurs = ImageIO.getImageReaders(entree);
                if (!lecteurs.hasNext()) throw new IOException();
                var lecteur = lecteurs.next();
                try {
                    if (!format.equalsIgnoreCase(lecteur.getFormatName())) throw new ImageRefusee(FORMAT);
                    lecteur.setInput(entree, false, true);
                    int w = lecteur.getWidth(0), h = lecteur.getHeight(0);
                    if (w < 1 || h < 1 || w > 10000 || h > 10000 || (long) w * h > 20000000)
                        throw new ImageRefusee("Dimensions excessives : 20 mégapixels et 10 000 pixels par côté maximum.");
                    lecteur.addIIOReadWarningListener((source, message) -> {
                        throw new ImageRefusee("Image illisible ou endommagée.");
                    });
                    var source = lecteur.read(0);
                    double facteur = Math.min(1.0, 2048.0 / Math.max(w, h));
                    var cible = new BufferedImage(Math.max(1,(int)(w * facteur)),
                            Math.max(1,(int)(h * facteur)), BufferedImage.TYPE_INT_RGB);
                    var dessin = cible.createGraphics();
                    try {
                        dessin.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                                java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                        dessin.drawImage(source, 0, 0, cible.getWidth(), cible.getHeight(), Color.WHITE, null);
                    } finally { dessin.dispose(); }
                    var sortie = new ByteArrayOutputStream();
                    if (!ImageIO.write(cible, "jpeg", sortie) || sortie.size() > MAX) throw new IOException();
                    return sortie.toByteArray();
                } finally { lecteur.dispose(); }
            }
        } catch (ImageRefusee e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException("Image illisible ou endommagée. Essayez de la réexporter.", e);
        }
    }

    Document creer(Annonce annonce, MultipartFile fichier) throws IOException {
        byte[] contenu = normaliser(fichier);
        String cle = DOSSIER + UUID.randomUUID() + ".jpg";
        Path path = chemin(cle);
        Files.createDirectories(path.getParent());
        try (var sortie = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW)) {
            nettoyer(path, TransactionSynchronization.STATUS_ROLLED_BACK);
            sortie.write(contenu);
        }
        var document = new Document();
        document.setAuteur(annonce.getAgent());
        document.setBien(annonce.getBien());
        document.setContexte(ContexteDocument.BIEN);
        // Oracle limite NOM_ORIGINAL à 255 octets. La clé physique reste un UUID.
        String nom = fichier.getOriginalFilename();
        document.setNomOriginal(nom.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 255
                ? nom : "photo" + nom.substring(nom.lastIndexOf('.')));
        document.setTypeContenu("image/jpeg");
        document.setCleStockage(cle);
        document.setTailleOctets(contenu.length);
        document.setCreeLe(LocalDateTime.now());
        return document;
    }

    byte[] lire(Document document) throws IOException {
        try (var flux = Files.newInputStream(chemin(document.getCleStockage()), LinkOption.NOFOLLOW_LINKS)) {
            byte[] contenu = flux.readNBytes(MAX + 1);
            if (contenu.length > MAX || contenu.length != document.getTailleOctets()) throw new IOException();
            return contenu;
        }
    }

    void retirer(Document document) throws IOException {
        nettoyer(chemin(document.getCleStockage()), TransactionSynchronization.STATUS_COMMITTED);
    }

    private void nettoyer(Path path, int quand) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int statut) {
                if (statut != quand) return;
                try { Files.deleteIfExists(path); }
                catch (IOException e) {
                    LoggerFactory.getLogger(StockagePhoto.class).warn("Nettoyage photo à reprendre pour {}", path.getFileName());
                }
            }
        });
    }
}
