package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.IdentiteExterne;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface IdentiteExterneRepository
        extends JpaRepository<IdentiteExterne, Long> {

    Optional<IdentiteExterne> findByIssuerAndSubject(
        String issuer,
        String subject
    );
}