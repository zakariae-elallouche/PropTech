package ma.ensaj.proptech;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.exception.ConflitContratException;
import ma.ensaj.proptech.service.ContratChevauchementValidator;
import ma.ensaj.proptech.service.ContratChevauchementValidator.PeriodeExistante;

class ContratChevauchementValidatorTest {

    private final ContratChevauchementValidator validator = new ContratChevauchementValidator();

    @Test
    void devraitRefuserChevauchementAvecContratActif() {
        List<PeriodeExistante> existants = List.of(
            new PeriodeExistante(1L, StatutContrat.ACTIF, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        );

        assertThrows(
            ConflitContratException.class,
            () -> validator.verifierAbsenceConflit(
                LocalDate.of(2026, 6, 1),
                LocalDate.of(2027, 5, 31),
                null,
                existants
            )
        );
    }

    @Test
    void devraitRefuserChevauchementAvecContratSigneFutur() {
        List<PeriodeExistante> existants = List.of(
            new PeriodeExistante(2L, StatutContrat.SIGNE, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31))
        );

        assertThrows(
            ConflitContratException.class,
            () -> validator.verifierAbsenceConflit(
                LocalDate.of(2026, 7, 1),
                LocalDate.of(2027, 6, 30),
                null,
                existants
            )
        );
    }

    @Test
    void devraitRefuserSiLesDatesSeTouchentLeMemeJour() {
        assertTrue(validator.seChevauchent(
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            LocalDate.of(2026, 12, 31), LocalDate.of(2027, 12, 31)
        ));
    }

    @Test
    void devraitAutoriserPeriodesConsecutivesSansChevauchement() {
        List<PeriodeExistante> existants = List.of(
            new PeriodeExistante(1L, StatutContrat.ACTIF, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        );

        assertFalse(validator.seChevauchent(
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31)
        ));

        assertDoesNotThrow(() -> validator.verifierAbsenceConflit(
            LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 12, 31),
            null,
            existants
        ));
    }

    @Test
    void devraitIgnorerLesContratsNonBloquants() {
        List<PeriodeExistante> existants = List.of(
            new PeriodeExistante(1L, StatutContrat.BROUILLON, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)),
            new PeriodeExistante(2L, StatutContrat.VALIDE,    LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)),
            new PeriodeExistante(3L, StatutContrat.TERMINE,   LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)),
            new PeriodeExistante(4L, StatutContrat.RESILIE,   LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)),
            new PeriodeExistante(5L, StatutContrat.ANNULE,    LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        );

        assertDoesNotThrow(() -> validator.verifierAbsenceConflit(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            null,
            existants
        ));
    }

    @Test
    void devraitIgnorerLeContratEnCoursDeModification() {
        List<PeriodeExistante> existants = List.of(
            new PeriodeExistante(10L, StatutContrat.ACTIF, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        );

        assertDoesNotThrow(() -> validator.verifierAbsenceConflit(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2027, 6, 30),
            10L,
            existants
        ));
    }

    @Test
    void devraitRefuserDatesInvalidesOuNull() {
        assertThrows(
            IllegalArgumentException.class,
            () -> validator.validerPeriode(LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 1))
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> validator.validerPeriode(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 5, 1))
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> validator.validerPeriode(null, LocalDate.of(2026, 5, 1))
        );
    }
}