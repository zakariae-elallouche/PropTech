package ma.ensaj.proptech.mapper;

import org.springframework.stereotype.Component;

import ma.ensaj.proptech.dto.request.BienCreateRequest;
import ma.ensaj.proptech.dto.request.BienUpdateRequest;
import ma.ensaj.proptech.dto.response.BienResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Utilisateur;

@Component
public class BienMapper {

    // DTO vers Entity
    public Bien toEntity(
            BienCreateRequest request,
            Utilisateur proprietaire) {

        Bien bien = new Bien();

        bien.setReference(request.reference());
        bien.setAdresse(request.adresse());
        bien.setVille(request.ville());
        bien.setType(request.type());
        bien.setSurface(request.surface());
        bien.setProprietaire(proprietaire);
        bien.setActif(true);

        return bien;
    }

    // Mise à jour d'une entité existante
    public void updateEntity(
            BienUpdateRequest request,
            Bien bien) {

        bien.setAdresse(request.adresse());
        bien.setVille(request.ville());
        bien.setType(request.type());
        bien.setSurface(request.surface());
    }

    // Entity vers DTO
    public BienResponse toResponse(Bien bien) {

        return new BienResponse(
            bien.getId(),
            bien.getReference(),
            bien.getAdresse(),
            bien.getVille(),
            bien.getType(),
            bien.getSurface(),
            bien.getProprietaire().getId(),
            bien.isActif()
        );
    }
}