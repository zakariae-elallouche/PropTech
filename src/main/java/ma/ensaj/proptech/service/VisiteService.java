package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import java.time.*;
import java.util.*;
import ma.ensaj.proptech.dto.request.DemandeVisite;
import ma.ensaj.proptech.dto.response.PlageVisite;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.exception.*;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.dto.response.VisiteResponse;
import ma.ensaj.proptech.repository.jpa.VisiteRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class VisiteService {
    private final VisiteRepository visites;
    private final UtilisateurCourant courant;

    private final AnnonceRepository annonces;
    private final UtilisateurRepository utilisateurs;
    private final AffectationAgentBienRepository affectations;
    private final CreneauAgentRepository creneaux;
    private final ProducteurOutbox outbox;

    public Page<VisiteResponse> consulter(int page, int taille) {
        var utilisateur = courant.exigerParticipantVisites();
        var pagination = Pagination.page(page, taille, Sort.by("debut", "id"));
        var liste = "AGENT".equals(utilisateur.getRole().getNom())
                ? visites.trouverPourAgent(utilisateur.getId(), pagination)
                : visites.findByCandidat_Id(utilisateur.getId(), pagination);
        return liste.map(VisiteResponse::depuis);
    }

    public VisiteResponse detail(Long id) {
        var u=courant.exigerParticipantVisites();
        var v=visites.findById(id).orElseThrow(this::introuvable);
        if ("AGENT".equals(u.getRole().getNom())) {
            if (!u.getId().equals(v.getAgent().getId()) ||
                    !affectations.existsByBien_IdAndAgent_IdAndActifTrue(v.getAnnonce().getBien().getId(),u.getId()))
                throw introuvable();
        } else if (!u.getId().equals(v.getCandidat().getId())) throw introuvable();
        return VisiteResponse.depuis(v);
    }

    public List<VisiteResponse> calendrier(LocalDateTime debut, LocalDateTime fin) {
        return visites.semaineAgent(courant.exigerAgent().getId(),debut,fin).stream().map(VisiteResponse::depuis).toList();
    }

    public List<PlageVisite> disponibilites(Long annonceId, LocalDate jour) {
        courant.exigerCandidat();
        var a=annonces.findById(annonceId).orElseThrow(this::introuvable);
        verifierOffre(a);
        var debut=jour.atStartOfDay();
        var fin=debut.plusDays(1);
        var maintenant=LocalDateTime.now();
        if (debut.isBefore(maintenant)) debut=maintenant.withSecond(0).withNano(0).plusMinutes(1);
        var bien=a.getBien().getId();
        var agent=a.getAgent().getId();
        if (!debut.isBefore(fin) || visites.compterIndisponibilites(bien,jour,jour)>0) return List.of();
        var occupees=visites.confirmations(agent,bien,debut,fin);
        var libres=new ArrayList<PlageVisite>();
        for (var c : creneaux.chercherSurPeriode(agent,debut,fin)) {
            var curseur=c.getDebut().isAfter(debut)?c.getDebut():debut;
            var limite=c.getFin().isBefore(fin)?c.getFin():fin;
            for(var v : occupees){
                if(!v.getDebut().isBefore(limite)) break;
                if(!v.getFin().isAfter(curseur)) continue;
                if(curseur.isBefore(v.getDebut())) libres.add(new PlageVisite(curseur,v.getDebut()));
                curseur=v.getFin();
            }
            if(curseur.isBefore(limite)) libres.add(new PlageVisite(curseur,limite));
        }
        return libres;
    }

    @Transactional
    public VisiteResponse demander(DemandeVisite demande) {
        var candidat=courant.exigerCandidat();
        var a=annonces.verrouillerParId(demande.annonceId()).orElseThrow(this::introuvable);
        verrouillerRessources(a);
        verifierOffre(a);
        verifierPeriode(a,demande.debut(),demande.fin());
        var v=new Visite();
        v.setAnnonce(a); v.setCandidat(candidat); v.setAgent(a.getAgent()); v.setDebut(demande.debut()); v.setFin(demande.fin());
        visites.save(v);
        outbox.enregistrer("VISITE",v.getId(),a.getId(),null,v.getStatut());
        return VisiteResponse.depuis(v);
    }

    @Transactional
    public VisiteResponse traiter(Long id, StatutVisite cible, String resultat) {
        var u=courant.exigerParticipantVisites();
        var v=visites.verrouiller(id).orElseThrow(this::introuvable);
        boolean agent="AGENT".equals(u.getRole().getNom());
        if(agent ? !u.getId().equals(v.getAgent().getId()) : !u.getId().equals(v.getCandidat().getId()))
            throw introuvable();
        if(!agent && cible!=StatutVisite.ANNULEE)
            throw new org.springframework.security.access.AccessDeniedException("Action réservée à l’agent.");
        var a=annonces.verrouillerParId(v.getAnnonce().getId()).orElseThrow(this::introuvable);
        verrouillerRessources(a);
        if(agent && !affectations.existsByBien_IdAndAgent_IdAndActifTrue(a.getBien().getId(),u.getId())) throw introuvable();
        var avant=v.getStatut();
        var maintenant=LocalDateTime.now();
        switch(cible){
            case CONFIRMEE -> {
                exiger(avant==StatutVisite.DEMANDEE,"Seule une demande peut être confirmée.");
                verifierOffre(a);
                verifierPeriode(a,v.getDebut(),v.getFin());
            }
            case REFUSEE -> exiger(avant==StatutVisite.DEMANDEE,"Seule une demande peut être refusée.");
            case ANNULEE -> exiger((avant==StatutVisite.DEMANDEE || avant==StatutVisite.CONFIRMEE)
                    && maintenant.isBefore(v.getDebut()),"Annulation possible uniquement avant le début d’une visite demandée ou confirmée.");
            case REALISEE -> {
                exiger(avant==StatutVisite.CONFIRMEE && !maintenant.isBefore(v.getFin()),"La visite doit être confirmée et terminée.");
                exiger(resultat!=null && !resultat.isBlank() && resultat.length()<=10000,"Renseignez un résultat de 1 à 10 000 caractères.");
                v.setResultat(resultat.strip());
            }
            default -> throw new ConflitMetierException("Transition de visite invalide.");
        }
        v.setStatut(cible);
        outbox.enregistrer("VISITE",v.getId(),a.getId(),avant,cible);
        return VisiteResponse.depuis(v);
    }

    private void verrouillerRessources(Annonce a) {
        // Même préfixe que F2 : annonce, puis bien. C2 verrouille ensuite la ligne de l'agent.
        annonces.verrouillerBien(a.getBien().getId()).orElseThrow(this::introuvable);
        utilisateurs.findByIdForUpdate(a.getAgent().getId()).orElseThrow(this::introuvable);
    }

    private void verifierOffre(Annonce a) {
        exiger(a.getStatut()==StatutAnnonce.PUBLIEE && a.getBien().isActif(),"Cette offre n’est plus disponible.");
        courant.verifierAgent(a.getAgent());
        exiger(annonces.compterIndisponibilites(a.getBien().getId(),a.getDateDisponibilite())==0,"Cette offre est indisponible à la date d’entrée en location.");
        exiger(affectations.existsByBien_IdAndAgent_IdAndActifTrue(a.getBien().getId(),a.getAgent().getId()),"Affectation inactive.");
    }

    private void verifierPeriode(Annonce a, LocalDateTime debut, LocalDateTime fin) {
        exiger(debut!=null && fin!=null && debut.isAfter(LocalDateTime.now()) && debut.isBefore(fin),
                "Choisissez un intervalle futur avec une fin après le début.");
        var agent=a.getAgent().getId();
        var bien=a.getBien().getId();
        exiger(creneaux.existsByAgent_IdAndDebutLessThanEqualAndFinGreaterThanEqual(agent,debut,fin),"La visite doit tenir dans un créneau de l’agent.");
        exiger(visites.compterIndisponibilites(bien,debut.toLocalDate(),fin.minusNanos(1).toLocalDate())==0,"Le bien est indisponible pendant la visite.");
        exiger(visites.compterConflits(agent,bien,debut,fin)==0,"Une visite confirmée occupe déjà le bien ou l’agent.");
    }

    private void exiger(boolean valide,String message) { if(!valide) throw new ConflitMetierException(message); }
    private ResourceNotFoundException introuvable() {return new ResourceNotFoundException("Visite ou annonce introuvable.");}
}
