package ma.ensaj.proptech.mapper;

import ma.ensaj.proptech.dto.response.CorrectionResponse;
import ma.ensaj.proptech.dto.response.IncidentResponse;
import ma.ensaj.proptech.dto.response.InterventionResponse;
import ma.ensaj.proptech.entity.CorrectionIntervention;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.Intervention;
import org.springframework.stereotype.Component;

@Component
public class MaintenanceMapper {

    public IncidentResponse toResponse(Incident incident) {

        return new IncidentResponse(
            incident.getId(),
            incident.getDescription(),
            incident.getCategorie(),
            incident.getPriorite(),
            incident.getStatut(),
            incident.getDateSignalement(),
            incident.getBien().getId(),
            incident.getBien().getReference(),
            incident.getLocataire().getEmail()
        );
    }

    public InterventionResponse toResponse(Intervention intervention) {

        return new InterventionResponse(
            intervention.getId(),
            intervention.getDescription(),
            intervention.getRapport(),
            intervention.getDateDebut(),
            intervention.getDateFin(),
            intervention.getCout(),
            intervention.getStatut(),
            intervention.getIncident().getId(),
            intervention.getPrestataire().getEmail()
        );
    }

    public CorrectionResponse toResponse(CorrectionIntervention correction) {

        return new CorrectionResponse(
            correction.getId(),
            correction.getMotif(),
            correction.getAnciennesValeurs(),
            correction.getNouvellesValeurs(),
            correction.getDateCorrection(),
            correction.getAuteur().getEmail()
        );
    }
}