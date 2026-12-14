package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OutboxProcessorService {

    private static final int MAX_ERREUR_LONGUEUR = 1000;
    private static final long DELAI_BASE_SECONDES = 10L;
    private static final long DELAI_MAX_SECONDES = 900L;

    private final OutboxEventRepository outboxRepository;

    @Transactional
    public Optional<OutboxEvent> reserverProchain(
            String typeAgregat, LocalDateTime maintenant, Duration dureeBail) {

        List<OutboxEvent> candidats = outboxRepository.trouverCandidatsAReserver(
                typeAgregat, maintenant, PageRequest.of(0, 1));
        return reserverPremierCandidat(candidats, maintenant, dureeBail);
    }

    @Transactional
    public Optional<OutboxEvent> reserverProchain(
            Collection<String> typesAgregats, LocalDateTime maintenant, Duration dureeBail) {

        if (typesAgregats == null || typesAgregats.isEmpty()) {
            return Optional.empty();
        }
        List<OutboxEvent> candidats = outboxRepository.trouverCandidatsAReserverPourTypes(
                typesAgregats, maintenant, PageRequest.of(0, 1));
        return reserverPremierCandidat(candidats, maintenant, dureeBail);
    }

    private Optional<OutboxEvent> reserverPremierCandidat(
            List<OutboxEvent> candidats, LocalDateTime maintenant, Duration dureeBail) {

        if (candidats.isEmpty()) {
            return Optional.empty();
        }

        OutboxEvent candidat = candidats.get(0);
        String jeton = UUID.randomUUID().toString();
        LocalDateTime bailJusqua = maintenant.plus(dureeBail);

        int misAJour = outboxRepository.reserverAvecBail(
                candidat.getId(), jeton, bailJusqua, maintenant);

        if (misAJour == 0) {
            return Optional.empty();
        }

        return outboxRepository.findById(candidat.getId());
    }

    @Transactional
    public void marquerSucces(String eventId, String jeton) {
        OutboxEvent event = outboxRepository.findById(eventId).orElse(null);
        if (event == null || !jeton.equals(event.getJetonBail())) {
            return;
        }

        event.setStatut(StatutOutbox.DONE);
        event.setBailJusqua(null);
        event.setJetonBail(null);
        event.setDerniereErreur(null);
        outboxRepository.save(event);
    }

    @Transactional
    public void enregistrerEchec(
            String eventId,
            String jeton,
            Throwable erreur,
            LocalDateTime maintenant,
            int maxTentatives) {

        OutboxEvent event = outboxRepository.findById(eventId).orElse(null);
        if (event == null || !jeton.equals(event.getJetonBail())) {
            return;
        }

        int nouvellesTentatives = event.getTentatives() + 1;
        event.setTentatives(nouvellesTentatives);
        event.setBailJusqua(null);
        event.setJetonBail(null);
        event.setDerniereErreur(tronquerErreur(erreur));

        if (nouvellesTentatives >= maxTentatives) {
            event.setStatut(StatutOutbox.FAILED);
        } else {
            event.setStatut(StatutOutbox.PENDING);
            event.setProchaineReprise(
                    maintenant.plusSeconds(calculerDelaiSecondes(nouvellesTentatives)));
        }

        outboxRepository.save(event);
    }

    public static long calculerDelaiSecondes(int tentative) {
        int exp = Math.max(0, Math.min(10, tentative - 1));
        long delai = DELAI_BASE_SECONDES * (1L << exp);
        return Math.min(delai, DELAI_MAX_SECONDES);
    }

    private String tronquerErreur(Throwable erreur) {
        if (erreur == null) {
            return "Erreur inconnue";
        }
        String message = erreur.getClass().getSimpleName()
                + (erreur.getMessage() != null ? ": " + erreur.getMessage() : "");
        return message.length() <= MAX_ERREUR_LONGUEUR
                ? message
                : message.substring(0, MAX_ERREUR_LONGUEUR);
    }
}
