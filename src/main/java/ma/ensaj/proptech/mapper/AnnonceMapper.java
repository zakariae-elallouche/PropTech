package ma.ensaj.proptech.mapper;

import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.entity.*;
import org.springframework.stereotype.Component;

@Component
public class AnnonceMapper {
    public BienOptionResponse toOption(Bien bien) {
        return new BienOptionResponse(bien.getId(), bien.getReference(), bien.getAdresse(),
                bien.getVille(), bien.getType(), bien.getSurface());
    }

    public int calculerCompletude(Annonce annonce) {
        if (annonce == null) throw new IllegalArgumentException("Une annonce est nécessaire.");
        int score = 0;
        if (annonce.getBien() != null) score++;
        if (annonce.getTitre() != null && !annonce.getTitre().isBlank()) score++;
        if (annonce.getConditions() != null && !annonce.getConditions().isBlank()) score++;
        if (annonce.getLoyer() != null && annonce.getLoyer().signum() > 0) score++;
        if (annonce.getCharges() != null && annonce.getCharges().signum() >= 0) score++;
        if (annonce.getDateDisponibilite() != null) score++;
        return score;
    }

    public AnnonceResponse toResponse(Annonce annonce) {
        return new AnnonceResponse(annonce.getId(), annonce.getTitre(), annonce.getConditions(),
                annonce.getLoyer(), annonce.getCharges(), annonce.getDateDisponibilite(),
                annonce.getStatut(), toOption(annonce.getBien()), calculerCompletude(annonce));
    }

    public AnnonceFormulaire toFormulaire(AnnonceResponse annonce) {
        var formulaire = new AnnonceFormulaire();
        formulaire.setBienId(annonce.bien().id());
        formulaire.setTitre(annonce.titre());
        formulaire.setConditions(annonce.conditions());
        formulaire.setLoyer(annonce.loyer());
        formulaire.setCharges(annonce.charges());
        formulaire.setDateDisponibilite(annonce.dateDisponibilite());
        return formulaire;
    }
}
