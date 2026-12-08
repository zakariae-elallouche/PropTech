package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.dto.response.DossierResponse;
import ma.ensaj.proptech.exception.*;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @RequiredArgsConstructor @Transactional(readOnly=true)
public class CandidatureService {
    private final CandidatureRepository dossiers;
    private final AnnonceRepository annonces;
    private final AffectationAgentBienRepository affectations;
    private final UtilisateurCourant courant;
    private final ProducteurOutbox outbox;

    public Page<DossierResponse> consulter(int page,int taille) {
        var u=courant.exigerParticipantVisites();
        var p=Pagination.page(page,taille,Sort.by(Sort.Direction.DESC,"dateDepot","id"));
        var rows="AGENT".equals(u.getRole().getNom()) ? dossiers.dossiersAgent(u.getId(),p) : dossiers.findByCandidat_Id(u.getId(),p);
        return rows.map(DossierResponse::depuis);
    }

    public DossierResponse detail(Long id) { return DossierResponse.depuis(autoriser(id,false)); }

    Candidature autoriser(Long id,boolean verrou) {
        var u=courant.exigerParticipantVisites();
        var c=(verrou ? dossiers.verrouiller(id) : dossiers.findById(id)).orElseThrow(this::introuvable);
        if("CANDIDAT".equals(u.getRole().getNom())){
            if(!u.getId().equals(c.getCandidat().getId())) throw introuvable();
        } else if(!u.getId().equals(c.getAnnonce().getAgent().getId()) ||
                !affectations.existsByBien_IdAndAgent_IdAndActifTrue(c.getAnnonce().getBien().getId(),u.getId())) throw introuvable();
        return c;
    }

    @Transactional
    public DossierResponse deposer(DepotCandidature demande) {
        var u=courant.exigerCandidat();
        var a=annonces.verrouillerParId(demande.annonceId()).orElseThrow(this::introuvable);
        var bien=annonces.verrouillerBien(a.getBien().getId()).orElseThrow(this::introuvable);
        courant.verifierAgent(a.getAgent());
        if(a.getStatut()!=StatutAnnonce.PUBLIEE || !bien.isActif() ||
                annonces.compterIndisponibilites(bien.getId(),a.getDateDisponibilite())>0 ||
                !affectations.existsByBien_IdAndAgent_IdAndActifTrue(bien.getId(),a.getAgent().getId()))
            throw new ConflitMetierException("Cette annonce ne reçoit plus de candidatures.");
        if(dossiers.existsByAnnonce_IdAndCandidat_Id(a.getId(),u.getId()))
            throw new ConflitMetierException("Un dossier existe déjà pour cette annonce et ce candidat.");
        var c=new Candidature(); c.setCandidat(u); c.setAnnonce(a); c.setDateDepot(LocalDateTime.now());
        noter(c,demande.commentaire());
        dossiers.save(c);
        outbox.enregistrer("CANDIDATURE",c.getId(),a.getId(),null,c.getStatut());
        return DossierResponse.depuis(c);
    }

    @Transactional
    public DossierResponse decider(Long id,DecisionCandidature decision) {
        courant.exigerAgent();
        var c=autoriser(id,true);
        var avant=c.getStatut();
        var suite=decision.statut();
        boolean valide=avant==StatutCandidature.SOUMISE && suite==StatutCandidature.EN_ETUDE
                || avant==StatutCandidature.EN_ETUDE && (suite==StatutCandidature.ACCEPTEE || suite==StatutCandidature.REFUSEE);
        if(!valide) throw new ConflitMetierException("Cette transition de dossier est impossible.");
        c.setStatut(suite); noter(c,decision.commentaire());
        outbox.enregistrer("CANDIDATURE",id,c.getAnnonce().getId(),avant,suite);
        return DossierResponse.depuis(c);
    }

    private void noter(Candidature c,String commentaire) {
        if(commentaire!=null && commentaire.length()>2000) throw new IllegalArgumentException("Commentaire trop long.");
        String ligne=LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))+" · "+c.getStatut();
        if(commentaire!=null && !commentaire.isBlank()) ligne+=" — "+commentaire.strip();
        c.setCommentaire(c.getCommentaire()==null ? ligne : c.getCommentaire()+"\n"+ligne);
    }
    private ResourceNotFoundException introuvable(){return new ResourceNotFoundException("Dossier ou annonce introuvable.");}
}
