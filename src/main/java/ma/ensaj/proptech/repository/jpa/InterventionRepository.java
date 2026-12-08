package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.Intervention;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InterventionRepository
        extends JpaRepository<Intervention, Long> {

    List<Intervention> findByPrestataireIdOrderByIdDesc(Long prestataireId);

    List<Intervention> findAllByOrderByIdDesc();

    List<Intervention> findByIncidentIdOrderByIdDesc(Long incidentId);

    boolean existsByIncidentIdAndPrestataireId(Long incidentId, Long prestataireId);

    long countByIncidentIdAndStatutNot(Long incidentId, String statut);
}