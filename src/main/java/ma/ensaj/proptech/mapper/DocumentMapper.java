package ma.ensaj.proptech.mapper;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.springframework.stereotype.Component;

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Document;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.ContexteDocument;
import ma.ensaj.proptech.dto.response.DocumentResponse;

@Component
public class DocumentMapper {

    // 1. Création d'un document immobilier
    public Document toEntity(
            Bien bien,
            Utilisateur auteur,
            String nomOriginal,
            String cleStockage,
            String typeContenu,
            Long tailleOctets) {

        Document document = new Document();

        document.setBien(bien);
        document.setAuteur(auteur);
        document.setContexte(ContexteDocument.BIEN);
        document.setCandidatureId(null);

        document.setNomOriginal(nomOriginal);
        document.setCleStockage(cleStockage);
        document.setTypeContenu(typeContenu);
        document.setTailleOctets(tailleOctets);
        document.setCreeLe(LocalDateTime.now(ZoneOffset.UTC));

        return document;
    }

    // 2. Conversion vers DTO Response
    public DocumentResponse toResponse(Document document) {
        Long bienId = document.getBien().getId();

        String downloadUrl =
            "/api/biens/" + bienId
            + "/documents/" + document.getId()
            + "/download";

        return new DocumentResponse(
            document.getId(),
            bienId,
            document.getAuteur().getId(),
            document.getAuteur().getEmail(),
            document.getNomOriginal(),
            document.getTypeContenu(),
            document.getTailleOctets(),
            document.getCreeLe(),
            downloadUrl
        );
    }
}
