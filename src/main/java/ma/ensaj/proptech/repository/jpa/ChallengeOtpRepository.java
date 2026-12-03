package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.ChallengeOtp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ChallengeOtpRepository
        extends JpaRepository<ChallengeOtp, Long> {

    Optional<ChallengeOtp>
        findFirstByUtilisateur_IdAndActionAndUtiliseFalseOrderByIdDesc(
            Long utilisateurId,
            String action
        );
}