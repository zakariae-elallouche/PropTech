package ma.ensaj.proptech.service.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.LinkOption;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.web.multipart.MultipartFile;
import ma.ensaj.proptech.config.FileStorageProperties;
import ma.ensaj.proptech.exception.FileStorageException;
import ma.ensaj.proptech.exception.InvalidFileException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class LocalFileStorageService implements FileStorageService {
    private final FileStorageProperties properties;
    private Path rootLocation;

    // 1. Initialisation du dossier
    @PostConstruct
    public void init() {
        try {
            Path configuredPath = Paths.get(properties.getLocation()).toAbsolutePath().normalize();
            Files.createDirectories(configuredPath);
            rootLocation = configuredPath.toRealPath();
            if (!Files.isDirectory(rootLocation)) {
                throw new FileStorageException("Le chemin de stockage est invalide");
            }
        } catch (IOException exception) {
            throw new FileStorageException("Impossible d'initialiser le stockage", exception);
        }
    }

    // 2. Stocker un fichier
    @Override
    public StoredFile store(MultipartFile file) {
        validateFile(file);
        String nomOriginal = validateOriginalFilename(file.getOriginalFilename());
        String typeContenu = detectContentType(file);
        if (!properties.getAllowedContentTypes().contains(typeContenu)) {
            throw new InvalidFileException("Format de fichier non autorisé");
        }
        String extension = getExtension(typeContenu);
        String cleStockage = UUID.randomUUID().toString() + extension;
        Path destination = resolvePath(cleStockage);
        boolean created = false;

        try (InputStream input = file.getInputStream()) {
            long tailleReelle = 0;
            try (var output = Files.newOutputStream(destination,
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                created = true;
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    tailleReelle += read;
                    if (tailleReelle > properties.getMaxFileSize()) {
                        throw new InvalidFileException("Le fichier dépasse la taille maximale");
                    }
                    output.write(buffer, 0, read);
                }
            }
            if (tailleReelle == 0) {
                throw new InvalidFileException("Le fichier est vide");
            }
            return new StoredFile(cleStockage, nomOriginal, typeContenu, tailleReelle);
        } catch (IOException exception) {
            if (created) {
                cleanup(destination, exception);
            }
            throw new FileStorageException("Impossible de stocker le fichier", exception);
        } catch (RuntimeException exception) {
            if (created) {
                cleanup(destination, exception);
            }
            throw exception;
        }
    }

    // 3. Charger un fichier
    @Override
    public Resource load(String cleStockage) {
        Path path = resolvePath(cleStockage);
        try {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                throw new ResourceNotFoundException("Fichier introuvable");
            }
            Resource resource = new UrlResource(path.toUri());
            if (!resource.isReadable()) {
                throw new FileStorageException("Le fichier ne peut pas être lu");
            }
            return resource;
        } catch (IOException exception) {
            throw new FileStorageException("Impossible de charger le fichier", exception);
        }
    }

    // 4. Supprimer un fichier
    @Override
    public void delete(String cleStockage) {
        Path path = resolvePath(cleStockage);
        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            throw new FileStorageException("Impossible de supprimer le fichier", exception);
        }
    }

    // 5. Vérifier l'existence
    @Override
    public boolean exists(String cleStockage) {
        return Files.isRegularFile(resolvePath(cleStockage), LinkOption.NOFOLLOW_LINKS);
    }

    // 6. Validation de la taille
    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("Le fichier est obligatoire");
        }
        if (file.getSize() > properties.getMaxFileSize()) {
            throw new InvalidFileException("Le fichier dépasse la taille maximale");
        }
    }

    // 7. Validation du nom original
    private String validateOriginalFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new InvalidFileException("Le nom du fichier est invalide");
        }
        String name = filename.trim();
        if (name.contains("/") || name.contains("\\") || name.contains(":")
                || name.equals(".") || name.equals("..")
                || name.chars().anyMatch(Character::isISOControl) || name.length() > 255) {
            throw new InvalidFileException("Le nom du fichier est interdit");
        }
        return name;
    }

    // 8. Détecter le format par signature binaire
    private String detectContentType(MultipartFile file) {
        try (InputStream input = file.getInputStream()) {
            byte[] header = input.readNBytes(8);
            if (startsWith(header, 0x25, 0x50, 0x44, 0x46, 0x2D)) {
                return "application/pdf";
            }
            if (startsWith(header, 0xFF, 0xD8, 0xFF)) {
                return "image/jpeg";
            }
            if (startsWith(header, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
                return "image/png";
            }
            throw new InvalidFileException("Le contenu du fichier est non reconnu");
        } catch (IOException exception) {
            throw new FileStorageException("Impossible de vérifier le fichier", exception);
        }
    }

    // 9. Comparer une signature binaire
    private boolean startsWith(byte[] data, int... signature) {
        if (data.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((data[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }

    // 10. Extension basée sur le contenu
    private String getExtension(String contentType) {
        return switch (contentType) {
            case "application/pdf" -> ".pdf";
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            default -> throw new InvalidFileException("Extension non prise en charge");
        };
    }

    // 11. Résolution sécurisée du chemin
    private Path resolvePath(String cleStockage) {
        if (cleStockage == null || !cleStockage.matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(pdf|jpg|png)")) {
            throw new FileStorageException("Clé de stockage invalide");
        }
        Path path = rootLocation.resolve(cleStockage).normalize();
        if (!path.startsWith(rootLocation)) {
            throw new FileStorageException("Chemin de stockage interdit");
        }
        if (Files.isSymbolicLink(path)) {
            throw new FileStorageException("Lien symbolique interdit");
        }
        return path;
    }

    // 12. Nettoyage en cas d'échec
    private void cleanup(Path path, Throwable originalException) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException cleanupException) {
            originalException.addSuppressed(cleanupException);
        }
    }
}
