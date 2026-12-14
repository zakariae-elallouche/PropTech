package ma.ensaj.proptech.security;

import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.dto.response.LoginResponse;
import ma.ensaj.proptech.service.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@ma.ensaj.proptech.testsupport.InfrastructureExterneTest
@SpringBootTest
@Tag("external")
@Transactional
class JwtAuthenticationTest {

    @Autowired
    private UtilisateurService utilisateurService;

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Test
    void testLoginAndJwt() {

        String email = UUID.randomUUID() + "@example.com";
        String password = "TestPassword123!";

        utilisateurService.register(
            new RegisterRequest(email, password)
        );

        LoginResponse response = authService.login(
            new LoginRequest(email, password)
        );

        assertNotNull(response.accessToken());
        assertEquals("Bearer", response.tokenType());

        Jwt jwt = jwtDecoder.decode(
            response.accessToken()
        );

        assertEquals(email, jwt.getSubject());

        assertTrue(
            jwt.getClaimAsStringList("roles")
                .contains("ROLE_CANDIDAT")
        );

        assertNotNull(jwt.getExpiresAt());

        System.out.println("JWT generation OK");
        System.out.println("JWT validation OK");
    }
}
