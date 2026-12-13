package ma.ensaj.proptech.service;

import ma.ensaj.proptech.entity.ChallengeOtp;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.repository.jpa.ChallengeOtpRepository;
import ma.ensaj.proptech.repository.jpa.RoleRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.security.OtpHasher;
import ma.ensaj.proptech.security.OtpVerificationResult;
import ma.ensaj.proptech.service.OtpService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@ma.ensaj.proptech.testsupport.InfrastructureExterneTest
@SpringBootTest
@Tag("external")
@Transactional
class OtpVerificationTest {

    @Autowired
    private OtpService otpService;

    @Autowired
    private OtpHasher otpHasher;

    @Autowired
    private ChallengeOtpRepository otpRepository;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private RoleRepository roleRepository;

    private static final String VALID_CODE = "123456";

    private static final Long VERSION_ID = 1L;

    private Utilisateur createUser() {

        Utilisateur user = new Utilisateur();

        user.setEmail(
            UUID.randomUUID() + "@example.com"
        );

        user.setActif(true);

        user.setRole(
            roleRepository
                .findByNom("GESTIONNAIRE")
                .orElseThrow()
        );

        return utilisateurRepository.save(user);
    }

    private ChallengeOtp createChallenge(
            Utilisateur user) {

        LocalDateTime now =
            LocalDateTime.now(ZoneOffset.UTC);

        ChallengeOtp challenge =
            new ChallengeOtp();

        challenge.setUtilisateur(user);

        challenge.setAction(
            "ACTIVATION_CONTRAT"
        );

        challenge.setVersionContratId(VERSION_ID);

        challenge.setCreeLe(now);

        challenge.setExpiration(
            now.plusMinutes(5)
        );

        challenge.setTentatives(0);

        challenge.setUtilise(false);

        challenge.setHash("PENDING");

        challenge = otpRepository.saveAndFlush(
            challenge
        );

        challenge.setHash(
            otpHasher.hash(
                challenge.getId(),
                VALID_CODE
            )
        );

        return otpRepository.saveAndFlush(
            challenge
        );
    }

    // Test 1 : Code correct

    @Test
    void testValidOtp() {

        Utilisateur user = createUser();

        ChallengeOtp challenge =
            createChallenge(user);

        OtpVerificationResult result =
            otpService.verifyAndConsume(
                user.getId(),
                VERSION_ID,
                challenge.getId(),
                VALID_CODE
            );

        assertEquals(
            OtpVerificationResult.SUCCESS,
            result
        );

        assertTrue(challenge.isUtilise());
    }

    // Test 2 : Code incorrect

    @Test
    void testInvalidOtp() {

        Utilisateur user = createUser();

        ChallengeOtp challenge =
            createChallenge(user);

        OtpVerificationResult result =
            otpService.verifyAndConsume(
                user.getId(),
                VERSION_ID,
                challenge.getId(),
                "654321"
            );

        assertEquals(
            OtpVerificationResult.INVALID_CODE,
            result
        );

        assertEquals(
            1,
            challenge.getTentatives()
        );

        assertFalse(challenge.isUtilise());
    }

    // Test 3 : OTP expire

    @Test
    void testExpiredOtp() {

        Utilisateur user = createUser();

        ChallengeOtp challenge =
            createChallenge(user);

        challenge.setExpiration(
            LocalDateTime.now(ZoneOffset.UTC)
                .minusMinutes(1)
        );

        otpRepository.saveAndFlush(challenge);

        OtpVerificationResult result =
            otpService.verifyAndConsume(
                user.getId(),
                VERSION_ID,
                challenge.getId(),
                VALID_CODE
            );

        assertEquals(
            OtpVerificationResult.EXPIRED,
            result
        );
    }

    // Test 4 : Reutilisation interdite

    @Test
    void testAlreadyUsedOtp() {

        Utilisateur user = createUser();

        ChallengeOtp challenge =
            createChallenge(user);

        otpService.verifyAndConsume(
            user.getId(),
            VERSION_ID,
            challenge.getId(),
            VALID_CODE
        );

        OtpVerificationResult result =
            otpService.verifyAndConsume(
                user.getId(),
                VERSION_ID,
                challenge.getId(),
                VALID_CODE
            );

        assertEquals(
            OtpVerificationResult.ALREADY_USED,
            result
        );
    }

    // Test 5 : Nombre maximal de tentatives

    @Test
    void testMaxAttempts() {

        Utilisateur user = createUser();

        ChallengeOtp challenge =
            createChallenge(user);

        for (int i = 0; i < 5; i++) {

            otpService.verifyAndConsume(
                user.getId(),
                VERSION_ID,
                challenge.getId(),
                "654321"
            );
        }

        assertEquals(
            5,
            challenge.getTentatives()
        );

        OtpVerificationResult result =
            otpService.verifyAndConsume(
                user.getId(),
                VERSION_ID,
                challenge.getId(),
                VALID_CODE
            );

        assertEquals(
            OtpVerificationResult.MAX_ATTEMPTS_REACHED,
            result
        );

        assertFalse(challenge.isUtilise());
    }

    // Test 6 : Mauvaise version du contrat

    @Test
    void testInvalidContractVersion() {

        Utilisateur user = createUser();

        ChallengeOtp challenge =
            createChallenge(user);

        OtpVerificationResult result =
            otpService.verifyAndConsume(
                user.getId(),
                99L,
                challenge.getId(),
                VALID_CODE
            );

        assertEquals(
            OtpVerificationResult.INVALID_CONTEXT,
            result
        );

        assertFalse(challenge.isUtilise());
    }

    // Test 7 : Mauvais utilisateur

    @Test
    void testInvalidUser() {

        Utilisateur owner = createUser();

        Utilisateur other = createUser();

        ChallengeOtp challenge =
            createChallenge(owner);

        OtpVerificationResult result =
            otpService.verifyAndConsume(
                other.getId(),
                VERSION_ID,
                challenge.getId(),
                VALID_CODE
            );

        assertEquals(
            OtpVerificationResult.INVALID_CONTEXT,
            result
        );

        assertFalse(challenge.isUtilise());
    }
}
