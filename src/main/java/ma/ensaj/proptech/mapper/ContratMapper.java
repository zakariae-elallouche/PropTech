package ma.ensaj.proptech.mapper;

import org.springframework.stereotype.Component;

import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.dto.response.JournalAuditResponse;
import ma.ensaj.proptech.dto.response.VersionContratResponse;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.JournalAudit;
import ma.ensaj.proptech.entity.VersionContrat;

@Component
public class ContratMapper {

    public VersionContratResponse toVersionResponse(VersionContrat version) {
        if (version == null) {
            return null;
        }
        return new VersionContratResponse(
            version.getId(),
            version.getContrat().getId(),
            version.getNumero(),
            version.getDateDebut(),
            version.getDateFin(),
            version.getLoyer(),
            version.getCharges(),
            version.getJourEcheance(),
            version.getStatut(),
            version.getDateEffet(),
            version.getAuteur().getId(),
            version.getAuteur().getEmail(),
            version.getMotif(),
            version.getCreeLe()
        );
    }

    public ContratResponse toResponse(Contrat contrat, VersionContrat versionCourante) {
        return new ContratResponse(
            contrat.getId(),
            contrat.getReference(),
            contrat.getStatut(),
            contrat.getBien().getId(),
            contrat.getBien().getReference(),
            contrat.getLocataire().getId(),
            contrat.getLocataire().getEmail(),
            contrat.getGestionnaire().getId(),
            contrat.getGestionnaire().getEmail(),
            contrat.getCandidatureId(),
            contrat.getCreeLe(),
            toVersionResponse(versionCourante)
        );
    }

    public JournalAuditResponse toAuditResponse(JournalAudit audit) {
        return new JournalAuditResponse(
            audit.getId(),
            audit.getContrat().getId(),
            audit.getAuteur().getId(),
            audit.getAuteur().getEmail(),
            audit.getAction(),
            audit.getDateAction(),
            audit.getDetails()
        );
    }
}