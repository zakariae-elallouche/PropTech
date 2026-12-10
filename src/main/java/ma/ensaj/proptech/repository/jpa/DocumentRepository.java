package ma.ensaj.proptech.repository.jpa;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import ma.ensaj.proptech.entity.Document;
import ma.ensaj.proptech.entity.ContexteDocument;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    long countByContexte(ContexteDocument contexte);

    // 1. Lister les documents d'un bien
    Page<Document> findByBien_IdAndContexte(
        Long bienId,
        ContexteDocument contexte,
        Pageable pageable
    );

    // 2. Rechercher un document appartenant à un bien
    Optional<Document> findByIdAndBien_IdAndContexte(
        Long id,
        Long bienId,
        ContexteDocument contexte
    );

    // 3. Rechercher un document par sa clé de stockage
    Optional<Document> findByCleStockage(String cleStockage);

    // 4. Vérifier l'existence d'une clé de stockage
    boolean existsByCleStockage(String cleStockage);

    // 5. Compter les documents d'un bien
    long countByBien_IdAndContexte(Long bienId, ContexteDocument contexte);

    // 6. Vérifier si un bien possède des documents
    boolean existsByBien_IdAndContexte(Long bienId, ContexteDocument contexte);
}
