package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.Incident;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface IncidentRepository
        extends JpaRepository<Incident, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Incident i where i.id = :id")
    Optional<Incident> findByIdForUpdate(@Param("id") Long id);

    List<Incident> findByLocataireIdOrderByDateSignalementDesc(Long locataireId);

    List<Incident> findAllByOrderByDateSignalementDesc();
}
