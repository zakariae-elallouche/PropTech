package ma.ensaj.proptech.repository;

import ma.ensaj.proptech.entites.Annonce;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface AnnonceRepository extends JpaRepository<Annonce, Long> {
    List<Annonce> findByAgent_IdAndStatutOrderByIdDesc(Long agentId, String statut);

    Optional<Annonce> findByIdAndAgent_IdAndStatut(Long id, Long agentId, String statut);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Annonce> findPourModificationByIdAndAgent_IdAndStatut(Long id, Long agentId, String statut);
}
