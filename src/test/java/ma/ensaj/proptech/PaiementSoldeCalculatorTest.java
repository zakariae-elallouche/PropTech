package ma.ensaj.proptech;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.PaiementInvalideException;
import ma.ensaj.proptech.service.PaiementSoldeCalculator;
import ma.ensaj.proptech.service.PaiementSoldeCalculator.PaiementExistant;

class PaiementSoldeCalculatorTest {

    private final PaiementSoldeCalculator calculator = new PaiementSoldeCalculator();

    @Test
    void devraitIgnorerLesPaiementsDeclaresEtRefusesDansLeSolde() {
        BigDecimal montantEcheance = new BigDecimal("4800.00");
        List<PaiementExistant> paiements = List.of(
            new PaiementExistant(new BigDecimal("3000.00"), StatutPaiement.DECLARE),
            new PaiementExistant(new BigDecimal("1800.00"), StatutPaiement.REFUSE)
        );

        assertEquals(new BigDecimal("0.00"), calculator.calculerTotalConfirme(paiements));
        assertEquals(new BigDecimal("4800.00"), calculator.calculerSoldeRestant(montantEcheance, paiements));
        assertFalse(calculator.estSoldee(montantEcheance, paiements));
    }

    @Test
    void devraitCalculerSoldeAvecPaiementsPartielsConfirmes() {
        BigDecimal montantEcheance = new BigDecimal("4800.00");
        List<PaiementExistant> apresPremier = List.of(
            new PaiementExistant(new BigDecimal("3000.00"), StatutPaiement.CONFIRME),
            new PaiementExistant(new BigDecimal("1800.00"), StatutPaiement.DECLARE)
        );

        assertEquals(new BigDecimal("3000.00"), calculator.calculerTotalConfirme(apresPremier));
        assertEquals(new BigDecimal("1800.00"), calculator.calculerSoldeRestant(montantEcheance, apresPremier));
        assertFalse(calculator.estSoldee(montantEcheance, apresPremier));

        List<PaiementExistant> apresSolde = List.of(
            new PaiementExistant(new BigDecimal("3000.00"), StatutPaiement.CONFIRME),
            new PaiementExistant(new BigDecimal("1800.00"), StatutPaiement.CONFIRME)
        );

        assertEquals(new BigDecimal("0.00"), calculator.calculerSoldeRestant(montantEcheance, apresSolde));
        assertTrue(calculator.estSoldee(montantEcheance, apresSolde));
    }

    @Test
    void devraitDetecterCorrectementLeRetard() {
        LocalDate dateLimite = LocalDate.of(2026, 1, 5);
        BigDecimal montantEcheance = new BigDecimal("4800.00");
        List<PaiementExistant> nonConfirme = List.of(
            new PaiementExistant(new BigDecimal("4800.00"), StatutPaiement.DECLARE)
        );
        List<PaiementExistant> regle = List.of(
            new PaiementExistant(new BigDecimal("4800.00"), StatutPaiement.CONFIRME)
        );

        // Le jour même de la date limite : pas encore en retard
        assertFalse(calculator.estEnRetard(dateLimite, montantEcheance, nonConfirme, LocalDate.of(2026, 1, 5)));
        // Le lendemain avec un paiement seulement déclaré : en retard
        assertTrue(calculator.estEnRetard(dateLimite, montantEcheance, nonConfirme, LocalDate.of(2026, 1, 6)));
        // Le lendemain mais entièrement confirmé : pas en retard
        assertFalse(calculator.estEnRetard(dateLimite, montantEcheance, regle, LocalDate.of(2026, 1, 6)));
    }

    @Test
    void devraitValiderOuRefuserLeMontantDuPaiement() {
        BigDecimal soldeRestant = new BigDecimal("1800.00");

        assertDoesNotThrow(() -> calculator.validerMontantPaiement(new BigDecimal("1000.00"), soldeRestant));
        assertDoesNotThrow(() -> calculator.validerMontantPaiement(new BigDecimal("1800.00"), soldeRestant));

        assertThrows(PaiementInvalideException.class,
            () -> calculator.validerMontantPaiement(new BigDecimal("1800.01"), soldeRestant));
        assertThrows(PaiementInvalideException.class,
            () -> calculator.validerMontantPaiement(BigDecimal.ZERO, soldeRestant));
        assertThrows(PaiementInvalideException.class,
            () -> calculator.validerMontantPaiement(new BigDecimal("-50.00"), soldeRestant));
        assertThrows(PaiementInvalideException.class,
            () -> calculator.validerMontantPaiement(new BigDecimal("100.00"), BigDecimal.ZERO));
    }

    @Test
    void devraitGererIdempotenceEtRefusLorsDeLaConfirmation() {
        assertTrue(calculator.doitConfirmer(StatutPaiement.DECLARE));
        assertFalse(calculator.doitConfirmer(StatutPaiement.CONFIRME));

        assertThrows(PaiementInvalideException.class,
            () -> calculator.doitConfirmer(StatutPaiement.REFUSE));
        assertThrows(PaiementInvalideException.class,
            () -> calculator.doitConfirmer(null));
    }
}