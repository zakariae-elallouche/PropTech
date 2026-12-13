package ma.ensaj.proptech.service;

import jakarta.validation.*;
import lombok.RequiredArgsConstructor;
import java.util.ArrayList;
import ma.ensaj.proptech.dto.request.FiltreCatalogue;
import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.exception.ConflitMetierException;
import ma.ensaj.proptech.mapper.AnnonceMapper;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** La publication est une transition explicite, indépendante du score de complétude. */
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
        if (!annonce.getBien().getId().equals(formulaire.getBienId()) && annonces.compterPhotos(id) > 0)
            throw new IllegalArgumentException("Retirez les photos et enregistrez le brouillon avant de changer de bien.");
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

    public AnnonceResponse consulterMonAnnonce(Long id) {
        var agent = courant.exigerAgent();
        var annonce = annonces.findByIdAndAgent_Id(id, agent.getId()).orElseThrow(this::introuvable);
        verifierAffectation(annonce.getBien().getId(), agent.getId());
        return mapper.toResponse(annonce);
    }

    @Transactional
    public AnnonceResponse publier(Long id) {
        var agent = courant.exigerAgent();
        var annonce = annonces.verrouillerAnnonce(id, agent.getId()).orElseThrow(this::introuvable);
        var bienId = annonce.getBien().getId();
        verifierAffectation(bienId, agent.getId());
        if (annonce.getStatut() != StatutAnnonce.BROUILLON)
            throw new ConflitMetierException("Seul un brouillon peut être publié.");

        // Tous les brouillons du même bien passent par ce verrou avant le contrôle d'unicité.
        var bien = annonces.verrouillerBien(bienId).orElseThrow(this::introuvable);
        if (!bien.isActif()) throw new ConflitMetierException("Le bien est archivé.");
        verifierDonneesPublication(annonce, bien);
        if (annonces.compterIndisponibilites(bienId, annonce.getDateDisponibilite()) > 0)
            throw new ConflitMetierException("Le bien est indisponible à la date indiquée.");
        if (annonces.existsByBien_IdAndStatut(bienId, StatutAnnonce.PUBLIEE))
            throw new ConflitMetierException("Une annonce est déjà publiée pour ce bien.");
        annonce.setStatut(StatutAnnonce.PUBLIEE);
        return mapper.toResponse(annonce);
    }

    private void verifierDonneesPublication(Annonce a, Bien bien) {
        var erreurs = new ArrayList<String>();
        if (a.getTitre() == null || a.getTitre().isBlank()) erreurs.add("titre à renseigner");
        if (a.getConditions() == null || a.getConditions().isBlank()) erreurs.add("conditions de location à renseigner");
        if (a.getLoyer() == null || a.getLoyer().signum() <= 0) erreurs.add("loyer strictement positif requis");
        if (a.getCharges() == null || a.getCharges().signum() < 0) erreurs.add("charges à renseigner (0 DH accepté)");
        if (a.getDateDisponibilite() == null) erreurs.add("date de disponibilité à renseigner");
        // Les contraintes F1 portent sur les champs de l'entité, pas sur ceux du proxy lazy.
        if (!validator.validate(org.hibernate.Hibernate.unproxy(bien, Bien.class)).isEmpty())
            erreurs.add("caractéristiques du bien à vérifier dans le patrimoine");
        if (!erreurs.isEmpty()) throw new ConflitMetierException("Publication refusée : " + String.join(" ; ", erreurs) + ".");
    }

    public Page<AnnonceResponse> listerMesBrouillons(int page, int taille) {
        return listerMesAnnonces(StatutAnnonce.BROUILLON, page, taille);
    }

    public Page<AnnonceResponse> listerMesAnnonces(StatutAnnonce statut, int page, int taille) {
        var agent = courant.exigerAgent();
        return annonces.findAutorisees(agent.getId(), statut,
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

    @Transactional
    public AnnonceResponse desactiver(Long id) {
        var agent = courant.exigerAgent();
        var a = annonces.verrouillerAnnonce(id, agent.getId()).orElseThrow(this::introuvable);
        verifierAffectation(a.getBien().getId(), agent.getId());
        if (a.getStatut() != StatutAnnonce.PUBLIEE)
            throw new ConflitMetierException("Seule une annonce publiée peut être désactivée.");
        annonces.verrouillerBien(a.getBien().getId()).orElseThrow(this::introuvable);
        a.setStatut(StatutAnnonce.DESACTIVEE);
        return mapper.toResponse(a);
    }

    @Transactional
    public void desactiverSiIncompatible(Long id) {
        var a = annonces.verrouillerPourControle(id).orElse(null);
        if (a == null || a.getStatut() != StatutAnnonce.PUBLIEE) return;
        var bien = annonces.verrouillerBien(a.getBien().getId()).orElseThrow(this::introuvable);
        if (!bien.isActif() || annonces.compterIndisponibilites(bien.getId(), a.getDateDisponibilite()) > 0)
            a.setStatut(StatutAnnonce.DESACTIVEE);
    }

    public Page<AnnonceResponse> catalogue(FiltreCatalogue filtre, int page, int taille) {
        courant.exigerLecteurCatalogue();
        var erreurs = validator.validate(filtre);
        if (!erreurs.isEmpty()) throw new ConstraintViolationException(erreurs);
        return annonces.catalogue(filtre.ville(), filtre.type(), filtre.budget(), filtre.surface(), filtre.date(),
                Pagination.page(page, taille, Sort.by("dateDisponibilite", "id"))).map(mapper::toResponse);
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
        return new ResourceNotFoundException("Annonce ou bien autorisé introuvable.");
    }
}
