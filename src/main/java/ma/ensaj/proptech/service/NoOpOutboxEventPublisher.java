package ma.ensaj.proptech.service;

import java.util.Map;

import org.springframework.context.annotation.Fallback;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@Fallback
public class NoOpOutboxEventPublisher implements OutboxEventPublisher {

    @Override
    public void publier(String eventType, String aggregateType, Long aggregateId, Map<String, Object> payload) {
        log.debug(
            "Outbox stub (Membre 4 en attente) : type={}, aggregate={}#{}",
            eventType,
            aggregateType,
            aggregateId
        );
    }
}