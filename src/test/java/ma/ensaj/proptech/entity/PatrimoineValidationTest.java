package ma.ensaj.proptech.entity;

import jakarta.validation.*;
import org.junit.jupiter.api.*;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;

class PatrimoineValidationTest {
    private final ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
    private final Validator validator = factory.getValidator();
    @AfterEach void fermer() { factory.close(); }

    // Deliberately independent of F2/F3 fixtures so this test travels with the F1 lot.
    private Utilisateur utilisateur(Long id, String nomRole) {
        var role = new Role(); role.setNom(nomRole);
        var u = new Utilisateur(); u.setId(id); u.setEmail("owner@example.com"); u.setRole(role); return u;
    }
    private Bien bien() {
        var b = new Bien(); b.setReference("TEST-3"); b.setProprietaire(utilisateur(4L, "PROPRIETAIRE"));
        b.setAdresse("Studio"); b.setVille("El Jadida"); b.setType("APPARTEMENT");
        b.setSurface(new java.math.BigDecimal("86.00")); return b;
    }

    @Test void bienObligatoireEtSurfacePositive() {
        assertFalse(validator.validate(new Bien()).isEmpty());
        assertTrue(validator.validate(bien()).isEmpty());
        var b = bien(); b.setSurface(java.math.BigDecimal.ZERO); assertFalse(validator.validate(b).isEmpty());
    }
    @Test void indisponibilitePeutEtreOuverteOuSurUnJour() {
        var d = new Disponibilite(); d.setBien(bien()); d.setDebut(LocalDate.of(2027, 1, 1)); d.setMotif("Travaux");
        assertTrue(validator.validate(d).isEmpty());
        d.setFin(d.getDebut()); assertTrue(validator.validate(d).isEmpty());
        d.setFin(d.getDebut().minusDays(1)); assertFalse(validator.validate(d).isEmpty());
        d.setFin(null); d.setMotif(" "); assertFalse(validator.validate(d).isEmpty());
    }
    @Test void documentExigeUnSeulContexteEtMetadonneesPrivees() {
        var d = new Document(); d.setAuteur(utilisateur(7L, "AGENT")); d.setContexte(ContexteDocument.BIEN);
        d.setBien(bien()); d.setNomOriginal("dossier.pdf"); d.setCleStockage("private/test/opaque-id");
        d.setTypeContenu("application/pdf"); d.setCreeLe(LocalDateTime.now());
        assertTrue(validator.validate(d).isEmpty());
        d.setCandidatureId(1L); assertFalse(validator.validate(d).isEmpty());
        d.setBien(null); d.setContexte(ContexteDocument.CANDIDATURE); assertTrue(validator.validate(d).isEmpty());
        d.setCandidatureId(null); assertFalse(validator.validate(d).isEmpty());
        d.setCandidatureId(0L); assertFalse(validator.validate(d).isEmpty());
    }
    @Test void equipementExigeBienNomEtat() {
        var e = new Equipement(); assertFalse(validator.validate(e).isEmpty());
        e.setBien(bien()); e.setNom("Climatisation"); e.setEtat("BON"); assertTrue(validator.validate(e).isEmpty());
    }
}
