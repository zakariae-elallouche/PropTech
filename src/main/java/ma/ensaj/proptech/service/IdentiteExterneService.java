package ma.ensaj.proptech.service;

import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.repository.jpa.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class IdentiteExterneService {

    private final IdentiteExterneRepository
        identiteExterneRepository;

    private final UtilisateurRepository
        utilisateurRepository;

    private final RoleRepository roleRepository;

    @Transactional
    public String authenticate(
            String issuer,
            String subject,
            String email,
            boolean emailVerified) {

        if (!emailVerified || email == null || email.isBlank()) {
            throw new OAuth2AuthenticationException(
                new OAuth2Error("email_not_verified")
            );
        }

        Optional<IdentiteExterne> existingIdentity =
            identiteExterneRepository
                .findByIssuerAndSubject(issuer, subject);

        // Identite externe deja enregistree
        if (existingIdentity.isPresent()) {

            Utilisateur utilisateur =
                existingIdentity.get().getUtilisateur();

            if (!utilisateur.isActif()) {
                throw new OAuth2AuthenticationException(
                    new OAuth2Error("account_disabled")
                );
            }

            return utilisateur.getRole().getNom();
        }

        String normalizedEmail =
            email.trim().toLowerCase(Locale.ROOT);

        // Ne pas associer automatiquement un compte existant
        if (utilisateurRepository.existsByEmail(normalizedEmail)) {
            throw new OAuth2AuthenticationException(
                new OAuth2Error("account_link_required")
            );
        }

        Role role = roleRepository
            .findByNom("CANDIDAT")
            .orElseThrow(() ->
                new IllegalStateException("Role introuvable")
            );

        // Creation du compte PropTech
        Utilisateur utilisateur = new Utilisateur();

        utilisateur.setEmail(normalizedEmail);
        utilisateur.setPasswordHash(null);
        utilisateur.setActif(true);
        utilisateur.setRole(role);

        utilisateurRepository.save(utilisateur);

        // Association avec Google
        IdentiteExterne identite = new IdentiteExterne();

        identite.setIssuer(issuer);
        identite.setSubject(subject);
        identite.setUtilisateur(utilisateur);

        identiteExterneRepository.save(identite);

        return role.getNom();
    }
}