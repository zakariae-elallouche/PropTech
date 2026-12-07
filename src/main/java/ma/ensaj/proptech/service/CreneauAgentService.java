package ma.ensaj.proptech.service;

import java.time.LocalDateTime;
import java.util.List;
import jakarta.validation.*;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.CreneauAgentFormulaire;
import ma.ensaj.proptech.dto.response.CreneauAgentResponse;
import ma.ensaj.proptech.entity.CreneauAgent;
import ma.ensaj.proptech.exception.ConflitMetierException;
import ma.ensaj.proptech.mapper.CreneauAgentMapper;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class CreneauAgentService {
    private final CreneauAgentRepository creneaux;
    private final UtilisateurRepository utilisateurs;
    private final UtilisateurCourant courant;
    private final CreneauAgentMapper mapper;
    private final Validator validator;

    @Transactional
    public CreneauAgentResponse creer(CreneauAgentFormulaire formulaire) {
        var connecte = courant.exigerAgent();
        // Lock an existing parent row, including when the agent has no slots yet.
        var agent = utilisateurs.findByIdForUpdate(connecte.getId())
                .orElseThrow(() -> new AccessDeniedException("Compte introuvable."));
        courant.verifierAgent(agent);
        if (formulaire == null) throw new IllegalArgumentException("Le formulaire est obligatoire.");
        var erreurs = validator.validate(formulaire);
        if (!erreurs.isEmpty()) throw new ConstraintViolationException(erreurs);
        if (creneaux.existsByAgent_IdAndDebutLessThanAndFinGreaterThan(
                agent.getId(), formulaire.getFin(), formulaire.getDebut())) {
            throw new ConflitMetierException("Ce créneau chevauche un créneau existant.");
        }
        var creneau = new CreneauAgent();
        creneau.setDebut(formulaire.getDebut());
        creneau.setFin(formulaire.getFin());
        creneau.setAgent(agent);
        return mapper.toResponse(creneaux.save(creneau));
    }

    public List<CreneauAgentResponse> consulterPeriode(LocalDateTime debut, LocalDateTime fin) {
        var agent = courant.exigerAgent();
        if (debut == null || fin == null || !debut.isBefore(fin)) {
            throw new IllegalArgumentException("Le début de la période doit précéder la fin.");
        }
        return creneaux.chercherSurPeriode(agent.getId(), debut, fin).stream().map(mapper::toResponse).toList();
    }

    public Page<CreneauAgentResponse> consulter(int page, int taille) {
        var agent = courant.exigerAgent();
        return creneaux.findByAgent_IdOrderByDebutAscIdAsc(agent.getId(),
                Pagination.page(page, taille, Sort.unsorted())).map(mapper::toResponse);
    }
}
