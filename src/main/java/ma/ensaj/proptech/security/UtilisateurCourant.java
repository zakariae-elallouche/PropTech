package ma.ensaj.proptech.security;

import java.util.Locale;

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

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UtilisateurCourant {

    private final UtilisateurRepository utilisateurRepository;
    private final IdentiteExterneRepository identiteExterneRepository;

    public Utilisateur get() {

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

        Utilisateur utilisateur;

        if (authentication.getPrincipal() instanceof OidcUser oidcUser) {

            utilisateur = identiteExterneRepository
                .findByIssuerAndSubject(
                    oidcUser.getIssuer().toString(),
                    oidcUser.getSubject()
                )
                .map(identite -> identite.getUtilisateur())
                .orElseThrow(() -> new AccessDeniedException(
                    "Identité externe introuvable"
                ));

        } else {

            String email = authentication.getName()
                .trim()
                .toLowerCase(Locale.ROOT);

            utilisateur = utilisateurRepository
                .findByEmail(email)
                .orElseThrow(() -> new AccessDeniedException(
                    "Utilisateur introuvable"
                ));
        }

        if (!utilisateur.isActif()) {
            throw new AccessDeniedException(
                "Compte désactivé"
            );
        }

        return utilisateur;
    }
}