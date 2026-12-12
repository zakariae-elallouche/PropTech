package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.outbox.RapportTechniquePayload;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MaintenanceOutboxService {

    private final OutboxEventRepository outboxRepository;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public int enregistrerRapport(
            Intervention intervention,
            Long auteurId,
            String typeEvenement,
            String observations,
            List<String> checklist,
            List<String> referencesPieces,
            Map<String, Object> detailsCategorie) {

        int version = Math.toIntExact(
                outboxRepository.countByTypeAgregatAndAgregatId(
                        OutboxEvent.AGREGAT_INTERVENTION, intervention.getId()) + 1);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        RapportTechniquePayload payload = new RapportTechniquePayload(
                1,
                intervention.getId(),
                version,
                intervention.getIncident().getCategorie(),
                observations,
                checklist == null ? List.of() : checklist,
                referencesPieces == null ? List.of() : referencesPieces,
                detailsCategorie == null ? Map.of() : detailsCategorie,
                auteurId,
                now
        );

        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JacksonException e) {
            throw new IllegalStateException("Impossible de serialiser le rapport technique", e);
        }

        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID().toString());
        event.setTypeEvenement(typeEvenement);
        event.setTypeAgregat(OutboxEvent.AGREGAT_INTERVENTION);
        event.setAgregatId(intervention.getId());
        event.setPayload(json);
        event.setCreeLe(now);
        event.setStatut(StatutOutbox.PENDING);
        event.setTentatives(0);
        event.setProchaineReprise(now);

        outboxRepository.save(event);
        return version;
    }

    public Optional<OutboxEvent> dernierEvenement(Long interventionId) {
        return outboxRepository.findTopByTypeAgregatAndAgregatIdOrderByCreeLeDesc(
                OutboxEvent.AGREGAT_INTERVENTION, interventionId);
    }

    @Transactional
    public OutboxEvent relancerIntervention(Long interventionId) {
        OutboxEvent event = outboxRepository
                .findTopByTypeAgregatAndAgregatIdOrderByCreeLeDesc(
                        OutboxEvent.AGREGAT_INTERVENTION, interventionId)
                .orElseThrow(() -> new IllegalStateException(
                        "Aucun evenement de rapport a relancer"));

        if (event.getStatut() == StatutOutbox.DONE) {
            throw new IllegalStateException("Le rapport est deja synchronise");
        }
        if (event.getStatut() == StatutOutbox.PROCESSING) {
            throw new IllegalStateException("Synchronisation deja en cours");
        }

        event.setStatut(StatutOutbox.PENDING);
        event.setTentatives(0);
        event.setProchaineReprise(LocalDateTime.now(ZoneOffset.UTC));
        event.setBailJusqua(null);
        event.setJetonBail(null);
        event.setDerniereErreur(null);

        return outboxRepository.save(event);
    }
}
