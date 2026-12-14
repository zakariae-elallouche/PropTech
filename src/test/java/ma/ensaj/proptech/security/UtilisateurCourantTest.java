package ma.ensaj.proptech.security;

import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.repository.jpa.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import java.net.URL;
import java.util.*;
import static ma.ensaj.proptech.testsupport.MetierFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UtilisateurCourantTest {
    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final IdentiteExterneRepository identites = mock(IdentiteExterneRepository.class);
    private final UtilisateurCourant courant = new UtilisateurCourant(utilisateurs, identites);
    @AfterEach void nettoyer() { SecurityContextHolder.clearContext(); }
    private void connecter(Object principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, "N/A", List.of()));
    }
    @Test void refuseSansAuthentification() {
        assertThrows(AccessDeniedException.class, courant::exigerAgent); verifyNoInteractions(utilisateurs, identites);
    }
    @Test void relitLeCompteOracleAuLieuDuRoleDuJeton() {
        connecter("AGENT7@EXAMPLE.COM"); var agent = utilisateur(7L, "AGENT");
        when(utilisateurs.findByEmail("agent7@example.com")).thenReturn(Optional.of(agent));
        assertSame(agent, courant.exigerAgent());
        agent.getRole().setNom("CANDIDAT"); assertThrows(AccessDeniedException.class, courant::exigerAgent);
    }
    @ParameterizedTest @CsvSource({"false,AGENT", "true,CANDIDAT", "true,"})
    void refuseCompteInactifOuMauvaisRole(boolean actif, String role) {
        connecter("agent7@example.com"); var agent = utilisateur(7L, "AGENT"); agent.setActif(actif);
        if (role == null) agent.setRole(null); else agent.getRole().setNom(role);
        when(utilisateurs.findByEmail("agent7@example.com")).thenReturn(Optional.of(agent));
        assertThrows(AccessDeniedException.class, courant::exigerAgent);
    }
    @Test void refuseCompteInconnu() {
        connecter("inconnu@example.com"); assertThrows(AccessDeniedException.class, courant::exigerAgent);
    }
    @Test void oidcEstResoluParIssuerSubjectJamaisParEmail() throws Exception {
        var oidc = mock(OidcUser.class); when(oidc.getIssuer()).thenReturn(new URL("https://issuer.example.com"));
        when(oidc.getSubject()).thenReturn("subject-7"); connecter(oidc);
        var identite = new IdentiteExterne(); var agent = utilisateur(7L, "AGENT"); identite.setUtilisateur(agent);
        when(identites.findByIssuerAndSubject("https://issuer.example.com", "subject-7")).thenReturn(Optional.of(identite));
        assertSame(agent, courant.exigerAgent()); verifyNoInteractions(utilisateurs);
    }
}
