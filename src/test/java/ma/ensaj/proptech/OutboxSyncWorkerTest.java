package ma.ensaj.proptech;

import ma.ensaj.proptech.dto.outbox.RapportTechniquePayload;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.job.OutboxSyncWorker;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import ma.ensaj.proptech.service.EvenementActiviteService;
import ma.ensaj.proptech.service.MaintenanceOutboxService;
import ma.ensaj.proptech.service.OutboxProcessorService;
import ma.ensaj.proptech.service.RapportTechniqueService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxSyncWorkerTest {

    private OutboxEventRepository outboxRepository;
    private RapportTechniqueService rapportTechniqueService;
    private EvenementActiviteService evenementActiviteService;
    private OutboxProcessorService processorService;
    private MaintenanceOutboxService outboxService;
    private OutboxSyncWorker worker;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        outboxRepository = mock(OutboxEventRepository.class);
        rapportTechniqueService = mock(RapportTechniqueService.class);
        evenementActiviteService = mock(EvenementActiviteService.class);
        objectMapper = JsonMapper.builder().build();
        processorService = new OutboxProcessorService(outboxRepository);
        outboxService = new MaintenanceOutboxService(outboxRepository, objectMapper);
        worker = new OutboxSyncWorker(
                processorService, rapportTechniqueService, evenementActiviteService, objectMapper);
    }

    private OutboxEvent sampleEvent(String id, StatutOutbox statut, int tentatives) throws Exception {
        RapportTechniquePayload payload = new RapportTechniquePayload(
                1, 12L, 1, "ELECTRICITE", "Tableau verifie",
                List.of("Disjoncteur OK"), List.of("DISJ-16A"),
                Map.of(), 20L, LocalDateTime.of(2026, 6, 2, 12, 0));

        OutboxEvent event = new OutboxEvent();
        event.setId(id);
        event.setTypeEvenement(OutboxEvent.TYPE_RAPPORT_SOUMIS);
        event.setTypeAgregat(OutboxEvent.AGREGAT_INTERVENTION);
        event.setAgregatId(12L);
        event.setPayload(objectMapper.writeValueAsString(payload));
        event.setStatut(statut);
        event.setTentatives(tentatives);
        event.setCreeLe(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(5));
        event.setProchaineReprise(LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        return event;
    }

    private OutboxEvent activiteEvent(
            String id, String agregat, String typeEvenement, Long agregatId, String payloadJson) {
        OutboxEvent event = new OutboxEvent();
        event.setId(id);
        event.setTypeEvenement(typeEvenement);
        event.setTypeAgregat(agregat);
        event.setAgregatId(agregatId);
        event.setPayload(payloadJson);
        event.setStatut(StatutOutbox.PENDING);
        event.setTentatives(0);
        event.setCreeLe(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(2));
        event.setProchaineReprise(LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        return event;
    }

    private void mockReservation(OutboxEvent event) {
        when(outboxRepository.trouverCandidatsAReserverPourTypes(anyCollection(), any(), any()))
                .thenReturn(List.of(event));
        when(outboxRepository.reserverAvecBail(eq(event.getId()), any(), any(), any()))
                .thenAnswer(inv -> {
                    event.setStatut(StatutOutbox.PROCESSING);
                    event.setJetonBail(inv.getArgument(1));
                    event.setBailJusqua(inv.getArgument(2));
                    return 1;
                });
        when(outboxRepository.findById(event.getId())).thenReturn(Optional.of(event));
    }

    @Test
    void workerReserveProjetteEtMarqueDone() throws Exception {
        OutboxEvent pending = sampleEvent("ev-1", StatutOutbox.PENDING, 0);
        mockReservation(pending);

        boolean traite = worker.traiterProchain();

        assertTrue(traite);
        verify(rapportTechniqueService).projeterDepuisPayload(eq("ev-1"), any(RapportTechniquePayload.class));
        assertEquals(StatutOutbox.DONE, pending.getStatut());
        assertNull(pending.getJetonBail());
        assertNull(pending.getBailJusqua());
    }

    @Test
    void workerTraiteEvenementVisiteEtMarqueDone() {
        OutboxEvent visite = activiteEvent(
                "ev-visite-1",
                OutboxEvent.AGREGAT_VISITE,
                "VISITE.CONFIRMEE",
                44L,
                "{\"schemaVersion\":1,\"annonceId\":10,\"ancienStatut\":\"DEMANDEE\",\"nouveauStatut\":\"CONFIRMEE\"}");
        mockReservation(visite);

        boolean traite = worker.traiterProchain();

        assertTrue(traite);
        verify(evenementActiviteService).projeterDepuisOutbox(
                eq("ev-visite-1"),
                eq("VISITE.CONFIRMEE"),
                eq(OutboxEvent.AGREGAT_VISITE),
                eq(44L),
                any(),
                eq(Map.of(
                        "schemaVersion", 1,
                        "annonceId", 10,
                        "ancienStatut", "DEMANDEE",
                        "nouveauStatut", "CONFIRMEE")));
        assertEquals(StatutOutbox.DONE, visite.getStatut());
        assertNull(visite.getJetonBail());
    }

    @Test
    void workerTraiteEvenementCandidatureAvecAncienStatutNull() {
        OutboxEvent candidature = activiteEvent(
                "ev-cand-1",
                OutboxEvent.AGREGAT_CANDIDATURE,
                "CANDIDATURE.SOUMISE",
                77L,
                "{\"schemaVersion\":1,\"annonceId\":15,\"ancienStatut\":null,\"nouveauStatut\":\"SOUMISE\"}");
        mockReservation(candidature);

        boolean traite = worker.traiterProchain();

        assertTrue(traite);
        verify(evenementActiviteService).projeterDepuisOutbox(
                eq("ev-cand-1"),
                eq("CANDIDATURE.SOUMISE"),
                eq(OutboxEvent.AGREGAT_CANDIDATURE),
                eq(77L),
                any(),
                any());
        assertEquals(StatutOutbox.DONE, candidature.getStatut());
    }

    @Test
    void panneMongoPlanifieRepriseAvecDelaiCroissantPuisPasseEnFailed() throws Exception {
        OutboxEvent event = sampleEvent("ev-fail", StatutOutbox.PENDING, 0);
        mockReservation(event);
        doThrow(new DataAccessResourceFailureException("MongoDB injoignable"))
                .when(rapportTechniqueService).projeterDepuisPayload(eq("ev-fail"), any());

        // Tentative 1 -> reste PENDING avec delai croissant
        worker.traiterProchain();
        assertEquals(StatutOutbox.PENDING, event.getStatut());
        assertEquals(1, event.getTentatives());
        assertTrue(event.getProchaineReprise().isAfter(LocalDateTime.now(ZoneOffset.UTC)));
        assertTrue(event.getDerniereErreur().contains("MongoDB injoignable"));

        // Simulation du seuil (4 echecs deja enregistres -> 5e passe FAILED)
        event.setTentatives(4);
        event.setProchaineReprise(LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        worker.traiterProchain();

        assertEquals(StatutOutbox.FAILED, event.getStatut());
        assertEquals(5, event.getTentatives());
        assertNull(event.getJetonBail());
    }

    @Test
    void bailExpireEstRecupereApresCrashEtRelanceControleeFonctionne() throws Exception {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        OutboxEvent crashed = sampleEvent("ev-crash", StatutOutbox.PROCESSING, 1);
        crashed.setJetonBail("old-token");
        crashed.setBailJusqua(now.minusMinutes(2));

        when(outboxRepository.trouverCandidatsAReserver(eq(OutboxEvent.AGREGAT_INTERVENTION), any(), any()))
                .thenReturn(List.of(crashed));
        when(outboxRepository.reserverAvecBail(eq("ev-crash"), any(), any(), any()))
                .thenAnswer(inv -> {
                    crashed.setJetonBail(inv.getArgument(1));
                    crashed.setBailJusqua(inv.getArgument(2));
                    return 1;
                });
        when(outboxRepository.findById("ev-crash")).thenReturn(Optional.of(crashed));

        Optional<OutboxEvent> reserve = processorService.reserverProchain(
                OutboxEvent.AGREGAT_INTERVENTION, now, Duration.ofSeconds(60));
        assertTrue(reserve.isPresent());
        assertFalse("old-token".equals(reserve.get().getJetonBail()));

        // Relance controlee d'un FAILED
        crashed.setStatut(StatutOutbox.FAILED);
        crashed.setTentatives(5);
        crashed.setDerniereErreur("Erreur reseau");
        when(outboxRepository.findTopByTypeAgregatAndAgregatIdOrderByCreeLeDesc(
                OutboxEvent.AGREGAT_INTERVENTION, 12L)).thenReturn(Optional.of(crashed));
        when(outboxRepository.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        OutboxEvent relance = outboxService.relancerIntervention(12L);
        assertEquals(StatutOutbox.PENDING, relance.getStatut());
        assertEquals(0, relance.getTentatives());
        assertNull(relance.getDerniereErreur());
        assertNotNull(relance.getProchaineReprise());

        // Relance d'un DONE interdite
        crashed.setStatut(StatutOutbox.DONE);
        assertThrows(IllegalStateException.class, () -> outboxService.relancerIntervention(12L));
    }
}
