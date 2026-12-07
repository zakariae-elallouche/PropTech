package ma.ensaj.proptech.service;

import jakarta.validation.*;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.mapper.AnnonceMapper;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Draft operations adapted from 6863423. No publication is implied by completeness. */
@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class AnnonceService {
    private final UtilisateurCourant courant;
    private final BienRepository biens;
    private final AffectationAgentBienRepository affectations;
    private final AnnonceRepository annonces;
    private final AnnonceMapper mapper;
    private final Validator validator;

    public Page<BienOptionResponse> listerBiensActifs(int page, int taille) {
        var agent = courant.exigerAgent();
        return biens.findAutorises(agent.getId(), Pagination.page(page, taille, Sort.by("reference").and(Sort.by("id"))))
                .map(mapper::toOption);
    }

    @Transactional
    public AnnonceResponse creerBrouillon(AnnonceFormulaire formulaire) {
        var agent = courant.exigerAgent();
        valider(formulaire);
        var annonce = new Annonce();
        appliquerChamps(annonce, formulaire, agent.getId());
        annonce.setAgent(agent);
        annonce.setStatut(StatutAnnonce.BROUILLON);
        return mapper.toResponse(annonces.save(annonce));
    }

    @Transactional
    public AnnonceResponse modifierBrouillon(Long id, AnnonceFormulaire formulaire) {
        var agent = courant.exigerAgent();
        var annonce = annonces.findPourModification(id, agent.getId(), StatutAnnonce.BROUILLON)
                .orElseThrow(this::introuvable);
        verifierAffectation(annonce.getBien().getId(), agent.getId());
        valider(formulaire);
        appliquerChamps(annonce, formulaire, agent.getId());
        return mapper.toResponse(annonce);
    }

    public AnnonceResponse consulterMonBrouillon(Long id) {
        var agent = courant.exigerAgent();
        var annonce = annonces.findByIdAndAgent_IdAndStatut(id, agent.getId(), StatutAnnonce.BROUILLON)
                .orElseThrow(this::introuvable);
        verifierAffectation(annonce.getBien().getId(), agent.getId());
        return mapper.toResponse(annonce);
    }

    public Page<AnnonceResponse> listerMesBrouillons(int page, int taille) {
        var agent = courant.exigerAgent();
        return annonces.findAutorisees(agent.getId(), StatutAnnonce.BROUILLON,
                Pagination.page(page, taille, Sort.by(Sort.Direction.DESC, "id"))).map(mapper::toResponse);
    }

    private void appliquerChamps(Annonce annonce, AnnonceFormulaire f, Long agentId) {
        verifierAffectation(f.getBienId(), agentId);
        var bien = biens.findById(f.getBienId()).orElseThrow(this::introuvable);
        if (!bien.isActif()) throw new IllegalArgumentException("Le bien est archivé.");
        annonce.setBien(bien);
        annonce.setTitre(f.getTitre().strip());
        annonce.setConditions(f.getConditions());
        annonce.setLoyer(f.getLoyer());
        annonce.setCharges(f.getCharges());
        annonce.setDateDisponibilite(f.getDateDisponibilite());
    }

    private void verifierAffectation(Long bienId, Long agentId) {
        if (!affectations.existsByBien_IdAndAgent_IdAndActifTrue(bienId, agentId)) throw introuvable();
    }

    private void valider(AnnonceFormulaire f) {
        if (f == null) throw new IllegalArgumentException("Le formulaire est obligatoire.");
        var erreurs = validator.validate(f);
        if (!erreurs.isEmpty()) throw new ConstraintViolationException(erreurs);
    }

    private ResourceNotFoundException introuvable() {
        return new ResourceNotFoundException("Brouillon ou bien autorisé introuvable.");
    }
}
