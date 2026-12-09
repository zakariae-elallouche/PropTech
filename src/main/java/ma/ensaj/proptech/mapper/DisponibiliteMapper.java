package ma.ensaj.proptech.mapper;

import org.springframework.stereotype.Component;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Disponibilite;
import ma.ensaj.proptech.dto.request.DisponibiliteCreateRequest;
import ma.ensaj.proptech.dto.request.DisponibiliteUpdateRequest;
import ma.ensaj.proptech.dto.response.DisponibiliteResponse;

@Component
public class DisponibiliteMapper {

    public Disponibilite toEntity(DisponibiliteCreateRequest request, Bien bien) {
        Disponibilite disponibilite = new Disponibilite();
        disponibilite.setBien(bien);
        disponibilite.setDebut(request.debut());
        disponibilite.setFin(request.fin());
        disponibilite.setMotif(request.motif());
        disponibilite.setBloquante(request.bloquante());
        return disponibilite;
    }

    public void updateEntity(DisponibiliteUpdateRequest request, Disponibilite disponibilite) {
        disponibilite.setDebut(request.debut());
        disponibilite.setFin(request.fin());
        disponibilite.setMotif(request.motif());
        disponibilite.setBloquante(request.bloquante());
    }

    public DisponibiliteResponse toResponse(Disponibilite disponibilite) {
        return new DisponibiliteResponse(
            disponibilite.getId(), disponibilite.getBien().getId(),
            disponibilite.getDebut(), disponibilite.getFin(),
            disponibilite.getMotif(), disponibilite.isBloquante()
        );
    }
}
