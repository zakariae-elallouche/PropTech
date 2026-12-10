package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.Bien;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface BienRepository extends JpaRepository<Bien, Long> {

    @Query("""
        select b from Bien b where (:actif is null or b.actif = :actif)
        and (:proprietaireId is null or b.proprietaire.id = :proprietaireId)
        and (:agentId is null or exists (select a.id from AffectationAgentBien a
             where a.bien = b and a.agent.id = :agentId and a.actif = true))
        """)
    Page<Bien> findPourConsultation(@Param("actif") Boolean actif,
        @Param("proprietaireId") Long proprietaireId, @Param("agentId") Long agentId, Pageable pageable);

    long countByActif(boolean actif);
	
    @Query("select b from Bien b where b.actif = true and exists "
            + "(select a.id from AffectationAgentBien a where a.bien = b and a.agent.id = :agentId and a.actif = true)")
    Page<Bien> findAutorises(@Param("agentId") Long agentId, Pageable pageable);
    
    boolean existsByReference(String reference);

    Optional<Bien> findByReference(String reference);

    Page<Bien> findByActifTrue(Pageable pageable);

    Page<Bien> findByProprietaire_Id(
        Long proprietaireId,
        Pageable pageable
    );

    Page<Bien> findByProprietaire_IdAndActifTrue(
        Long proprietaireId,
        Pageable pageable
    );

    boolean existsByIdAndProprietaire_Id(
        Long id,
        Long proprietaireId
    );
    
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Bien b WHERE b.id = :id")
    Optional<Bien> findByIdForUpdate(@Param("id") Long id);
}
