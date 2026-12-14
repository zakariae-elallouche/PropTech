package ma.ensaj.proptech.service;

import ma.ensaj.proptech.dto.response.OtpResponse;
import ma.ensaj.proptech.entity.ChallengeOtp;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.OtpException;
import ma.ensaj.proptech.repository.jpa.ChallengeOtpRepository;
import ma.ensaj.proptech.repository.jpa.RoleRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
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
class OtpGenerationTest {

    @Autowired
    private OtpService otpService;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private ChallengeOtpRepository otpRepository;

    private Utilisateur createUser(String roleName) {

        Role role = roleRepository
            .findByNom(roleName)
            .orElseThrow();

        Utilisateur utilisateur =
                new Utilisateur();

        utilisateur.setEmail(
            UUID.randomUUID() + "@example.com"
        );

        utilisateur.setActif(true);

        utilisateur.setRole(role);

        return utilisateurRepository.save(
            utilisateur
        );
    }

    @Test
    void testGenerateOtp() {

        Utilisateur user =
            createUser("GESTIONNAIRE");

        OtpResponse response =
            otpService.generateOtp(
                user.getId(),
                1L
            );

        assertNotNull(response.challengeId());

        ChallengeOtp challenge =
            otpRepository
                .findById(response.challengeId())
                .orElseThrow();

        assertEquals(
            "ACTIVATION_CONTRAT",
            challenge.getAction()
        );

        assertEquals(
            1L,
            challenge.getVersionContratId()
        );

        assertEquals(
            user.getId(),
            challenge.getUtilisateur().getId()
        );

        assertFalse(challenge.isUtilise());

        assertEquals(0, challenge.getTentatives());

        assertNotNull(challenge.getHash());

        assertNotEquals(
            "PENDING",
            challenge.getHash()
        );

        assertTrue(
            challenge.getExpiration().isAfter(
                LocalDateTime.now(ZoneOffset.UTC)
            )
        );
    }

    @Test
    void testResendTooEarly() {

        Utilisateur user =
            createUser("GESTIONNAIRE");

        otpService.generateOtp(
            user.getId(),
            1L
        );

        assertThrows(
            OtpException.class,
            () -> otpService.generateOtp(
                user.getId(),
                1L
            )
        );
    }

    @Test
    void testUnauthorizedRole() {

        Utilisateur user =
            createUser("CANDIDAT");

        assertThrows(
            OtpException.class,
            () -> otpService.generateOtp(
                user.getId(),
                1L
            )
        );
    }

    @Test
    void testInvalidateOldChallenge() {

        Utilisateur user =
            createUser("GESTIONNAIRE");

        OtpResponse first =
            otpService.generateOtp(
                user.getId(),
                1L
            );

        ChallengeOtp old =
            otpRepository
                .findById(first.challengeId())
                .orElseThrow();

        // Simuler un delai de plus de 60 secondes

        old.setCreeLe(
            LocalDateTime.now(ZoneOffset.UTC)
                .minusSeconds(61)
        );

        otpRepository.saveAndFlush(old);

        OtpResponse second =
            otpService.generateOtp(
                user.getId(),
                1L
            );

        assertNotEquals(
            first.challengeId(),
            second.challengeId()
        );

        assertTrue(old.isUtilise());
    }
}
