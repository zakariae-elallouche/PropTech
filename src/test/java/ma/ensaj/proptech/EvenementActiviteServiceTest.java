package ma.ensaj.proptech;

import ma.ensaj.proptech.document.EvenementActivite;
import ma.ensaj.proptech.repository.mongo.EvenementActiviteRepository;
import ma.ensaj.proptech.service.EvenementActiviteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EvenementActiviteServiceTest {

    private EvenementActiviteRepository repository;
    private EvenementActiviteService service;

    @BeforeEach
    void setUp() {
        repository = mock(EvenementActiviteRepository.class);
        service = new EvenementActiviteService(repository);
    }

    @Test
    void projetteNouvelEvenementEtIgnoreDoublon() {
        LocalDateTime date = LocalDateTime.of(2026, 12, 13, 14, 0);
        when(repository.findByEventId("ev-10")).thenReturn(Optional.empty());

        service.projeterDepuisOutbox(
                "ev-10",
                "VISITE.CONFIRMEE",
                "VISITE",
                99L,
                date,
                Map.of("schemaVersion", 1, "annonceId", 5, "nouveauStatut", "CONFIRMEE"));

        ArgumentCaptor<EvenementActivite> captor = ArgumentCaptor.forClass(EvenementActivite.class);
        verify(repository).save(captor.capture());
        EvenementActivite saved = captor.getValue();
        assertEquals("ev-10", saved.getId());
        assertEquals("ev-10", saved.getEventId());
        assertEquals("VISITE.CONFIRMEE", saved.getType());
        assertEquals("VISITE", saved.getTypeAgregat());
        assertEquals(99L, saved.getAggregateId());
        assertEquals(1, saved.getVersion());

        when(repository.findByEventId("ev-10")).thenReturn(Optional.of(saved));
        service.projeterDepuisOutbox(
                "ev-10",
                "VISITE.CONFIRMEE",
                "VISITE",
                99L,
                date,
                Map.of("schemaVersion", 1, "annonceId", 5, "nouveauStatut", "CONFIRMEE"));

        verify(repository).save(any());
    }

    @Test
    void rejetteEvenementInvalide() {
        assertThrows(IllegalArgumentException.class, () ->
                service.projeterDepuisOutbox(null, "VISITE.DEMANDEE", "VISITE", 1L, null, Map.of()));
        verify(repository, never()).save(any());
    }
}
