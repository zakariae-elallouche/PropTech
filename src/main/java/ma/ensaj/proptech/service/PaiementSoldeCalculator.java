package ma.ensaj.proptech.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Component;

import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.PaiementInvalideException;

@Component
public class PaiementSoldeCalculator {

    private static final BigDecimal ZERO_MONETAIRE = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    public record PaiementExistant(
        BigDecimal montant,
        StatutPaiement statut
    ) {}

    public BigDecimal calculerTotalConfirme(List<PaiementExistant> paiements) {
        if (paiements == null || paiements.isEmpty()) {
            return ZERO_MONETAIRE;
        }
        return paiements.stream()
                .filter(p -> p != null && p.statut() == StatutPaiement.CONFIRME && p.montant() != null)
                .map(PaiementExistant::montant)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal calculerSoldeRestant(BigDecimal montantEcheance, List<PaiementExistant> paiements) {
        if (montantEcheance == null || montantEcheance.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le montant de l'échéance doit être strictement positif.");
        }
        BigDecimal totalConfirme = calculerTotalConfirme(paiements);
        return montantEcheance.subtract(totalConfirme).setScale(2, RoundingMode.HALF_UP);
    }

    public boolean estSoldee(BigDecimal montantEcheance, List<PaiementExistant> paiements) {
        return calculerSoldeRestant(montantEcheance, paiements).compareTo(BigDecimal.ZERO) == 0;
    }

    public boolean estEnRetard(
            LocalDate dateLimite,
            BigDecimal montantEcheance,
            List<PaiementExistant> paiements,
            LocalDate dateReference) {

        if (dateLimite == null || dateReference == null) {
            throw new IllegalArgumentException("La date limite et la date de référence sont obligatoires.");
        }
        BigDecimal soldeRestant = calculerSoldeRestant(montantEcheance, paiements);
        return dateReference.isAfter(dateLimite) && soldeRestant.compareTo(BigDecimal.ZERO) > 0;
    }

    public void validerMontantPaiement(BigDecimal montantPaiement, BigDecimal soldeRestant) {
        if (montantPaiement == null || montantPaiement.compareTo(BigDecimal.ZERO) <= 0) {
            throw new PaiementInvalideException("Le montant du paiement doit être strictement positif.");
        }
        if (soldeRestant == null || soldeRestant.compareTo(BigDecimal.ZERO) <= 0) {
            throw new PaiementInvalideException("Cette échéance est déjà entièrement réglée.");
        }
        if (montantPaiement.compareTo(soldeRestant) > 0) {
            throw new PaiementInvalideException(
                "Le montant du paiement (" + montantPaiement.setScale(2, RoundingMode.HALF_UP)
                    + ") dépasse le solde restant (" + soldeRestant.setScale(2, RoundingMode.HALF_UP) + ")."
            );
        }
    }

    /**
     * Retourne true si le paiement doit passer à CONFIRME,
     * false s'il est déjà CONFIRME (traitement idempotent),
     * et lève une exception s'il est REFUSE ou null.
     */
    public boolean doitConfirmer(StatutPaiement statutActuel) {
        if (statutActuel == null) {
            throw new PaiementInvalideException("Le statut du paiement est obligatoire.");
        }
        if (statutActuel == StatutPaiement.DECLARE) {
            return true;
        }
        if (statutActuel == StatutPaiement.CONFIRME) {
            return false;
        }
        throw new PaiementInvalideException("Impossible de confirmer un paiement déjà refusé.");
    }
}