package ma.ensaj.proptech.mapper;

import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Disponibilite;
import ma.ensaj.proptech.dto.request.DisponibiliteCreateRequest;
import ma.ensaj.proptech.dto.request.DisponibiliteUpdateRequest;
import ma.ensaj.proptech.dto.response.DisponibiliteResponse;
import static org.junit.jupiter.api.Assertions.*;

class DisponibiliteMapperTest {
    private final DisponibiliteMapper mapper = new DisponibiliteMapper();
    private Bien bien;
    private Disponibilite disponibilite;
    private LocalDate debut;
    private LocalDate fin;

    @BeforeEach
    void setUp() {
        debut = LocalDate.of(2026, 12, 10);
        fin = LocalDate.of(2026, 12, 20);
        bien = new Bien();
        bien.setId(10L);
        disponibilite = new Disponibilite();
        disponibilite.setId(5L);
        disponibilite.setBien(bien);
        disponibilite.setDebut(debut);
        disponibilite.setFin(fin);
        disponibilite.setMotif("Travaux");
        disponibilite.setBloquante(true);
    }

    @Test
    void shouldMapToEntity() {
        Disponibilite result = mapper.toEntity(
            new DisponibiliteCreateRequest(debut, fin, "Travaux", true), bien);
        assertNull(result.getId());
        assertSame(bien, result.getBien());
        assertEquals(debut, result.getDebut());
        assertEquals(fin, result.getFin());
        assertEquals("Travaux", result.getMotif());
        assertTrue(result.isBloquante());
    }

    @Test
    void shouldUpdateEntity() {
        mapper.updateEntity(new DisponibiliteUpdateRequest(
            debut.plusDays(2), null, "Maintenance", false), disponibilite);
        assertEquals(5L, disponibilite.getId());
        assertSame(bien, disponibilite.getBien());
        assertEquals(debut.plusDays(2), disponibilite.getDebut());
        assertNull(disponibilite.getFin());
        assertEquals("Maintenance", disponibilite.getMotif());
        assertFalse(disponibilite.isBloquante());
    }

    @Test
    void shouldMapToResponse() {
        DisponibiliteResponse result = mapper.toResponse(disponibilite);
        assertEquals(5L, result.id());
        assertEquals(10L, result.bienId());
        assertEquals(debut, result.debut());
        assertEquals(fin, result.fin());
        assertEquals("Travaux", result.motif());
        assertTrue(result.bloquante());
    }
}
