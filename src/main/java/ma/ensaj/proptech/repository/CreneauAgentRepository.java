package ma.ensaj.proptech.repository;

import ma.ensaj.proptech.entites.CreneauAgent;
import ma.ensaj.proptech.entites.Utilisateur;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface CreneauAgentRepository extends JpaRepository<CreneauAgent, Long> {
    Page<CreneauAgent> findByAgent_IdOrderByDebutAscIdAsc(Long agentId, Pageable pagination);

    boolean existsByAgent_IdAndDebutLessThanAndFinGreaterThan(
            Long agentId, LocalDateTime nouvelleFin, LocalDateTime nouveauDebut);

    // La ligne de l'agent existe même lorsqu'il n'a encore aucun créneau.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Utilisateur u where u.id = :id")
    Optional<Utilisateur> verrouillerAgent(@Param("id") Long id);
}
