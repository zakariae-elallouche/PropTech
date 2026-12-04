package ma.ensaj.proptech.dto;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

class AnnonceFormulaireTest {
    private static ValidatorFactory fabrique;

    @BeforeAll
    static void initialiser() {
        fabrique = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void fermer() {
        fabrique.close();
    }

    private Set<String> champsInvalides(AnnonceFormulaire saisie) {
        return fabrique.getValidator().validate(saisie).stream()
                .map(erreur -> erreur.getPropertyPath().toString()).collect(Collectors.toSet());
    }

    @Test
    void bienEtTitreSuffisent() {
        var saisie = new AnnonceFormulaire();
        saisie.setTitre("  ");
        assertEquals(Set.of("titre", "bienId"), champsInvalides(saisie));
        saisie.setBienId(3L);
        saisie.setTitre("Studio");
        assertTrue(champsInvalides(saisie).isEmpty());
    }

    @Test
    void verifieLesBornesEtLaPrecision() {
        var saisie = new AnnonceFormulaire();
        saisie.setBienId(0L);
        saisie.setTitre("a".repeat(256));
        saisie.setLoyer(BigDecimal.ZERO);
        saisie.setCharges(new BigDecimal("-1"));
        assertEquals(Set.of("bienId", "titre", "loyer", "charges"), champsInvalides(saisie));
        saisie.setBienId(3L);
        saisie.setTitre("  " + "a".repeat(255) + "  ");
        saisie.setLoyer(new BigDecimal("10000000000"));
        saisie.setCharges(new BigDecimal("0.001"));
        assertEquals(Set.of("loyer", "charges"), champsInvalides(saisie));
        saisie.setLoyer(new BigDecimal("9999999999.99"));
        saisie.setCharges(BigDecimal.ZERO);
        assertTrue(champsInvalides(saisie).isEmpty());
    }
}
