package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.Bien;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface BienRepository extends JpaRepository<Bien, Long> {
    @Query("select b from Bien b where b.actif = true and exists "
            + "(select a.id from AffectationAgentBien a where a.bien = b and a.agent.id = :agentId and a.actif = true)")
    Page<Bien> findAutorises(@Param("agentId") Long agentId, Pageable pageable);
}
