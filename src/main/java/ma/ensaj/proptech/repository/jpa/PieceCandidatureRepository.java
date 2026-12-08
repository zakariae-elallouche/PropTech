package ma.ensaj.proptech.repository.jpa;
import ma.ensaj.proptech.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface PieceCandidatureRepository extends JpaRepository<Document,Long> {
    List<Document> findByCandidatureIdAndContexteOrderById(Long id,ContexteDocument contexte);
    Optional<Document> findByIdAndCandidatureIdAndContexte(Long id,Long dossier,ContexteDocument contexte);
}
