package ma.ensaj.proptech.service;

import jakarta.validation.*;
import ma.ensaj.proptech.dto.request.CreneauAgentFormulaire;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.exception.ConflitMetierException;
import ma.ensaj.proptech.mapper.CreneauAgentMapper;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import java.time.LocalDateTime;
import java.util.*;
import static ma.ensaj.proptech.testsupport.MetierFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CreneauAgentServiceTest {
    private final CreneauAgentRepository creneaux = mock(CreneauAgentRepository.class);
    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final UtilisateurCourant courant = mock(UtilisateurCourant.class);
    private final ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
    private final CreneauAgentService service = new CreneauAgentService(creneaux, utilisateurs, courant,
            new CreneauAgentMapper(), factory.getValidator());
    private final Utilisateur agent = utilisateur(7L, "AGENT");
    private final LocalDateTime dixHeures = LocalDateTime.of(2027, 1, 5, 10, 0);
    @BeforeEach void initialiser() {
        when(courant.exigerAgent()).thenReturn(agent);
        when(utilisateurs.findByIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(creneaux.save(any())).thenAnswer(i -> { CreneauAgent c = i.getArgument(0); c.setId(1L); return c; });
    }
    @AfterEach void fermer() { factory.close(); }
    private CreneauAgentFormulaire periode(Integer debut, Integer fin) {
        var f = new CreneauAgentFormulaire(); f.setDebut(debut == null ? null : dixHeures.plusMinutes(debut));
        f.setFin(fin == null ? null : dixHeures.plusMinutes(fin)); return f;
    }
    @ParameterizedTest @CsvSource({"-30,30", "30,90", "10,50", "-5,65", "0,60", "-60,0", "60,120"})
    void compareAuCreneauExistantDeDixAOnzeHeures(int debut, int fin) {
        var f = periode(debut, fin);
        when(creneaux.existsByAgent_IdAndDebutLessThanAndFinGreaterThan(eq(7L), any(), any()))
                .thenAnswer(i -> dixHeures.isBefore(i.getArgument(1)) && dixHeures.plusHours(1).isAfter(i.getArgument(2)));
        if (fin == 0 || debut == 60) {
            assertEquals(f.getDebut(), service.creer(f).debut());
            var ordre = inOrder(utilisateurs, creneaux);
            ordre.verify(utilisateurs).findByIdForUpdate(7L);
            ordre.verify(creneaux).existsByAgent_IdAndDebutLessThanAndFinGreaterThan(7L, f.getFin(), f.getDebut());
            ordre.verify(creneaux).save(any());
        } else {
            assertThrows(ConflitMetierException.class, () -> service.creer(f));
            verify(creneaux, never()).save(any());
        }
    }
    @ParameterizedTest @CsvSource({",60", "0,", "60,0", "0,0"})
    void refusePeriodeInvalide(Integer debut, Integer fin) {
        assertThrows(ConstraintViolationException.class, () -> service.creer(periode(debut, fin)));
        verify(creneaux, never()).save(any());
    }
    @Test void refuseIdentiteAbsenteOuInconnue() {
        when(courant.exigerAgent()).thenThrow(new AccessDeniedException("absent"));
        assertThrows(AccessDeniedException.class, () -> service.creer(periode(0, 60)));
        assertThrows(AccessDeniedException.class, () -> service.consulter(0, 10));
        verifyNoInteractions(creneaux, utilisateurs);
    }
    @Test void reverifieLeCompteApresVerrouillage() {
        doThrow(new AccessDeniedException("désactivé")).when(courant).verifierAgent(agent);
        assertThrows(AccessDeniedException.class, () -> service.creer(periode(0, 60)));
        verifyNoInteractions(creneaux);
    }
    @Test void refuseAgentDisparuEtFormulaireNull() {
        assertThrows(IllegalArgumentException.class, () -> service.creer(null));
        when(utilisateurs.findByIdForUpdate(7L)).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class, () -> service.creer(periode(0, 60)));
    }
    @Test void consulteUniquementLaPageDeLAgent() {
        when(creneaux.findByAgent_IdOrderByDebutAscIdAsc(eq(7L), any())).thenReturn(Page.empty());
        assertTrue(service.consulter(1, 10).isEmpty());
        verify(creneaux).findByAgent_IdOrderByDebutAscIdAsc(7L, PageRequest.of(1, 10));
        verifyNoInteractions(utilisateurs);
        assertThrows(IllegalArgumentException.class, () -> service.consulter(0, 0));
    }
    @Test void deuxAgentsPeuventUtiliserLaMemePeriode() {
        service.creer(periode(0, 60));
        var autre = utilisateur(8L, "AGENT"); when(courant.exigerAgent()).thenReturn(autre);
        when(utilisateurs.findByIdForUpdate(8L)).thenReturn(Optional.of(autre));
        service.creer(periode(0, 60));
        verify(creneaux).existsByAgent_IdAndDebutLessThanAndFinGreaterThan(8L, dixHeures.plusHours(1), dixHeures);
    }

    @Test void refusePeriodeInvalideAvantLecture() {
        assertThrows(IllegalArgumentException.class, () -> service.consulterPeriode(null, dixHeures));
        assertThrows(IllegalArgumentException.class, () -> service.consulterPeriode(dixHeures, dixHeures));
        verifyNoInteractions(creneaux);
    }

    @Test void periodeExigeUnAgentAutorise() {
        when(courant.exigerAgent()).thenThrow(new AccessDeniedException("Compte non autorisé"));
        assertThrows(AccessDeniedException.class,
                () -> service.consulterPeriode(dixHeures, dixHeures.plusDays(7)));
        verifyNoInteractions(creneaux);
    }
}
