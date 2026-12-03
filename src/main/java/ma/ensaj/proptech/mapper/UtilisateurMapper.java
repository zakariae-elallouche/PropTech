package ma.ensaj.proptech.mapper;

import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import org.springframework.stereotype.Component;

@Component
public class UtilisateurMapper {

    public UtilisateurResponse toResponse(
            Utilisateur utilisateur) {

        return new UtilisateurResponse(
            utilisateur.getId(),
            utilisateur.getEmail(),
            utilisateur.isActif(),
            utilisateur.getRole().getNom()
        );
    }
}