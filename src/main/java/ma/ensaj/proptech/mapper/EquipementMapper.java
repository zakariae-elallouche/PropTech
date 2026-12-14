package ma.ensaj.proptech.mapper;

import org.springframework.stereotype.Component;

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Equipement;

import ma.ensaj.proptech.dto.request.EquipementCreateRequest;
import ma.ensaj.proptech.dto.request.EquipementUpdateRequest;
import ma.ensaj.proptech.dto.response.EquipementResponse;

@Component
public class EquipementMapper {

    // 1. Création d'une entité
    public Equipement toEntity(
            EquipementCreateRequest request,
            Bien bien) {

        Equipement equipement = new Equipement();

        equipement.setNom(request.nom());
        equipement.setEtat(request.etat());
        equipement.setBien(bien);

        return equipement;
    }


    // 2. Modification d'une entité existante
    public void updateEntity(
            EquipementUpdateRequest request,
            Equipement equipement) {

        equipement.setNom(request.nom());
        equipement.setEtat(request.etat());
    }


    // 3. Conversion vers un DTO Response
    public EquipementResponse toResponse(
            Equipement equipement) {

        return new EquipementResponse(
            equipement.getId(),
            equipement.getNom(),
            equipement.getEtat(),
            equipement.getBien().getId()
        );
    }
}