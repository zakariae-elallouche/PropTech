package ma.ensaj.proptech.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.IndicateursResponse;
import ma.ensaj.proptech.dto.response.IndicateursResponse.LigneBien;
import ma.ensaj.proptech.dto.response.IndicateursResponse.SerieMensuelle;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.service.PaiementSoldeCalculator.PaiementExistant;
import org.springframework.stereotype.Component;

/**
 * Calcul des indicateurs F7. Aucune dependance a la base : le service lui
 * fournit les donnees deja filtrees selon les droits de l'utilisateur.
 *
 * Regles (cahier des charges) :
 * - une echeance creee n'est pas un paiement recu : seuls les paiements
 *   CONFIRME comptent dans les revenus ;
 * - un impaye est le solde restant d'une echeance dont la date limite est
 *   depassee.
 */
@Component
@RequiredArgsConstructor
public class ReportingCalculator {

    private static final BigDecimal ZERO =
        BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final long MAX_MOIS_CONTINUS = 24L;

    private final PaiementSoldeCalculator soldeCalculator;

    private static final class Cumul {
        BigDecimal attendu = ZERO;
        BigDecimal confirme = ZERO;
        BigDecimal impaye = ZERO;
        BigDecimal cout = ZERO;
    }

    public IndicateursResponse calculer(
            List<Bien> biens,
            List<Echeance> echeances,
            List<Paiement> paiements,
            Set<Long> biensOccupes,
            List<Intervention> interventions,
            LocalDate debut,
            LocalDate fin,
            LocalDate aujourdhui) {

        return calculer(biens, echeances, paiements, paiements, biensOccupes,
                interventions, debut, fin, aujourdhui);
    }

    public IndicateursResponse calculer(
            List<Bien> biens,
            List<Echeance> echeances,
            List<Paiement> paiementsPourEcheances,
            List<Paiement> paiementsConfirmesPeriode,
            Set<Long> biensOccupes,
            List<Intervention> interventions,
            LocalDate debut,
            LocalDate fin,
            LocalDate aujourdhui) {

        Map<Long, Cumul> parBien = new LinkedHashMap<>();
        for (Bien bien : biens) {
            parBien.put(bien.getId(), new Cumul());
        }

        Map<String, Cumul> parMois = initialiserMois(debut, fin);

        // Paiements regroupes par echeance
        Map<Long, List<PaiementExistant>> paiementsParEcheance = new HashMap<>();
        for (Paiement p : paiementsPourEcheances) {
            paiementsParEcheance
                .computeIfAbsent(p.getEcheance().getId(), k -> new ArrayList<>())
                .add(new PaiementExistant(p.getMontant(), p.getStatut()));
        }

        BigDecimal attendu = ZERO;
        BigDecimal confirme = ZERO;
        BigDecimal impayes = ZERO;
        long enRetard = 0;

        for (Echeance e : echeances) {

            List<PaiementExistant> existants =
                paiementsParEcheance.getOrDefault(e.getId(), List.of());

            BigDecimal impaye = ZERO;

            if (soldeCalculator.estEnRetard(
                    e.getDateLimite(), e.getMontant(), existants, aujourdhui)) {
                impaye = soldeCalculator.calculerSoldeRestant(
                    e.getMontant(), existants);
                enRetard++;
            }

            attendu = attendu.add(e.getMontant());
            impayes = impayes.add(impaye);

            Cumul cumul = parBien.get(e.getContrat().getBien().getId());
            if (cumul != null) {
                cumul.attendu = cumul.attendu.add(e.getMontant());
                cumul.impaye = cumul.impaye.add(impaye);
            }

            String mois = e.getPeriode() != null && !e.getPeriode().isBlank()
                ? e.getPeriode()
                : YearMonth.from(e.getDateLimite()).toString();
            Cumul cumulMois = parMois.computeIfAbsent(mois, k -> new Cumul());
            cumulMois.attendu = cumulMois.attendu.add(e.getMontant());
            cumulMois.impaye = cumulMois.impaye.add(impaye);
        }

        // Cash income is grouped by confirmation date, independent of the due month.
        for (Paiement paiement : paiementsConfirmesPeriode) {
            if (paiement.getStatut() != ma.ensaj.proptech.entity.StatutPaiement.CONFIRME
                    || paiement.getMontant() == null
                    || paiement.getEcheance() == null
                    || paiement.getEcheance().getContrat() == null
                    || paiement.getEcheance().getContrat().getBien() == null) {
                continue;
            }
            LocalDate dateRevenu = paiement.getDateConfirmation() != null
                    ? paiement.getDateConfirmation().toLocalDate()
                    : paiement.getDateVersement() != null
                        ? paiement.getDateVersement().toLocalDate()
                        : paiement.getEcheance().getDateLimite();
            if (dateRevenu == null || dateRevenu.isBefore(debut) || dateRevenu.isAfter(fin)) {
                continue;
            }
            BigDecimal montant = paiement.getMontant();
            confirme = confirme.add(montant);
            Cumul cumulBien = parBien.get(paiement.getEcheance().getContrat().getBien().getId());
            if (cumulBien != null) {
                cumulBien.confirme = cumulBien.confirme.add(montant);
            }
            String moisConfirmation = YearMonth.from(dateRevenu).toString();
            Cumul cumulMois = parMois.computeIfAbsent(moisConfirmation, k -> new Cumul());
            cumulMois.confirme = cumulMois.confirme.add(montant);
        }

        // Interventions
        long nbInterventions = 0;
        long nbCloturees = 0;
        BigDecimal cout = ZERO;

        // Les volumes sont globaux; seuls les couts sont limites a la periode.
        for (Intervention i : interventions) {
            nbInterventions++;

            if (Intervention.CLOTUREE.equals(i.getStatut())) {
                nbCloturees++;
            }

            if (coutComptabilise(i, debut, fin)) {

                cout = cout.add(i.getCout());

                Cumul cumul = parBien.get(i.getIncident().getBien().getId());
                if (cumul != null) {
                    cumul.cout = cumul.cout.add(i.getCout());
                }

                String mois = YearMonth.from(i.getDateFin()).toString();
                Cumul cumulMois = parMois.computeIfAbsent(mois, k -> new Cumul());
                cumulMois.cout = cumulMois.cout.add(i.getCout());
            }
        }

        // Occupation et vacance
        int nbBiens = biens.size();
        int nbOccupes = 0;
        List<LigneBien> lignes = new ArrayList<>();

        for (Bien bien : biens) {

            boolean occupe = biensOccupes.contains(bien.getId());
            if (occupe) {
                nbOccupes++;
            }

            Cumul c = parBien.get(bien.getId());

            lignes.add(new LigneBien(
                bien.getReference(),
                bien.getAdresse(),
                occupe,
                arrondi(c.attendu),
                arrondi(c.confirme),
                arrondi(c.impaye),
                arrondi(c.cout)));
        }

        int tauxOccupation = nbBiens == 0
            ? 0
            : Math.round(100f * nbOccupes / nbBiens);
        int tauxVacance = nbBiens == 0 ? 0 : 100 - tauxOccupation;

        BigDecimal resultatNet = arrondi(confirme.subtract(cout));

        List<SerieMensuelle> series = parMois.entrySet().stream()
            .map(entry -> new SerieMensuelle(
                entry.getKey(),
                arrondi(entry.getValue().attendu),
                arrondi(entry.getValue().confirme),
                arrondi(entry.getValue().impaye),
                arrondi(entry.getValue().cout)))
            .toList();

        return new IndicateursResponse(
            debut, fin, aujourdhui,
            arrondi(attendu), arrondi(confirme), arrondi(impayes), enRetard, resultatNet,
            nbBiens, nbOccupes, nbBiens - nbOccupes, tauxOccupation, tauxVacance,
            nbInterventions, nbCloturees, arrondi(cout),
            lignes, series);
    }


    private Map<String, Cumul> initialiserMois(LocalDate debut, LocalDate fin) {
        Map<String, Cumul> parMois = new TreeMap<>();
        if (debut == null || fin == null || debut.isAfter(fin)) {
            return parMois;
        }
        YearMonth start = YearMonth.from(debut);
        YearMonth end = YearMonth.from(fin);
        long nbMois = ChronoUnit.MONTHS.between(start, end) + 1;
        if (nbMois <= MAX_MOIS_CONTINUS) {
            YearMonth courant = start;
            while (!courant.isAfter(end)) {
                parMois.put(courant.toString(), new Cumul());
                courant = courant.plusMonths(1);
            }
        }
        return parMois;
    }


    // Le cout compte quand l'intervention est terminee ou cloturee et que sa
    // date de fin tombe dans la periode.
    private boolean coutComptabilise(
            Intervention i, LocalDate debut, LocalDate fin) {

        boolean terminee = Intervention.TERMINEE.equals(i.getStatut())
                        || Intervention.CLOTUREE.equals(i.getStatut());

        return terminee
            && i.getCout() != null
            && i.getDateFin() != null
            && !i.getDateFin().isBefore(debut)
            && !i.getDateFin().isAfter(fin);
    }


    private BigDecimal arrondi(BigDecimal valeur) {
        return valeur.setScale(2, RoundingMode.HALF_UP);
    }
}
