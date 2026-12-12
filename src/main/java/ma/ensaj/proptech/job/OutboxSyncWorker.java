package ma.ensaj.proptech.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensaj.proptech.dto.outbox.RapportTechniquePayload;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.service.OutboxProcessorService;
import ma.ensaj.proptech.service.RapportTechniqueService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxSyncWorker {

    private final OutboxProcessorService processorService;
    private final RapportTechniqueService rapportTechniqueService;
    private final ObjectMapper objectMapper;

    @Value("${app.outbox.max-attempts:5}")
    private int maxTentatives = 5;

    @Value("${app.outbox.lease-seconds:60}")
    private long leaseSecondes = 60;

    @Value("${app.outbox.batch-size:10}")
    private int batchSize = 10;

    @Scheduled(fixedDelayString = "${app.outbox.poll-delay-ms:5000}")
    public void executerCycle() {
        int traites = 0;
        while (traites < batchSize && traiterProchain()) {
            traites++;
        }
    }

    public boolean traiterProchain() {
        LocalDateTime maintenant = LocalDateTime.now(ZoneOffset.UTC);
        Optional<OutboxEvent> reservation = processorService.reserverProchain(
                OutboxEvent.AGREGAT_INTERVENTION,
                maintenant,
                Duration.ofSeconds(leaseSecondes));

        if (reservation.isEmpty()) {
            return false;
        }

        OutboxEvent event = reservation.get();
        String jeton = event.getJetonBail();

        try {
            RapportTechniquePayload payload = objectMapper.readValue(
                    event.getPayload(), RapportTechniquePayload.class);

            rapportTechniqueService.projeterDepuisPayload(event.getId(), payload);
            processorService.marquerSucces(event.getId(), jeton);

            log.info("Outbox synchronise eventId={} interventionId={} version={}",
                    event.getId(), event.getAgregatId(), payload.version());

        } catch (Exception ex) {
            log.warn("Echec synchronisation outbox eventId={} interventionId={} tentative={}: {}",
                    event.getId(), event.getAgregatId(), event.getTentatives() + 1, ex.getMessage());

            processorService.enregistrerEchec(
                    event.getId(), jeton, ex, LocalDateTime.now(ZoneOffset.UTC), maxTentatives);
        }

        return true;
    }
}
