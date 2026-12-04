package ma.ensaj.proptech.dto;

import jakarta.validation.Validation;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreneauAgentFormulaireTest {
    @ParameterizedTest
    @CsvSource({",0,debut", "0,,fin", "0,0,periodeOrdonnee", "30,0,periodeOrdonnee", "0,30,"})
    void valideLesDates(Integer debut, Integer fin, String erreur) {
        var base = LocalDateTime.of(2027, 1, 5, 10, 0);
        var formulaire = new CreneauAgentFormulaire();
        formulaire.setDebut(debut == null ? null : base.plusMinutes(debut));
        formulaire.setFin(fin == null ? null : base.plusMinutes(fin));
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var champs = factory.getValidator().validate(formulaire).stream()
                    .map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
            assertEquals(erreur == null ? Set.of() : Set.of(erreur), champs);
        }
    }
}
