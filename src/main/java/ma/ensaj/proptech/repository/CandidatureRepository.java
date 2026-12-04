package ma.ensaj.proptech.repository;

import ma.ensaj.proptech.entites.Candidature;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CandidatureRepository extends JpaRepository<Candidature, Long> {
}
