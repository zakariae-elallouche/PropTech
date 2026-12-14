package ma.ensaj.proptech.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Implémentation Oracle du pattern Transactional Outbox pour les modules F4 (Contrats) et F5 (Finances).
 *
 * Prend automatiquement la priorité sur {@link NoOpOutboxEventPublisher} (annoté {@code @Fallback})
 * sans modifier ni {@link ContratService} ni {@link PaiementService}.
 *
 * {@code Propagation.MANDATORY} garantit que l'événement est toujours inséré dans la même transaction
 * Oracle que la mutation métier (atomicité : tout réussit ou tout est annulé).
 */
@Service
@RequiredArgsConstructor
public class OracleOutboxEventPublisher implements OutboxEventPublisher {

    private static final int SCHEMA_VERSION = 1;

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publier(String eventType, String aggregateType, Long aggregateId, Map<String, Object> payload) {
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("Le type d'événement outbox est obligatoire.");
        }
        if (aggregateType == null || aggregateType.isBlank()) {
            throw new IllegalArgumentException("Le type d'agrégat outbox est obligatoire.");
        }
        if (aggregateId == null) {
            throw new IllegalArgumentException("L'identifiant d'agrégat outbox est obligatoire.");
        }

        Map<String, Object> payloadVersionne = new LinkedHashMap<>();
        payloadVersionne.put("schemaVersion", SCHEMA_VERSION);
        if (payload != null) {
            payloadVersionne.putAll(payload);
        }

        String json;
        try {
            json = objectMapper.writeValueAsString(payloadVersionne);
        } catch (JacksonException e) {
            throw new IllegalStateException(
                "Impossible de sérialiser le payload outbox pour " + eventType + " (" + aggregateType + "#" + aggregateId + ").",
                e
            );
        }

        LocalDateTime maintenant = LocalDateTime.now(ZoneOffset.UTC);

        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID().toString());
        event.setTypeEvenement(eventType.trim());
        event.setTypeAgregat(aggregateType.trim());
        event.setAgregatId(aggregateId);
        event.setPayload(json);
        event.setCreeLe(maintenant);
        event.setStatut(StatutOutbox.PENDING);
        event.setTentatives(0);
        event.setProchaineReprise(maintenant);

        outboxEventRepository.save(event);
    }
}
