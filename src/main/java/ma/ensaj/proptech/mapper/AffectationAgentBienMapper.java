package ma.ensaj.proptech.mapper;

import org.springframework.stereotype.Component;

import ma.ensaj.proptech.entity.AffectationAgentBien;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.dto.response.AffectationAgentBienResponse;

@Component
public class AffectationAgentBienMapper {

    // Création de l'entité
    public AffectationAgentBien toEntity(
            Bien bien,
            Utilisateur agent) {

        AffectationAgentBien affectation =
            new AffectationAgentBien();

        affectation.setBien(bien);
        affectation.setAgent(agent);
        affectation.setActif(true);

        return affectation;
    }


    // Conversion de l'entité en DTO Response
    public AffectationAgentBienResponse toResponse(
            AffectationAgentBien affectation) {

        return new AffectationAgentBienResponse(
            affectation.getId(),
            affectation.getBien().getId(),
            affectation.getBien().getReference(),
            affectation.getAgent().getId(),
            affectation.getAgent().getEmail(),
            affectation.isActif()
        );
    }
}