package ma.ensaj.proptech.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.security.access.AccessDeniedException;

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.Utilisateur;

import ma.ensaj.proptech.service.*;

import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BienAccessServiceTest {

    @Mock
    private UtilisateurCourant utilisateurCourant;

    @Mock
    private AffectationAgentBienRepository
        affectationAgentBienRepository;

    @InjectMocks
    private BienAccessService bienAccessService;

    private Bien bien;
    private Utilisateur proprietaire;

    @BeforeEach
    void setUp() {

        proprietaire = createUser(3L, "PROPRIETAIRE");

        bien = new Bien();
        bien.setId(1L);
        bien.setProprietaire(proprietaire);
        bien.setActif(true);
    }

    private Utilisateur createUser(Long id, String roleName) {

        Role role = new Role();
        role.setNom(roleName);

        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setId(id);
        utilisateur.setRole(role);
        utilisateur.setActif(true);

        return utilisateur;
    }

    @Test
    void shouldRejectInactiveGestionnaire() {
        var gestionnaire = createUser(5L, "GESTIONNAIRE");
        gestionnaire.setActif(false);
        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        assertThrows(AccessDeniedException.class, () -> bienAccessService.verifierGestionnaire());
    }

    @Test
    void shouldAllowHistoricalConsultationOfArchivedBienForOwner() {
        bien.setActif(false);
        when(utilisateurCourant.get()).thenReturn(proprietaire);
        assertDoesNotThrow(() -> bienAccessService.verifierConsultation(bien));
    }

    @Test
    void shouldAllowGestionnaire() {

        when(utilisateurCourant.get())
            .thenReturn(createUser(5L, "GESTIONNAIRE"));

        assertDoesNotThrow(
            () -> bienAccessService.verifierGestionnaire()
        );
    }

    @Test
    void shouldRejectNonGestionnaire() {

        when(utilisateurCourant.get())
            .thenReturn(proprietaire);

        assertThrows(
            AccessDeniedException.class,
            () -> bienAccessService.verifierGestionnaire()
        );
    }

    @Test
    void shouldAllowOwner() {

        when(utilisateurCourant.get())
            .thenReturn(proprietaire);

        assertDoesNotThrow(
            () -> bienAccessService.verifierConsultation(bien)
        );
    }

    @Test
    void shouldRejectOtherOwner() {

        when(utilisateurCourant.get())
            .thenReturn(createUser(8L, "PROPRIETAIRE"));

        assertThrows(
            AccessDeniedException.class,
            () -> bienAccessService.verifierConsultation(bien)
        );
    }

    @Test
    void shouldAllowAssignedAgent() {

        when(utilisateurCourant.get())
            .thenReturn(createUser(4L, "AGENT"));

        when(affectationAgentBienRepository
            .existsByBien_IdAndAgent_IdAndActifTrue(1L, 4L))
            .thenReturn(true);

        assertDoesNotThrow(
            () -> bienAccessService.verifierConsultation(bien)
        );
    }

    @Test
    void shouldRejectUnassignedAgent() {

        when(utilisateurCourant.get())
            .thenReturn(createUser(4L, "AGENT"));

        when(affectationAgentBienRepository
            .existsByBien_IdAndAgent_IdAndActifTrue(1L, 4L))
            .thenReturn(false);

        assertThrows(
            AccessDeniedException.class,
            () -> bienAccessService.verifierConsultation(bien)
        );
    }

    @Test
    void shouldRejectCandidat() {

        when(utilisateurCourant.get())
            .thenReturn(createUser(7L, "CANDIDAT"));

        assertThrows(
            AccessDeniedException.class,
            () -> bienAccessService.verifierConsultation(bien)
        );
    }
}
