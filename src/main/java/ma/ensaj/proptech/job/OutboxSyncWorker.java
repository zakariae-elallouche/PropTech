package ma.ensaj.proptech.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensaj.proptech.dto.outbox.RapportTechniquePayload;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.service.EvenementActiviteService;
import ma.ensaj.proptech.service.OutboxProcessorService;
import ma.ensaj.proptech.service.RapportTechniqueService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Component
@ConditionalOnProperty(
        prefix = "app.outbox.scheduler",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
@RequiredArgsConstructor
public class OutboxSyncWorker {

    private static final List<String> AGREGATS_SUPPORTES = List.of(
            OutboxEvent.AGREGAT_INTERVENTION,
            OutboxEvent.AGREGAT_VISITE,
            OutboxEvent.AGREGAT_CANDIDATURE,
            OutboxEvent.AGREGAT_CONTRAT,
            OutboxEvent.AGREGAT_PAIEMENT
    );

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final OutboxProcessorService processorService;
    private final RapportTechniqueService rapportTechniqueService;
    private final EvenementActiviteService evenementActiviteService;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private MeterRegistry meterRegistry;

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
                AGREGATS_SUPPORTES,
                maintenant,
                Duration.ofSeconds(leaseSecondes));

        if (reservation.isEmpty()) {
            return false;
        }

        OutboxEvent event = reservation.get();
        String jeton = event.getJetonBail();
        long debutNanos = System.nanoTime();

        try {
            projeter(event);
            processorService.marquerSucces(event.getId(), jeton);
            enregistrerMesure(event, "success", debutNanos);

            log.info("Outbox synchronise eventId={} agregat={} agregatId={} type={}",
                    event.getId(), event.getTypeAgregat(), event.getAgregatId(), event.getTypeEvenement());

        } catch (Exception ex) {
            boolean terminal = event.getTentatives() + 1 >= maxTentatives;
            enregistrerMesure(event, terminal ? "failed" : "retry", debutNanos);
            log.warn("Echec synchronisation outbox eventId={} agregat={} agregatId={} tentative={}: {}",
                    event.getId(), event.getTypeAgregat(), event.getAgregatId(),
                    event.getTentatives() + 1, ex.getMessage());

            processorService.enregistrerEchec(
                    event.getId(), jeton, ex, LocalDateTime.now(ZoneOffset.UTC), maxTentatives);
        }

        return true;
    }

    private void projeter(OutboxEvent event) {
        switch (event.getTypeAgregat()) {
            case OutboxEvent.AGREGAT_INTERVENTION -> {
                RapportTechniquePayload payload = objectMapper.readValue(
                        event.getPayload(), RapportTechniquePayload.class);
                rapportTechniqueService.projeterDepuisPayload(event.getId(), payload);
            }
            case OutboxEvent.AGREGAT_VISITE,
                    OutboxEvent.AGREGAT_CANDIDATURE,
                    OutboxEvent.AGREGAT_CONTRAT,
                    OutboxEvent.AGREGAT_PAIEMENT -> {
                Map<String, Object> payload = objectMapper.readValue(event.getPayload(), MAP_TYPE);
                evenementActiviteService.projeterDepuisOutbox(
                        event.getId(),
                        event.getTypeEvenement(),
                        event.getTypeAgregat(),
                        event.getAgregatId(),
                        event.getCreeLe(),
                        payload
                );
            }
            default -> throw new IllegalStateException(
                    "Type d'agregat outbox non supporte: " + event.getTypeAgregat());
        }
    }

    private void enregistrerMesure(OutboxEvent event, String resultat, long debutNanos) {
        if (meterRegistry == null) {
            return;
        }
        meterRegistry.counter("proptech.outbox.events", "aggregate", event.getTypeAgregat(),
                "result", resultat).increment();
        Timer.builder("proptech.outbox.processing")
                .tag("aggregate", event.getTypeAgregat())
                .tag("result", resultat)
                .register(meterRegistry)
                .record(System.nanoTime() - debutNanos, java.util.concurrent.TimeUnit.NANOSECONDS);
    }
}
