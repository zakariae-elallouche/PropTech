package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.CreneauAgentFormulaire;
import ma.ensaj.proptech.entites.CreneauAgent;
import ma.ensaj.proptech.entites.Utilisateur;
import ma.ensaj.proptech.repository.CreneauAgentRepository;
import ma.ensaj.proptech.repository.UtilisateurRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CreneauAgentService {
    private final CreneauAgentRepository creneaux;
    private final UtilisateurRepository utilisateurs;

    /** L'appelant fournit l'identité établie côté serveur par le socle commun. */
    @Transactional
    public CreneauAgent creer(Long agentConnecteId, CreneauAgentFormulaire formulaire) {
        verifierIdentite(agentConnecteId);
        Utilisateur agent = creneaux.verrouillerAgent(agentConnecteId).orElseThrow(SecurityException::new);
        verifierAgentActif(agent);
        if (formulaire == null || formulaire.getDebut() == null || formulaire.getFin() == null) {
            throw new IllegalArgumentException("Le début et la fin sont obligatoires.");
        }
        if (!formulaire.isPeriodeOrdonnee()) {
            throw new IllegalArgumentException("Le début doit précéder la fin.");
        }
        if (creneaux.existsByAgent_IdAndDebutLessThanAndFinGreaterThan(
                agentConnecteId, formulaire.getFin(), formulaire.getDebut())) {
            throw new IllegalStateException("Ce créneau chevauche un créneau existant.");
        }
        CreneauAgent creneau = new CreneauAgent();
        creneau.setDebut(formulaire.getDebut());
        creneau.setFin(formulaire.getFin());
        creneau.setAgent(agent);
        return creneaux.save(creneau);
    }

    @Transactional(readOnly = true)
    public Page<CreneauAgent> consulter(Long agentConnecteId, int page, int taille) {
        verifierIdentite(agentConnecteId);
        verifierAgentActif(utilisateurs.findById(agentConnecteId).orElseThrow(SecurityException::new));
        return creneaux.findByAgent_IdOrderByDebutAscIdAsc(agentConnecteId, PageRequest.of(page, taille));
    }

    private void verifierIdentite(Long id) {
        if (id == null) {
            throw new SecurityException("Une identité authentifiée est nécessaire.");
        }
    }

    private void verifierAgentActif(Utilisateur utilisateur) {
        if (!utilisateur.isActif() || utilisateur.getRole() == null || !"AGENT".equals(utilisateur.getRole().getNom())) {
            throw new SecurityException("Un compte agent actif est nécessaire.");
        }
    }
}
