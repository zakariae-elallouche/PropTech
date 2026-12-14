package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;

/**
 * Controles d'acces communs aux services de maintenance (RG09).
 * Les roles sont lus en base a chaque appel, jamais depuis le client.
 */
@Component
@RequiredArgsConstructor
public class MaintenanceAcces {

    public static final String LOCATAIRE = "LOCATAIRE";
    public static final String GESTIONNAIRE = "GESTIONNAIRE";
    public static final String PRESTATAIRE = "PRESTATAIRE";

    private final UtilisateurRepository utilisateurRepository;

    public Utilisateur utilisateur(String email) {

        Utilisateur utilisateur = utilisateurRepository
                .findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() ->
                    new ResourceNotFoundException("Utilisateur introuvable"));

        if (!utilisateur.isActif()) {
            throw new AccessDeniedException("Compte desactive");
        }

        return utilisateur;
    }

    public Utilisateur exigerRole(String email, String... rolesAutorises) {

        Utilisateur utilisateur = utilisateur(email);

        if (!aRole(utilisateur, rolesAutorises)) {
            throw new AccessDeniedException("Acces refuse");
        }

        return utilisateur;
    }

    public boolean aRole(Utilisateur utilisateur, String... roles) {

        String role = utilisateur.getRole().getNom();

        return Arrays.asList(roles).contains(role);
    }
}