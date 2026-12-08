package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.ChallengeOtp;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChallengeOtpRepository
        extends JpaRepository<ChallengeOtp, Long> {

    Optional<ChallengeOtp>
        findFirstByUtilisateur_IdAndActionAndUtiliseFalseOrderByIdDesc(
            Long utilisateurId,
            String action
        );

    Optional<ChallengeOtp>
        findFirstByUtilisateur_IdAndActionAndVersionContratIdOrderByIdDesc(
            Long utilisateurId,
            String action,
            Long versionContratId
        );

    List<ChallengeOtp>
        findByUtilisateur_IdAndActionAndVersionContratIdAndUtiliseFalse(
            Long utilisateurId,
            String action,
            Long versionContratId
        );
    
    //  Il garantit que les transactions utilisant ce mécanisme ne peuvent 
    // pas effectuer simultanément la vérification et la consommation du même OTP.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ChallengeOtp c WHERE c.id = :id")
    Optional<ChallengeOtp> findByIdForUpdate(
        @Param("id") Long id
    );
}