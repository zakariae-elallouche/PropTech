package ma.ensaj.proptech;

import com.mongodb.MongoTimeoutException;
import com.mongodb.ServerAddress;
import ma.ensaj.proptech.document.RapportTechnique;
import ma.ensaj.proptech.dto.outbox.RapportTechniquePayload;
import ma.ensaj.proptech.repository.mongo.RapportTechniqueRepository;
import ma.ensaj.proptech.service.RapportTechniqueService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RapportTechniqueServiceTest {

    private RapportTechniqueRepository repository;
    private RapportTechniqueService service;

    @BeforeEach
    void setUp() {
        repository = mock(RapportTechniqueRepository.class);
        service = new RapportTechniqueService(repository);
    }

    @Test
    void projetteUnRapportAvecIdentifiantStable() {
        RapportTechniquePayload payload = new RapportTechniquePayload(
                1, 12L, 1, "PLOMBERIE", "Fuite colmatee",
                List.of("Couper eau", "Tester joint"),
                List.of("JOINT-20"), Map.of("pressionBars", 3), 20L,
                LocalDateTime.of(2026, 6, 2, 14, 0));

        when(repository.findByInterventionIdAndVersion(12L, 1)).thenReturn(Optional.empty());
        when(repository.findTopByInterventionIdOrderByVersionDesc(12L)).thenReturn(Optional.empty());

        service.projeterDepuisPayload("ev-1", payload);

        ArgumentCaptor<RapportTechnique> captor = ArgumentCaptor.forClass(RapportTechnique.class);
        verify(repository).save(captor.capture());
        RapportTechnique saved = captor.getValue();
        assertEquals("int-12-v1", saved.getId());
        assertEquals(12L, saved.getInterventionId());
        assertEquals(1, saved.getVersion());
        assertEquals("Fuite colmatee", saved.getObservations());
        assertEquals("ev-1", saved.getEventId());
    }

    @Test
    void projectionDoublonEstIdempotente() {
        RapportTechnique existant = new RapportTechnique();
        existant.setId("int-12-v1");
        existant.setInterventionId(12L);
        existant.setVersion(1);
        existant.setEventId("ev-1");

        when(repository.findByInterventionIdAndVersion(12L, 1))
                .thenReturn(Optional.of(existant));

        RapportTechniquePayload payload = new RapportTechniquePayload(
                1, 12L, 1, "PLOMBERIE", "Fuite colmatee",
                List.of(), List.of(), Map.of(), 20L, LocalDateTime.now());

        service.projeterDepuisPayload("ev-1", payload);

        verify(repository, never()).save(any());
    }

    @Test
    void ancienneVersionNEcrasePasUneVersionPlusRecente() {
        RapportTechnique v2 = new RapportTechnique();
        v2.setId("int-12-v2");
        v2.setInterventionId(12L);
        v2.setVersion(2);

        when(repository.findByInterventionIdAndVersion(12L, 1)).thenReturn(Optional.empty());
        when(repository.findTopByInterventionIdOrderByVersionDesc(12L)).thenReturn(Optional.of(v2));

        RapportTechniquePayload payloadV1 = new RapportTechniquePayload(
                1, 12L, 1, "PLOMBERIE", "Ancien",
                List.of(), List.of(), Map.of(), 20L, LocalDateTime.now());

        service.projeterDepuisPayload("ev-old", payloadV1);

        verify(repository, never()).save(any());
    }

    @Test
    void lectureMongoIndisponibleRetourneVideSansCrash() {
        when(repository.findTopByInterventionIdOrderByVersionDesc(12L))
                .thenThrow(new MongoTimeoutException("Mongo down"));

        Optional<RapportTechnique> res = service.dernierRapport(12L);

        assertTrue(res.isEmpty());
    }
}
