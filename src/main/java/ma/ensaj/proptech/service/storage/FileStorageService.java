package ma.ensaj.proptech.service.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface FileStorageService {
    // Stocker un fichier
    StoredFile store(MultipartFile file);

    // Charger un fichier
    Resource load(String cleStockage);

    // Supprimer un fichier
    void delete(String cleStockage);

    // Vérifier son existence
    boolean exists(String cleStockage);
}
