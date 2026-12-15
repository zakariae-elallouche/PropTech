package ma.ensaj.proptech.service;

import ma.ensaj.proptech.dto.response.OtpResponse;
import ma.ensaj.proptech.entity.ChallengeOtp;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.OtpException;
import ma.ensaj.proptech.repository.jpa.ChallengeOtpRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.security.OtpHasher;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import ma.ensaj.proptech.security.OtpVerificationResult;
import org.springframework.transaction.annotation.Propagation;

@Service
@RequiredArgsConstructor
public class OtpService {

    @Value("${app.otp.max-attempts}")
    private int maxAttempts;

    private final ChallengeOtpRepository otpRepository;

    private final UtilisateurRepository utilisateurRepository;

    private final OtpHasher otpHasher;

    private final EmailService emailService;

    private final SecureRandom secureRandom =
            new SecureRandom();

    private static final String ACTION =
            "ACTIVATION_CONTRAT";

    @Value("${app.otp.expiration}")
    private long expirationSeconds;

    @Value("${app.otp.resend-delay}")
    private long resendDelay;

    @Transactional
    public OtpResponse generateOtp(
            Long utilisateurId,
            Long versionContratId) {

        // 1. Verifier la version du contrat

        if (versionContratId == null
                || versionContratId <= 0) {

            throw new OtpException(
                "Version du contrat invalide"
            );
        }

        // 2. Recuperer et verrouiller l'utilisateur

        Utilisateur utilisateur =
            utilisateurRepository
                .findByIdForUpdate(utilisateurId)
                .orElseThrow(() ->
                    new OtpException(
                        "Utilisateur introuvable"
                    )
                );

        // 3. Verifier le compte et le role

        if (!utilisateur.isActif()) {

            throw new OtpException(
                "Compte desactive"
            );
        }

        if (!"GESTIONNAIRE".equals(
                utilisateur.getRole().getNom())) {

            throw new OtpException(
                "Operation non autorisee"
            );
        }

        LocalDateTime now =
                LocalDateTime.now(ZoneOffset.UTC);

        // 4. Verifier le delai de renvoi

        Optional<ChallengeOtp> lastChallenge =
            otpRepository
                .findFirstByUtilisateur_IdAndActionAndVersionContratIdOrderByIdDesc(
                    utilisateurId,
                    ACTION,
                    versionContratId
                );

        if (lastChallenge.isPresent()) {

            LocalDateTime nextAllowed =
                lastChallenge.get()
                    .getCreeLe()
                    .plusSeconds(resendDelay);

            if (now.isBefore(nextAllowed)) {

                throw new OtpException(
                    "Veuillez attendre avant de demander un nouveau code"
                );
            }
        }

        // 5. Invalider les anciens challenges

        List<ChallengeOtp> oldChallenges =
            otpRepository
                .findByUtilisateur_IdAndActionAndVersionContratIdAndUtiliseFalse(
                    utilisateurId,
                    ACTION,
                    versionContratId
                );

        for (ChallengeOtp old : oldChallenges) {

            old.setUtilise(true);
        }

        otpRepository.saveAll(oldChallenges);

        // 6. Generer le code OTP

        String code = String.format(
            Locale.ROOT,
            "%06d",
            secureRandom.nextInt(1_000_000)
        );

        // 7. Creer le challenge

        ChallengeOtp challenge =
                new ChallengeOtp();

        challenge.setUtilisateur(utilisateur);

        challenge.setAction(ACTION);

        challenge.setVersionContratId(
            versionContratId
        );

        challenge.setCreeLe(now);

        challenge.setExpiration(
            now.plusSeconds(expirationSeconds)
        );

        challenge.setTentatives(0);

        challenge.setUtilise(false);

        // Valeur provisoire pour obtenir l'identifiant

        challenge.setHash("PENDING");

        challenge = otpRepository.saveAndFlush(
            challenge
        );

        // 8. Calculer l'empreinte HMAC

        challenge.setHash(
            otpHasher.hash(
                challenge.getId(),
                code
            )
        );

        otpRepository.save(challenge);

        // 9. Envoyer le mail apres le COMMIT

        String email = utilisateur.getEmail();

        TransactionSynchronizationManager
            .registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {

                        emailService.sendOtp(
                            email,
                            code
                        );
                    }
                }
            );

        // 10. Retourner le DTO

        return new OtpResponse(
            challenge.getId(),
            challenge.getExpiration(),
            resendDelay
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public OtpVerificationResult verifyAndConsume(
            Long utilisateurId,
            Long versionContratId,
            Long challengeId,
            String code) {

        // 1. Verrouiller l'utilisateur

        Utilisateur utilisateur =
            utilisateurRepository
                .findByIdForUpdate(utilisateurId)
                .orElse(null);

        if (utilisateur == null
                || !utilisateur.isActif()
                || !"GESTIONNAIRE".equals(
                    utilisateur.getRole().getNom())) {

            return OtpVerificationResult.INVALID_CONTEXT;
        }

        // 2. Recuperer et verrouiller le challenge

        ChallengeOtp challenge =
            otpRepository
                .findByIdForUpdate(challengeId)
                .orElse(null);

        if (challenge == null) {

            return OtpVerificationResult.INVALID_CONTEXT;
        }

        // 3. Verifier le contexte

        if (!challenge.getUtilisateur()
                .getId().equals(utilisateurId)

            || !ACTION.equals(challenge.getAction())

            || !java.util.Objects.equals(
                challenge.getVersionContratId(),
                versionContratId
            )) {

            return OtpVerificationResult.INVALID_CONTEXT;
        }

        // 4. Verifier la consommation

        if (challenge.isUtilise()) {

            return OtpVerificationResult.ALREADY_USED;
        }

        // 5. Verifier l'expiration

        LocalDateTime now =
            LocalDateTime.now(ZoneOffset.UTC);

        if (!challenge.getExpiration().isAfter(now)) {

            return OtpVerificationResult.EXPIRED;
        }

        // 6. Verifier le nombre de tentatives

        if (challenge.getTentatives() >= maxAttempts) {

            return OtpVerificationResult.MAX_ATTEMPTS_REACHED;
        }

        // 7. Verifier le code

        boolean valid =
            code != null
            && code.matches("[0-9]{6}")
            && otpHasher.matches(
                challenge.getId(),
                code,
                challenge.getHash()
            );

        if (!valid) {

            challenge.setTentatives(
                challenge.getTentatives() + 1
            );

            otpRepository.save(challenge);

            if (challenge.getTentatives() >= maxAttempts) {

                return OtpVerificationResult.MAX_ATTEMPTS_REACHED;
            }

            return OtpVerificationResult.INVALID_CODE;
        }

        // 8. Consommer le challenge

        challenge.setUtilise(true);

        otpRepository.save(challenge);

        return OtpVerificationResult.SUCCESS;
    }
}