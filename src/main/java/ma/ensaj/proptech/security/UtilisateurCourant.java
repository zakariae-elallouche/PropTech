package ma.ensaj.proptech.security;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.repository.jpa.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

/** Resolves the existing authenticated principal; does not implement authentication. */
@Component @RequiredArgsConstructor
public class UtilisateurCourant {
    private final UtilisateurRepository utilisateurs;
    private final IdentiteExterneRepository identites;

    @Transactional(readOnly = true)
    public Utilisateur exigerAgent() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authentification requise.");
        }
        Utilisateur utilisateur;
        if (auth.getPrincipal() instanceof OidcUser oidc) {
            // Never bind an OIDC session to another account solely by email.
            utilisateur = identites.findByIssuerAndSubject(oidc.getIssuer().toString(), oidc.getSubject())
                    .map(i -> i.getUtilisateur()).orElseThrow(() -> new AccessDeniedException("Identité inconnue."));
        } else {
            utilisateur = utilisateurs.findByEmail(auth.getName().trim().toLowerCase(Locale.ROOT))
                    .orElseThrow(() -> new AccessDeniedException("Compte inconnu."));
        }
        verifierAgent(utilisateur);
        return utilisateur;
    }

    public void verifierAgent(Utilisateur utilisateur) {
        if (utilisateur == null || !utilisateur.isActif() || utilisateur.getRole() == null
                || !"AGENT".equals(utilisateur.getRole().getNom())) {
            throw new AccessDeniedException("Accès réservé aux agents actifs.");
        }
    }
}
