package ma.ensaj.proptech.mapper;

import ma.ensaj.proptech.document.RapportTechnique;
import ma.ensaj.proptech.dto.response.CorrectionResponse;
import ma.ensaj.proptech.dto.response.IncidentResponse;
import ma.ensaj.proptech.dto.response.InterventionResponse;
import ma.ensaj.proptech.dto.response.RapportTechniqueResponse;
import ma.ensaj.proptech.entity.CorrectionIntervention;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.OutboxEvent;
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
            incident.getLocataire().getEmail(),
            incident.getBien().getType()
        );
    }

    public InterventionResponse toResponse(Intervention intervention) {
        return toResponse(intervention, null, null);
    }

    public InterventionResponse toResponse(
            Intervention intervention,
            RapportTechnique rapportTechnique,
            OutboxEvent outboxEvent) {

        RapportTechniqueResponse rapportDto = toResponse(rapportTechnique);

        return new InterventionResponse(
            intervention.getId(),
            intervention.getDescription(),
            rapportDto != null ? rapportDto.observations() : null,
            intervention.getDateDebut(),
            intervention.getDateFin(),
            intervention.getCout(),
            intervention.getStatut(),
            intervention.getIncident().getId(),
            intervention.getPrestataire().getEmail(),
            rapportDto,
            outboxEvent != null ? outboxEvent.getStatut().name() : "AUCUN",
            outboxEvent != null ? outboxEvent.getTentatives() : 0,
            outboxEvent != null ? outboxEvent.getDerniereErreur() : null,
            outboxEvent != null ? outboxEvent.getId() : null
        );
    }

    public RapportTechniqueResponse toResponse(RapportTechnique doc) {
        if (doc == null) {
            return null;
        }
        return new RapportTechniqueResponse(
            doc.getVersion(),
            doc.getCategorie(),
            doc.getObservations(),
            doc.getChecklist(),
            doc.getReferencesPieces(),
            doc.getDetailsCategorie(),
            doc.getUpdatedAt()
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
