package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.CreneauAgent;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;

public interface CreneauAgentRepository extends JpaRepository<CreneauAgent, Long> {
    Page<CreneauAgent> findByAgent_IdOrderByDebutAscIdAsc(Long agentId, Pageable pagination);
    boolean existsByAgent_IdAndDebutLessThanAndFinGreaterThan(
            Long agentId, LocalDateTime nouvelleFin, LocalDateTime nouveauDebut);
}
