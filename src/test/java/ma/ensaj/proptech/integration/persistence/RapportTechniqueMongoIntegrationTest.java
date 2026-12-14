package ma.ensaj.proptech.integration.persistence;

import ma.ensaj.proptech.document.RapportTechnique;
import ma.ensaj.proptech.dto.outbox.RapportTechniquePayload;
import ma.ensaj.proptech.repository.mongo.RapportTechniqueRepository;
import ma.ensaj.proptech.service.RapportTechniqueService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("external")
@DataMongoTest
@Import(RapportTechniqueService.class)
class RapportTechniqueMongoIntegrationTest {

    @Autowired
    private RapportTechniqueService rapportTechniqueService;

    @Autowired
    private RapportTechniqueRepository rapportTechniqueRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    void collectionEtIndexUniqueEtProjectionIdempotente() {
        long testInterventionId = 999999L;
        rapportTechniqueRepository.findByInterventionIdOrderByVersionDesc(testInterventionId)
                .forEach(rapportTechniqueRepository::delete);

        RapportTechniquePayload payload = new RapportTechniquePayload(
                1, testInterventionId, 1, "PLOMBERIE", "Test integration MongoDB",
                List.of("Verification pression"), List.of("PIECE-01"),
                Map.of("pressionBars", 2.5), 1L, LocalDateTime.now());

        rapportTechniqueService.projeterDepuisPayload("test-ev-1", payload);
        rapportTechniqueService.projeterDepuisPayload("test-ev-1", payload);

        assertTrue(mongoTemplate.collectionExists("rapports_techniques"));

        List<RapportTechnique> docs = rapportTechniqueRepository
                .findByInterventionIdOrderByVersionDesc(testInterventionId);
        assertEquals(1, docs.size());
        assertEquals("Test integration MongoDB", docs.get(0).getObservations());

        List<IndexInfo> indexes = mongoTemplate.indexOps(RapportTechnique.class).getIndexInfo();
        assertTrue(indexes.stream().anyMatch(idx ->
                idx.isUnique() && idx.getIndexFields().size() == 2));

        rapportTechniqueRepository.deleteAll(docs);
    }
}
