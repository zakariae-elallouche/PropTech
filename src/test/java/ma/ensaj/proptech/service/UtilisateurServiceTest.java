package ma.ensaj.proptech.service;

import ma.ensaj.proptech.service.UtilisateurService;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.dto.request.RegisterRequest;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.EmailAlreadyExistsException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@ma.ensaj.proptech.testsupport.InfrastructureExterneTest
@SpringBootTest
@Tag("external")
@Transactional
class UtilisateurServiceTest {

    @Autowired
    private UtilisateurService utilisateurService;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;


    @Test
    void testRegister() {

        String email = UUID.randomUUID() + "@example.com";
        String password = "TestPassword123!";

        RegisterRequest request =
            new RegisterRequest(email, password);

        UtilisateurResponse response =
            utilisateurService.register(request);

        assertNotNull(response.id());
        assertEquals(email, response.email());
        assertEquals("CANDIDAT", response.role());
        assertTrue(response.actif());

        Utilisateur utilisateur = utilisateurRepository
                .findByEmail(email)
                .orElseThrow();

        assertNotEquals(
            password,
            utilisateur.getPasswordHash()
        );

        assertTrue(
            passwordEncoder.matches(
                password,
                utilisateur.getPasswordHash()
            )
        );

        System.out.println("Inscription OK");
    }


    @Test
    void testDuplicateEmail() {

        String email = UUID.randomUUID() + "@example.com";

        RegisterRequest request =
            new RegisterRequest(email, "TestPassword123!");

        utilisateurService.register(request);

        assertThrows(
            EmailAlreadyExistsException.class,
            () -> utilisateurService.register(request)
        );

        System.out.println("Email unique OK");
    }
}
