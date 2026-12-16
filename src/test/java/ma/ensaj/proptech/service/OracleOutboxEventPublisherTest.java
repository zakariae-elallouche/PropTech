package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.job.OutboxSyncWorker;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class OracleOutboxEventPublisherTest {

    private OutboxEventRepository outboxEventRepository;
    private ObjectMapper objectMapper;
    private OracleOutboxEventPublisher publisher;

    @BeforeEach
    void setUp() {
        outboxEventRepository = mock(OutboxEventRepository.class);
        objectMapper = JsonMapper.builder().build();
        publisher = new OracleOutboxEventPublisher(outboxEventRepository, objectMapper);
    }

    @Test
    void publierEnregistreUnEvenementPendingAvecUuidEtPayloadJsonVersionne() {
        when(outboxEventRepository.save(any(OutboxEvent.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        publisher.publier(
            "CONTRAT_ACTIVE",
            OutboxEvent.AGREGAT_CONTRAT,
            42L,
            Map.of(
                "contratId", 42L,
                "reference", "CTR-2026-042",
                "statut", "ACTIF",
                "versionNumero", 1
            )
        );

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(captor.capture());

        OutboxEvent saved = captor.getValue();
        assertNotNull(UUID.fromString(saved.getId()));
        assertEquals("CONTRAT_ACTIVE", saved.getTypeEvenement());
        assertEquals(OutboxEvent.AGREGAT_CONTRAT, saved.getTypeAgregat());
        assertEquals(42L, saved.getAgregatId());
        assertEquals(StatutOutbox.PENDING, saved.getStatut());
        assertEquals(0, saved.getTentatives());
        assertNotNull(saved.getCreeLe());
        assertEquals(saved.getCreeLe(), saved.getProchaineReprise());

        Map<String, Object> parsed = objectMapper.readValue(
            saved.getPayload(),
            new TypeReference<Map<String, Object>>() {}
        );
        assertEquals(1, parsed.get("schemaVersion"));
        assertEquals("CTR-2026-042", parsed.get("reference"));
        assertEquals("ACTIF", parsed.get("statut"));
    }

    @Test
    void workerProjetteLesEvenementsContratEtPaiementVersActiviteMongo() {
        RapportTechniqueService rapportTechniqueService = mock(RapportTechniqueService.class);
        EvenementActiviteService evenementActiviteService = mock(EvenementActiviteService.class);
        OutboxProcessorService processorService = new OutboxProcessorService(outboxEventRepository);
        OutboxSyncWorker worker = new OutboxSyncWorker(
            processorService,
            rapportTechniqueService,
            evenementActiviteService,
            objectMapper
        );

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        when(outboxEventRepository.save(captor.capture())).thenAnswer(inv -> inv.getArgument(0));

        publisher.publier(
            "PAIEMENT_CONFIRME",
            OutboxEvent.AGREGAT_PAIEMENT,
            99L,
            Map.of(
                "paiementId", 99L,
                "echeanceId", 15L,
                "montant", "4800.00",
                "statut", "CONFIRME"
            )
        );

        OutboxEvent event = captor.getValue();
        event.setProchaineReprise(event.getCreeLe().minusSeconds(1));

        when(outboxEventRepository.trouverCandidatsAReserverPourTypes(anyCollection(), any(), any()))
            .thenReturn(List.of(event));
        when(outboxEventRepository.reserverAvecBail(eq(event.getId()), any(), any(), any()))
            .thenAnswer(inv -> {
                event.setStatut(StatutOutbox.PROCESSING);
                event.setJetonBail(inv.getArgument(1));
                event.setBailJusqua(inv.getArgument(2));
                return 1;
            });
        when(outboxEventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        boolean traite = worker.traiterProchain();

        assertTrue(traite);
        verify(evenementActiviteService).projeterDepuisOutbox(
            eq(event.getId()),
            eq("PAIEMENT_CONFIRME"),
            eq(OutboxEvent.AGREGAT_PAIEMENT),
            eq(99L),
            eq(event.getCreeLe()),
            any()
        );
        assertEquals(StatutOutbox.DONE, event.getStatut());
    }

    @Test
    void publierRejetteArgumentsInvalides() {
        assertThrows(
            IllegalArgumentException.class,
            () -> publisher.publier(" ", OutboxEvent.AGREGAT_CONTRAT, 1L, Map.of())
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> publisher.publier("CONTRAT_CREE", "", 1L, Map.of())
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> publisher.publier("CONTRAT_CREE", OutboxEvent.AGREGAT_CONTRAT, null, Map.of())
        );
    }
}
