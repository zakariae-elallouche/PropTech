package ma.ensaj.proptech.mapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Document;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.ContexteDocument;
import ma.ensaj.proptech.dto.response.DocumentResponse;
import static org.junit.jupiter.api.Assertions.*;

class DocumentMapperTest {
    private DocumentMapper mapper;
    private Bien bien;
    private Utilisateur auteur;

    @BeforeEach
    void setUp() {
        mapper = new DocumentMapper();
        bien = new Bien();
        bien.setId(10L);
        auteur = new Utilisateur();
        auteur.setId(3L);
        auteur.setEmail("gestionnaire@proptech.ma");
    }

    private Document createDocument() {
        Document document = mapper.toEntity(
            bien, auteur, "plan.pdf", "storage-key.pdf", "application/pdf", 1024L);
        document.setId(15L);
        return document;
    }

    @Test
    void shouldMapToEntity() {
        Document document = createDocument();
        assertSame(bien, document.getBien());
        assertSame(auteur, document.getAuteur());
        assertEquals("plan.pdf", document.getNomOriginal());
        assertEquals("storage-key.pdf", document.getCleStockage());
        assertEquals("application/pdf", document.getTypeContenu());
        assertEquals(1024L, document.getTailleOctets());
        assertNotNull(document.getCreeLe());
    }

    @Test
    void shouldAlwaysUseBienContext() {
        Document document = createDocument();
        assertEquals(ContexteDocument.BIEN, document.getContexte());
        assertNull(document.getCandidatureId());
    }

    @Test
    void shouldMapToResponse() {
        Document document = createDocument();
        DocumentResponse response = mapper.toResponse(document);
        assertEquals(15L, response.id());
        assertEquals(10L, response.bienId());
        assertEquals(3L, response.auteurId());
        assertEquals("gestionnaire@proptech.ma", response.auteurEmail());
        assertEquals("plan.pdf", response.nomOriginal());
        assertEquals("application/pdf", response.typeContenu());
        assertEquals(1024L, response.tailleOctets());
        assertEquals(document.getCreeLe(), response.creeLe());
        assertEquals("/api/biens/10/documents/15/download", response.downloadUrl());
    }
}
