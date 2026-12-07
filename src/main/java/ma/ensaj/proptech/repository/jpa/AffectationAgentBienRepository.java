package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.AffectationAgentBien;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AffectationAgentBienRepository extends JpaRepository<AffectationAgentBien, Long> {
    boolean existsByBien_IdAndAgent_IdAndActifTrue(Long bienId, Long agentId);
}
