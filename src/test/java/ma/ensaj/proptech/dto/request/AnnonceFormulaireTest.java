package ma.ensaj.proptech.dto.request;

import jakarta.validation.*;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

/** Scenarios preserved from 6863423. */
class AnnonceFormulaireTest {
    private static ValidatorFactory fabrique;
    @BeforeAll static void initialiser() { fabrique = Validation.buildDefaultValidatorFactory(); }
    @AfterAll static void fermer() { fabrique.close(); }
    private Set<String> champsInvalides(AnnonceFormulaire f) {
        return fabrique.getValidator().validate(f).stream().map(e -> e.getPropertyPath().toString()).collect(Collectors.toSet());
    }
    @Test void bienEtTitreSuffisent() {
        var f = new AnnonceFormulaire(); f.setTitre("  ");
        assertEquals(Set.of("titre", "bienId"), champsInvalides(f));
        f.setBienId(3L); f.setTitre("Studio"); assertTrue(champsInvalides(f).isEmpty());
    }
    @Test void verifieLesBornesEtLaPrecision() {
        var f = new AnnonceFormulaire(); f.setBienId(0L); f.setTitre("a".repeat(256));
        f.setLoyer(BigDecimal.ZERO); f.setCharges(new BigDecimal("-1"));
        assertEquals(Set.of("bienId", "titre", "loyer", "charges"), champsInvalides(f));
        f.setBienId(3L); f.setTitre("  " + "a".repeat(255) + "  ");
        f.setLoyer(new BigDecimal("10000000000")); f.setCharges(new BigDecimal("0.001"));
        assertEquals(Set.of("loyer", "charges"), champsInvalides(f));
        f.setLoyer(new BigDecimal("9999999999.99")); f.setCharges(BigDecimal.ZERO);
        assertTrue(champsInvalides(f).isEmpty());
    }
    @Test void limiteLesConditions() {
        var f = ma.ensaj.proptech.testsupport.MetierFixtures.formulaire(); f.setConditions("a".repeat(10001));
        assertEquals(Set.of("conditions"), champsInvalides(f));
    }
}
