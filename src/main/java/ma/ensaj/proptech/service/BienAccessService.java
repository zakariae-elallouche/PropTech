package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BienAccessService {

    private final UtilisateurCourant utilisateurCourant;

    private final AffectationAgentBienRepository
        affectationAgentBienRepository;


    public void verifierGestionnaire() {

        Utilisateur utilisateur = utilisateurCourant.get();

        if (!utilisateur.isActif() || !"GESTIONNAIRE".equals(
                utilisateur.getRole().getNom())) {

            throw new AccessDeniedException(
                "Cette opération nécessite le rôle GESTIONNAIRE"
            );
        }
    }


    public void verifierConsultation(Bien bien) {

        Utilisateur utilisateur = utilisateurCourant.get();

        String role = utilisateur.getRole().getNom();

        boolean autorise = switch (role) {

            case "GESTIONNAIRE" -> true;

            case "PROPRIETAIRE" ->
                bien.getProprietaire().getId()
                    .equals(utilisateur.getId());

            case "AGENT" ->
                affectationAgentBienRepository
                    .existsByBien_IdAndAgent_IdAndActifTrue(
                        bien.getId(),
                        utilisateur.getId()
                    );

            default -> false;
        };

        if (!autorise) {
            throw new AccessDeniedException(
                "Vous ne pouvez pas consulter ce bien"
            );
        }
    }


    public void verifierConsultationProprietaire(
            Long proprietaireId) {

        Utilisateur utilisateur = utilisateurCourant.get();

        String role = utilisateur.getRole().getNom();

        boolean autorise =
            "GESTIONNAIRE".equals(role)
            || (
                "PROPRIETAIRE".equals(role)
                && utilisateur.getId().equals(proprietaireId)
            );

        if (!autorise) {
            throw new AccessDeniedException(
                "Accès aux biens de ce propriétaire interdit"
            );
        }
    }
}
