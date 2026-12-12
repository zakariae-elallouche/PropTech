package ma.ensaj.proptech;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.exception.TransitionStatutInvalideException;
import ma.ensaj.proptech.service.ContratTransitionValidator;

class ContratTransitionValidatorTest {

    private final ContratTransitionValidator validator = new ContratTransitionValidator();

    @Test
    void devraitAutoriserLeCycleDeVieNominal() {
        assertDoesNotThrow(() -> validator.validerTransition(StatutContrat.BROUILLON, StatutContrat.VALIDE));
        assertDoesNotThrow(() -> validator.validerTransition(StatutContrat.VALIDE, StatutContrat.SIGNE));
        assertDoesNotThrow(() -> validator.validerTransition(StatutContrat.SIGNE, StatutContrat.ACTIF));
        assertDoesNotThrow(() -> validator.validerTransition(StatutContrat.ACTIF, StatutContrat.TERMINE));
        assertDoesNotThrow(() -> validator.validerTransition(StatutContrat.ACTIF, StatutContrat.RESILIE));
    }

    @Test
    void devraitAutoriserAnnulationAvantActivation() {
        assertTrue(validator.isTransitionAutorisee(StatutContrat.BROUILLON, StatutContrat.ANNULE));
        assertTrue(validator.isTransitionAutorisee(StatutContrat.VALIDE, StatutContrat.ANNULE));
        assertTrue(validator.isTransitionAutorisee(StatutContrat.SIGNE, StatutContrat.ANNULE));
    }

    @Test
    void devraitRefuserAnnulationApresActivation() {
        assertThrows(
            TransitionStatutInvalideException.class,
            () -> validator.validerTransition(StatutContrat.ACTIF, StatutContrat.ANNULE)
        );
    }

    @Test
    void devraitRefuserSautEtapeOuRetourArriere() {
        assertThrows(
            TransitionStatutInvalideException.class,
            () -> validator.validerTransition(StatutContrat.BROUILLON, StatutContrat.ACTIF)
        );
        assertThrows(
            TransitionStatutInvalideException.class,
            () -> validator.validerTransition(StatutContrat.SIGNE, StatutContrat.BROUILLON)
        );
    }

    @Test
    void devraitRefuserTouteTransitionDepuisUnEtatTerminal() {
        assertFalse(validator.isTransitionAutorisee(StatutContrat.TERMINE, StatutContrat.ACTIF));
        assertFalse(validator.isTransitionAutorisee(StatutContrat.RESILIE, StatutContrat.ACTIF));
        assertFalse(validator.isTransitionAutorisee(StatutContrat.ANNULE, StatutContrat.BROUILLON));
    }

    @Test
    void devraitRefuserStatutNull() {
        assertThrows(
            TransitionStatutInvalideException.class,
            () -> validator.validerTransition(null, StatutContrat.VALIDE)
        );
        assertThrows(
            TransitionStatutInvalideException.class,
            () -> validator.validerTransition(StatutContrat.BROUILLON, null)
        );
    }
}