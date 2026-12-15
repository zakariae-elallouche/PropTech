package ma.ensaj.proptech.integration.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import ma.ensaj.proptech.document.EvenementActivite;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import ma.ensaj.proptech.repository.mongo.EvenementActiviteRepository;
import ma.ensaj.proptech.service.EvenementActiviteService;
import ma.ensaj.proptech.service.OutboxEventPublisher;
import ma.ensaj.proptech.service.OutboxProcessorService;
import ma.ensaj.proptech.service.RapportTechniqueService;
import ma.ensaj.proptech.job.OutboxSyncWorker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Tag("external")
@SpringBootTest(properties = {
    "app.outbox.scheduler.enabled=false",
    "spring.jpa.show-sql=false",
    "proptech.annonces.veille-active=false"
})
class OutboxOracleMongoProjectionIntegrationTest {

    @Autowired
    private OutboxEventPublisher publisher;

    @Autowired
    private OutboxEventRepository outboxRepository;

    @Autowired
    private EvenementActiviteRepository mongoRepository;

    @Autowired
    private EvenementActiviteService activiteService;

    @Autowired
    private OutboxProcessorService processorService;

    @Autowired
    private RapportTechniqueService rapportTechniqueService;

    @Autowired
    private ObjectMapper objectMapper;

    private String contratEventId;
    private String paiementEventId;

    @AfterEach
    void nettoyerProjectionsMongo() {
        supprimerProjection(contratEventId);
        supprimerProjection(paiementEventId);
    }

    @Test
    @Transactional
    void contratEtPaiementPassentDOracleAlaProjectionMongoDeFaconIdempotente() throws Exception {
        assertTrue(outboxRepository.findByStatutOrderByCreeLeDesc(StatutOutbox.PENDING).isEmpty(),
                "Utiliser une base Oracle d'integration vide de messages en attente");
        assertTrue(outboxRepository.findByStatutOrderByCreeLeDesc(StatutOutbox.PROCESSING).isEmpty(),
                "Utiliser une base Oracle d'integration sans messages en cours");

        long contratId = identifiantDeTest();
        long paiementId = identifiantDeTest();
        long echeanceId = identifiantDeTest();

        publisher.publier("CONTRAT_ACTIVE", OutboxEvent.AGREGAT_CONTRAT, contratId,
                Map.of(
                    "schemaVersion", 1,
                    "contratId", contratId,
                    "reference", "CTR-IT-" + UUID.randomUUID(),
                    "statut", "ACTIF",
                    "versionNumero", 2
                ));
        publisher.publier("PAIEMENT_CONFIRME", OutboxEvent.AGREGAT_PAIEMENT, paiementId,
                Map.of(
                    "schemaVersion", 1,
                    "paiementId", paiementId,
                    "echeanceId", echeanceId,
                    "montant", 3800,
                    "statut", "CONFIRME"
                ));

        OutboxEvent contrat = outboxRepository
                .findTopByTypeAgregatAndAgregatIdOrderByCreeLeDesc(
                        OutboxEvent.AGREGAT_CONTRAT, contratId)
                .orElseThrow();
        OutboxEvent paiement = outboxRepository
                .findTopByTypeAgregatAndAgregatIdOrderByCreeLeDesc(
                        OutboxEvent.AGREGAT_PAIEMENT, paiementId)
                .orElseThrow();
        contratEventId = contrat.getId();
        paiementEventId = paiement.getId();

        assertEquals(StatutOutbox.PENDING, contrat.getStatut());
        assertEquals(StatutOutbox.PENDING, paiement.getStatut());

        OutboxSyncWorker worker = new OutboxSyncWorker(
                processorService, rapportTechniqueService, activiteService, objectMapper);
        assertTrue(worker.traiterProchain());
        assertTrue(worker.traiterProchain());
        assertFalse(worker.traiterProchain());

        assertEquals(StatutOutbox.DONE, outboxRepository.findById(contratEventId).orElseThrow().getStatut());
        assertEquals(StatutOutbox.DONE, outboxRepository.findById(paiementEventId).orElseThrow().getStatut());
        projeterEtVerifier(contrat, Set.of(
                "schemaVersion", "contratId", "reference", "statut", "versionNumero"));
        projeterEtVerifier(paiement, Set.of(
                "schemaVersion", "paiementId", "echeanceId", "montant", "statut"));
    }

    private void projeterEtVerifier(OutboxEvent event, Set<String> clesAttendues)
            throws Exception {

        Map<String, Object> payload = objectMapper.readValue(
                event.getPayload(), new TypeReference<Map<String, Object>>() {});
        assertEquals(clesAttendues, payload.keySet());

        activiteService.projeterDepuisOutbox(
                event.getId(), event.getTypeEvenement(), event.getTypeAgregat(),
                event.getAgregatId(), event.getCreeLe(), payload);
        activiteService.projeterDepuisOutbox(
                event.getId(), event.getTypeEvenement(), event.getTypeAgregat(),
                event.getAgregatId(), event.getCreeLe(), payload);

        EvenementActivite projection = mongoRepository.findByEventId(event.getId())
                .orElseThrow();
        assertEquals(event.getId(), projection.getId());
        assertEquals(event.getTypeAgregat(), projection.getTypeAgregat());
        assertEquals(event.getAgregatId(), projection.getAggregateId());
        assertEquals(1, projection.getVersion());
        assertEquals(payload, projection.getPayload());
    }

    private void supprimerProjection(String eventId) {
        if (eventId == null) {
            return;
        }
        mongoRepository.findByEventId(eventId)
                .ifPresent(projection -> mongoRepository.deleteById(projection.getId()));
        assertFalse(mongoRepository.findByEventId(eventId).isPresent());
    }

    private long identifiantDeTest() {
        long value = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        return value == 0 ? 1 : value;
    }
}
