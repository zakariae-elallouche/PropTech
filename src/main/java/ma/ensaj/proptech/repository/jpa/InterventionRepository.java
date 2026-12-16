package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.Intervention;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InterventionRepository
        extends JpaRepository<Intervention, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Intervention i where i.id = :id")
    Optional<Intervention> findByIdForUpdate(@Param("id") Long id);

    List<Intervention> findByPrestataireIdOrderByIdDesc(Long prestataireId);

    List<Intervention> findAllByOrderByIdDesc();

    List<Intervention> findByIncidentIdOrderByIdDesc(Long incidentId);

    boolean existsByIncidentIdAndPrestataireId(Long incidentId, Long prestataireId);

    long countByIncidentIdAndStatutNot(Long incidentId, String statut);
}
