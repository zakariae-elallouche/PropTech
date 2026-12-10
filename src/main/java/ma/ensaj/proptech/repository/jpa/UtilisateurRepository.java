package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UtilisateurRepository
        extends JpaRepository<Utilisateur, Long> {

    Optional<Utilisateur> findByEmail(String email);

    // usage et cout Diff
    boolean existsByEmail(String email);

    java.util.List<Utilisateur> findByRole_NomAndActifTrueOrderByEmailAsc(String role);

    long countByRole_Nom(String role);
    
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM Utilisateur u WHERE u.id = :id")
    Optional<Utilisateur> findByIdForUpdate(
        @Param("id") Long id
    );
}



