package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;

/** Recontrôle le statut même si le patrimoine a changé hors du parcours MVC. */
@Component
@EnableScheduling
@ConditionalOnProperty(name="proptech.annonces.veille-active", matchIfMissing=true, havingValue="true")
@RequiredArgsConstructor
public class VeilleDisponibiliteAnnonces {
    private final AnnonceRepository annonces;
    private final AnnonceService service;

    @Scheduled(fixedDelay=60000, initialDelay=60000)
    public void verifierDisponibilites() {
        for (Long id : annonces.trouverIncompatibles(PageRequest.of(0, 100)))
            service.desactiverSiIncompatible(id);
    }
}
