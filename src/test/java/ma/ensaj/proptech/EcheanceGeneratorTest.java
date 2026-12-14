package ma.ensaj.proptech;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.service.EcheanceGenerator;
import ma.ensaj.proptech.service.EcheanceGenerator.EcheanceCalculee;

class EcheanceGeneratorTest {

    private final EcheanceGenerator generator = new EcheanceGenerator();

    @Test
    void devraitGenerer12EcheancesPourUnContratDe12Mois() {
        List<EcheanceCalculee> echeances = generator.genererEcheances(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            new BigDecimal("4500"),
            new BigDecimal("300"),
            5
        );

        assertEquals(12, echeances.size());

        EcheanceCalculee premiere = echeances.get(0);
        assertEquals("2026-01", premiere.periode());
        assertEquals(LocalDate.of(2026, 1, 5), premiere.dateLimite());
        assertEquals(new BigDecimal("4800.00"), premiere.montant());

        EcheanceCalculee derniere = echeances.get(11);
        assertEquals("2026-12", derniere.periode());
        assertEquals(LocalDate.of(2026, 12, 5), derniere.dateLimite());
        assertEquals(new BigDecimal("4800.00"), derniere.montant());
    }

    @Test
    void devraitGererLePassageAnneeEtAnneeBissextile() {
        List<EcheanceCalculee> echeances = generator.genererEcheances(
            LocalDate.of(2027, 3, 1),
            LocalDate.of(2028, 2, 29),
            new BigDecimal("5000.00"),
            BigDecimal.ZERO,
            28
        );

        assertEquals(12, echeances.size());
        assertEquals("2027-03", echeances.get(0).periode());
        assertEquals("2028-02", echeances.get(11).periode());
        assertEquals(LocalDate.of(2028, 2, 28), echeances.get(11).dateLimite());
        assertEquals(new BigDecimal("5000.00"), echeances.get(11).montant());
    }

    @Test
    void devraitEviterLesDoublonsEnCasDeRelance() {
        Set<String> dejaGenerees = Set.of("2026-01", "2026-02", "2026-03");

        List<EcheanceCalculee> manquantes = generator.genererEcheances(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            new BigDecimal("4500"),
            new BigDecimal("300"),
            5,
            dejaGenerees
        );

        assertEquals(9, manquantes.size());
        assertEquals("2026-04", manquantes.get(0).periode());
        assertEquals("2026-12", manquantes.get(8).periode());

        Set<String> toutesLes12 = Set.of(
            "2026-01", "2026-02", "2026-03", "2026-04", "2026-05", "2026-06",
            "2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12"
        );
        List<EcheanceCalculee> apresRelance = generator.genererEcheances(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            new BigDecimal("4500"),
            new BigDecimal("300"),
            5,
            toutesLes12
        );
        assertTrue(apresRelance.isEmpty());
    }

    @Test
    void devraitRefuserMontantsOuJourEcheanceInvalides() {
        LocalDate debut = LocalDate.of(2026, 1, 1);
        LocalDate fin = LocalDate.of(2026, 12, 31);

        assertThrows(IllegalArgumentException.class,
            () -> generator.genererEcheances(debut, fin, BigDecimal.ZERO, new BigDecimal("300"), 5));
        assertThrows(IllegalArgumentException.class,
            () -> generator.genererEcheances(debut, fin, new BigDecimal("-100"), new BigDecimal("300"), 5));
        assertThrows(IllegalArgumentException.class,
            () -> generator.genererEcheances(debut, fin, new BigDecimal("4500"), new BigDecimal("-1"), 5));
        assertThrows(IllegalArgumentException.class,
            () -> generator.genererEcheances(debut, fin, new BigDecimal("4500"), new BigDecimal("300"), 0));
        assertThrows(IllegalArgumentException.class,
            () -> generator.genererEcheances(debut, fin, new BigDecimal("4500"), new BigDecimal("300"), 29));
    }

    @Test
    void devraitRefuserDatesNeCouvrantPasDesMoisComplets() {
        assertThrows(IllegalArgumentException.class, () -> generator.genererEcheances(
            LocalDate.of(2026, 1, 15),
            LocalDate.of(2026, 12, 31),
            new BigDecimal("4500"),
            new BigDecimal("300"),
            5
        ));
        assertThrows(IllegalArgumentException.class, () -> generator.genererEcheances(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 15),
            new BigDecimal("4500"),
            new BigDecimal("300"),
            5
        ));
    }

    @Test
    void devraitProtegerEcheancesHistoriquesEtPayeesLorsDunAvenant() {
        LocalDate dateEffet = LocalDate.of(2026, 6, 1);

        assertFalse(generator.estModifiableParAvenant("2026-05", dateEffet, false));
        assertFalse(generator.estModifiableParAvenant("2026-06", dateEffet, true));
        assertTrue(generator.estModifiableParAvenant("2026-06", dateEffet, false));
        assertTrue(generator.estModifiableParAvenant("2026-07", dateEffet, false));
    }
}