package ma.ensaj.proptech.repository.jpa;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.entity.VersionContrat;

public interface VersionContratRepository extends JpaRepository<VersionContrat, Long> {

    List<VersionContrat> findByContrat_IdOrderByNumeroAsc(Long contratId);

    Optional<VersionContrat> findByContrat_IdAndStatut(Long contratId, StatutVersionContrat statut);

    Optional<VersionContrat> findTopByContrat_IdOrderByNumeroDesc(Long contratId);

    @Query("""
        SELECT v FROM VersionContrat v
        JOIN FETCH v.contrat c
        WHERE c.bien.id = :bienId
          AND c.statut IN :statutsBloquants
          AND v.statut = :statutVersion
        """)
    List<VersionContrat> findVersionsActivesPourBien(
        @Param("bienId") Long bienId,
        @Param("statutsBloquants") Collection<StatutContrat> statutsBloquants,
        @Param("statutVersion") StatutVersionContrat statutVersion
    );
}