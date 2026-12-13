package ma.ensaj.proptech.repository.jpa;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import ma.ensaj.proptech.entity.Echeance;

public interface EcheanceRepository extends JpaRepository<Echeance, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Echeance e WHERE e.id = :id")
    Optional<Echeance> findByIdForUpdate(@Param("id") Long id);

    List<Echeance> findByContrat_IdOrderByPeriodeAsc(Long contratId);

    Optional<Echeance> findByContrat_IdAndPeriode(Long contratId, String periode);

    boolean existsByContrat_IdAndPeriode(Long contratId, String periode);

    @Query("SELECT e.periode FROM Echeance e WHERE e.contrat.id = :contratId")
    Set<String> findPeriodesByContratId(@Param("contratId") Long contratId);

    @Query("""
        SELECT e FROM Echeance e
        WHERE (:contratId IS NULL OR e.contrat.id = :contratId)
          AND (:locataireId IS NULL OR e.contrat.locataire.id = :locataireId)
          AND (:proprietaireId IS NULL OR e.contrat.bien.proprietaire.id = :proprietaireId)
        """)
    Page<Echeance> findPourConsultation(
        @Param("contratId") Long contratId,
        @Param("locataireId") Long locataireId,
        @Param("proprietaireId") Long proprietaireId,
        Pageable pageable
    );
}