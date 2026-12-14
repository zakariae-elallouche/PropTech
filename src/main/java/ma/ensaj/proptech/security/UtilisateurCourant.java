package ma.ensaj.proptech.security;

import java.util.Locale;
import java.util.Set;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.IdentiteExterneRepository;

/** Resolves the existing authenticated principal; does not implement authentication. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UtilisateurCourant {

    private final UtilisateurRepository utilisateurRepository;
    private final IdentiteExterneRepository identiteExterneRepository;

    public Utilisateur get() {
        Utilisateur utilisateur = utilisateurAuthentifie();

        if (!utilisateur.isActif()) {
            throw new AccessDeniedException(
                "Compte désactivé"
            );
        }

        return utilisateur;
    }

    public Utilisateur exigerAgent() {
        var utilisateur = utilisateurAuthentifie();
        verifierAgent(utilisateur);
        return utilisateur;
    }

    public void exigerLecteurCatalogue() {
        exigerParticipantVisites();
    }

    public Utilisateur exigerParticipantVisites() {
        var u = utilisateurAuthentifie();
        if (!u.isActif() || u.getRole() == null || !Set.of("AGENT", "CANDIDAT").contains(u.getRole().getNom())) {
            throw new AccessDeniedException("Accès réservé aux candidats et agents actifs.");
        }
        return u;
    }

    public Utilisateur exigerCandidat() {
        var u = exigerParticipantVisites();
        if (!"CANDIDAT".equals(u.getRole().getNom())) {
            throw new AccessDeniedException("Accès réservé au candidat.");
        }
        return u;
    }

    public void verifierAgent(Utilisateur utilisateur) {
        if (utilisateur == null || !utilisateur.isActif() || utilisateur.getRole() == null
                || !"AGENT".equals(utilisateur.getRole().getNom())) {
            throw new AccessDeniedException("Accès réservé aux agents actifs.");
        }
    }

    private Utilisateur utilisateurAuthentifie() {
        Authentication authentication =
            SecurityContextHolder.getContext()
                .getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {

            throw new AccessDeniedException(
                "Utilisateur non authentifié"
            );
        }

        if (authentication.getPrincipal() instanceof OidcUser oidcUser) {
            // Never bind an OIDC session to another account solely by email.
            return identiteExterneRepository
                .findByIssuerAndSubject(
                    oidcUser.getIssuer().toString(),
                    oidcUser.getSubject()
                )
                .map(identite -> identite.getUtilisateur())
                .orElseThrow(() -> new AccessDeniedException(
                    "Identité externe introuvable"
                ));
        }

        String email = authentication.getName()
            .trim()
            .toLowerCase(Locale.ROOT);

        return utilisateurRepository
            .findByEmail(email)
            .orElseThrow(() -> new AccessDeniedException(
                "Utilisateur introuvable"
            ));
    }
}
