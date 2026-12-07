package ma.ensaj.proptech.repository.jpa;

import jakarta.persistence.LockModeType;
import ma.ensaj.proptech.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface AnnonceRepository extends JpaRepository<Annonce, Long> {
    @Query("select a from Annonce a where a.agent.id = :agentId and a.statut = :statut and exists "
            + "(select f.id from AffectationAgentBien f where f.bien = a.bien and f.agent.id = :agentId and f.actif = true)")
    Page<Annonce> findAutorisees(@Param("agentId") Long agentId, @Param("statut") StatutAnnonce statut,
                                Pageable pageable);

    Optional<Annonce> findByIdAndAgent_IdAndStatut(Long id, Long agentId, StatutAnnonce statut);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Annonce a where a.id = :id and a.agent.id = :agentId and a.statut = :statut")
    Optional<Annonce> findPourModification(@Param("id") Long id, @Param("agentId") Long agentId,
                                          @Param("statut") StatutAnnonce statut);
}
