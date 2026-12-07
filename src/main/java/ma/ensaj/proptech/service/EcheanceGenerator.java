package ma.ensaj.proptech.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

@Component
public class EcheanceGenerator {

    private static final int JOUR_MIN = 1;
    private static final int JOUR_MAX = 28;

    public record EcheanceCalculee(
        String periode,
        LocalDate dateLimite,
        BigDecimal montant
    ) {}

    public void validerParametres(
            LocalDate dateDebut,
            LocalDate dateFin,
            BigDecimal loyer,
            BigDecimal charges,
            int jourEcheance) {

        if (dateDebut == null || dateFin == null) {
            throw new IllegalArgumentException("Les dates de début et de fin sont obligatoires.");
        }
        if (!dateDebut.isBefore(dateFin)) {
            throw new IllegalArgumentException("La date de début doit être strictement antérieure à la date de fin.");
        }
        if (dateDebut.getDayOfMonth() != 1 || !dateFin.equals(YearMonth.from(dateFin).atEndOfMonth())) {
            throw new IllegalArgumentException(
                "Le contrat doit couvrir des mois calendaires complets (du 1er au dernier jour du mois)."
            );
        }
        if (loyer == null || loyer.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le loyer mensuel doit être strictement positif.");
        }
        if (charges == null || charges.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Les charges mensuelles ne peuvent pas être négatives.");
        }
        if (jourEcheance < JOUR_MIN || jourEcheance > JOUR_MAX) {
            throw new IllegalArgumentException("Le jour d'échéance doit être compris entre 1 et 28.");
        }
    }

    public List<EcheanceCalculee> genererEcheances(
            LocalDate dateDebut,
            LocalDate dateFin,
            BigDecimal loyer,
            BigDecimal charges,
            int jourEcheance) {
        return genererEcheances(dateDebut, dateFin, loyer, charges, jourEcheance, Set.of());
    }

    public List<EcheanceCalculee> genererEcheances(
            LocalDate dateDebut,
            LocalDate dateFin,
            BigDecimal loyer,
            BigDecimal charges,
            int jourEcheance,
            Set<String> periodesExistantes) {

        validerParametres(dateDebut, dateFin, loyer, charges, jourEcheance);

        Set<String> existantes = (periodesExistantes == null) ? Set.of() : periodesExistantes;
        BigDecimal montantMensuel = loyer.add(charges).setScale(2, RoundingMode.HALF_UP);

        YearMonth courant = YearMonth.from(dateDebut);
        YearMonth finMois = YearMonth.from(dateFin);

        List<EcheanceCalculee> resultat = new ArrayList<>();
        while (!courant.isAfter(finMois)) {
            String periode = courant.toString(); // format "YYYY-MM", ex: "2026-01"
            if (!existantes.contains(periode)) {
                resultat.add(new EcheanceCalculee(
                    periode,
                    courant.atDay(jourEcheance),
                    montantMensuel
                ));
            }
            courant = courant.plusMonths(1);
        }
        return resultat;
    }

    public boolean estModifiableParAvenant(
            String periode,
            LocalDate dateEffet,
            boolean aDesPaiements) {

        if (periode == null || dateEffet == null) {
            throw new IllegalArgumentException("La période et la date d'effet sont obligatoires.");
        }
        if (aDesPaiements) {
            return false;
        }
        YearMonth moisEcheance = YearMonth.parse(periode);
        YearMonth moisEffet = YearMonth.from(dateEffet);
        return !moisEcheance.isBefore(moisEffet);
    }
}