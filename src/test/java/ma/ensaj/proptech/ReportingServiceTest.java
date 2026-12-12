package ma.ensaj.proptech;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.repository.jpa.ReportingRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.service.MaintenanceAcces;
import ma.ensaj.proptech.service.PaiementSoldeCalculator;
import ma.ensaj.proptech.service.ReportingCalculator;
import ma.ensaj.proptech.service.ReportingService;

/**
 * Isolation des donnees : un proprietaire ne voit que ses biens, le
 * gestionnaire a la vue consolidee, les autres roles sont refuses.
 */
class ReportingServiceTest {

    private UtilisateurRepository utilisateurs;
    private ReportingRepository repository;
    private ReportingService service;

    @BeforeEach
    void preparer() {
        utilisateurs = mock(UtilisateurRepository.class);
        repository = mock(ReportingRepository.class);

        service = new ReportingService(
            new MaintenanceAcces(utilisateurs),
            repository,
            new ReportingCalculator(new PaiementSoldeCalculator()));
    }

    private void compte(String email, long id, String role) {
        Utilisateur u = new Utilisateur();
        u.setId(id);
        u.setEmail(email);
        u.setActif(true);
        u.setRole(new Role(1L, role));
        when(utilisateurs.findByEmail(email)).thenReturn(Optional.of(u));
    }


    @Test
    void unProprietaireNeVoitQueSesPropresBiens() {
        compte("prop@test.ma", 7L, "PROPRIETAIRE");

        service.indicateurs("prop@test.ma", null, null);

        verify(repository).biens(eq(7L));
        verify(repository).biensOccupes(eq(7L), any(), any());
        verify(repository).interventions(eq(7L));
        verify(repository).echeances(eq(7L), any(), any());
        verify(repository).paiements(eq(7L), any(), any());
    }

    @Test
    void leGestionnaireAUneVueConsolidee() {
        compte("gest@test.ma", 3L, "GESTIONNAIRE");

        service.indicateurs("gest@test.ma", null, null);

        verify(repository).biens(isNull());
        verify(repository).interventions(isNull());
    }

    @Test
    void unLocataireEstRefuseEtAucuneDonneeNEstLue() {
        compte("loc@test.ma", 4L, "LOCATAIRE");

        assertThrows(AccessDeniedException.class,
            () -> service.indicateurs("loc@test.ma", null, null));

        verify(repository, never()).biens(any());
    }

    @Test
    void unePeriodeInverseeEstRefusee() {
        compte("gest@test.ma", 3L, "GESTIONNAIRE");

        assertThrows(IllegalArgumentException.class,
            () -> service.indicateurs("gest@test.ma",
                LocalDate.of(2026, 12, 31), LocalDate.of(2026, 1, 1)));
    }
}
