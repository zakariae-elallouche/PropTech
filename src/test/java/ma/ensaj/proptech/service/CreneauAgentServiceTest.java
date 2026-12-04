package ma.ensaj.proptech.service;

import ma.ensaj.proptech.dto.CreneauAgentFormulaire;
import ma.ensaj.proptech.entites.CreneauAgent;
import ma.ensaj.proptech.entites.Role;
import ma.ensaj.proptech.entites.Utilisateur;
import ma.ensaj.proptech.repository.CreneauAgentRepository;
import ma.ensaj.proptech.repository.UtilisateurRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CreneauAgentServiceTest {
    private final CreneauAgentRepository creneaux = mock(CreneauAgentRepository.class);
    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final CreneauAgentService service = new CreneauAgentService(creneaux, utilisateurs);
    private final LocalDateTime dixHeures = LocalDateTime.of(2027, 1, 5, 10, 0);
    private final Utilisateur agent = new Utilisateur();

    @BeforeEach
    void ouvrirCompteAgent() {
        agent.setId(7L);
        agent.setActif(true);
        Role role = new Role();
        role.setNom("AGENT");
        agent.setRole(role);
        when(creneaux.verrouillerAgent(7L)).thenReturn(Optional.of(agent));
        when(utilisateurs.findById(7L)).thenReturn(Optional.of(agent));
    }

    private CreneauAgentFormulaire periode(Integer debutMinutes, Integer finMinutes) {
        var formulaire = new CreneauAgentFormulaire();
        formulaire.setDebut(debutMinutes == null ? null : dixHeures.plusMinutes(debutMinutes));
        formulaire.setFin(finMinutes == null ? null : dixHeures.plusMinutes(finMinutes));
        return formulaire;
    }

    @ParameterizedTest
    @CsvSource({"0,60", "-60,0", "60,120"})
    void creeUnCreneauLibreOuAdjacent(int debut, int fin) {
        var saisie = periode(debut, fin);
        when(creneaux.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var resultat = service.creer(7L, saisie);
        assertSame(agent, resultat.getAgent());
        assertEquals(saisie.getDebut(), resultat.getDebut());
        assertEquals(saisie.getFin(), resultat.getFin());
        var ordre = inOrder(creneaux);
        ordre.verify(creneaux).verrouillerAgent(7L);
        ordre.verify(creneaux).existsByAgent_IdAndDebutLessThanAndFinGreaterThan(7L, saisie.getFin(), saisie.getDebut());
        ordre.verify(creneaux).save(resultat);
    }

    @ParameterizedTest
    @CsvSource({",60", "0,", "60,0", "0,0"})
    void refuseLaPeriodeInvalide(Integer debut, Integer fin) {
        assertThrows(IllegalArgumentException.class, () -> service.creer(7L, periode(debut, fin)));
        verify(creneaux, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource({"-30,30", "30,90", "10,50", "-5,65", "0,60", "-60,0", "60,120"})
    void compareAuCreneauExistantDeDixAOnzeHeures(int debut, int fin) {
        var saisie = periode(debut, fin);
        // Ce substitut applique les deux comparaisons de la requête Spring Data.
        when(creneaux.existsByAgent_IdAndDebutLessThanAndFinGreaterThan(eq(7L), any(), any()))
                .thenAnswer(invocation -> dixHeures.isBefore(invocation.getArgument(1))
                        && dixHeures.plusHours(1).isAfter(invocation.getArgument(2)));
        if (fin == 0 || debut == 60) {
            service.creer(7L, saisie);
            verify(creneaux).save(any());
        } else {
            assertThrows(IllegalStateException.class, () -> service.creer(7L, saisie));
            verify(creneaux, never()).save(any());
        }
    }

    @Test
    void deuxAgentsPeuventUtiliserLaMemePeriode() {
        var autre = new Utilisateur();
        autre.setId(8L);
        autre.setActif(true);
        autre.setRole(agent.getRole());
        when(creneaux.verrouillerAgent(8L)).thenReturn(Optional.of(autre));
        var saisie = periode(0, 60);
        when(creneaux.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertSame(agent, service.creer(7L, saisie).getAgent());
        when(creneaux.existsByAgent_IdAndDebutLessThanAndFinGreaterThan(7L, saisie.getFin(), saisie.getDebut()))
                .thenReturn(true);
        assertSame(autre, service.creer(8L, saisie).getAgent());
        verify(creneaux).existsByAgent_IdAndDebutLessThanAndFinGreaterThan(8L, saisie.getFin(), saisie.getDebut());
    }

    @ParameterizedTest
    @CsvSource({"false,AGENT", "true,CANDIDAT", "true,"})
    void refuseLeCompteNonAutorise(boolean actif, String role) {
        agent.setActif(actif);
        if (role == null) {
            agent.setRole(null);
        } else {
            agent.getRole().setNom(role);
        }
        assertThrows(SecurityException.class, () -> service.creer(7L, periode(0, 60)));
        assertThrows(SecurityException.class, () -> service.consulter(7L, 0, 10));
        verify(creneaux, never()).save(any());
        verify(creneaux, never()).findByAgent_IdOrderByDebutAscIdAsc(any(), any());
    }

    @Test
    void refuseIdentiteAbsenteOuInconnue() {
        for (Long id : new Long[]{null, 99L}) {
            assertThrows(SecurityException.class, () -> service.creer(id, periode(0, 60)));
            assertThrows(SecurityException.class, () -> service.consulter(id, 0, 10));
        }
        verify(creneaux, never()).save(any());
    }

    @Test
    void consulteLaPageDeLAgent() {
        var page = new PageImpl<CreneauAgent>(List.of());
        when(creneaux.findByAgent_IdOrderByDebutAscIdAsc(7L, PageRequest.of(1, 10))).thenReturn(page);
        assertSame(page, service.consulter(7L, 1, 10));
        verify(creneaux, never()).verrouillerAgent(any());
    }
}
