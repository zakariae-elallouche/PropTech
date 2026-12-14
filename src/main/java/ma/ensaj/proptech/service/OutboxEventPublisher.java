package ma.ensaj.proptech.service;

import java.util.Map;

public interface OutboxEventPublisher {

    void publier(String eventType, String aggregateType, Long aggregateId, Map<String, Object> payload);
}