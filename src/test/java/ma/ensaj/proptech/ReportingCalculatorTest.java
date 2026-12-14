package ma.ensaj.proptech;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.dto.response.IndicateursResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.service.PaiementSoldeCalculator;
import ma.ensaj.proptech.service.ReportingCalculator;

class ReportingCalculatorTest {

    private static final LocalDate DEBUT = LocalDate.of(2026, 1, 1);
    private static final LocalDate FIN = LocalDate.of(2026, 12, 31);
    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 12, 12);

    private final ReportingCalculator calculateur =
        new ReportingCalculator(new PaiementSoldeCalculator());


    private Bien bien(long id, String reference) {
        Bien bien = new Bien();
        bien.setId(id);
        bien.setReference(reference);
        bien.setAdresse("Adresse " + reference);
        return bien;
    }

    private Echeance echeance(long id, Bien bien, String periode,
                              String montant, LocalDate dateLimite) {
        Contrat contrat = new Contrat();
        contrat.setBien(bien);

        Echeance echeance = new Echeance();
        echeance.setId(id);
        echeance.setContrat(contrat);
        echeance.setPeriode(periode);
        echeance.setMontant(new BigDecimal(montant));
        echeance.setDateLimite(dateLimite);
        return echeance;
    }

    private Paiement paiement(Echeance echeance, String montant,
                              StatutPaiement statut) {
        Paiement paiement = new Paiement();
        paiement.setEcheance(echeance);
        paiement.setMontant(new BigDecimal(montant));
        paiement.setStatut(statut);
        return paiement;
    }

    private Intervention intervention(Bien bien, String statut,
                                      String cout, LocalDate dateFin) {
        Incident incident = new Incident();
        incident.setBien(bien);

        Intervention intervention = new Intervention();
        intervention.setIncident(incident);
        intervention.setStatut(statut);
        intervention.setCout(cout == null ? null : new BigDecimal(cout));
        intervention.setDateFin(dateFin);
        return intervention;
    }

    private IndicateursResponse calculer(
            List<Bien> biens, List<Echeance> echeances,
            List<Paiement> paiements, Set<Long> occupes,
            List<Intervention> interventions) {

        return calculateur.calculer(biens, echeances, paiements, occupes,
            interventions, DEBUT, FIN, AUJOURDHUI);
    }


    @Test
    void uneEcheanceCreeeNestPasUnPaiementRecu() {
        Bien b = bien(1, "B1");
        Echeance janvier = echeance(10, b, "2026-01", "3800.00",
            LocalDate.of(2026, 1, 5));

        IndicateursResponse r = calculer(List.of(b), List.of(janvier),
            List.of(), Set.of(1L), List.of());

        assertEquals(new BigDecimal("3800.00"), r.loyersAttendus());
        assertEquals(new BigDecimal("0.00"), r.revenusConfirmes());
    }

    @Test
    void seulsLesPaiementsConfirmesCompteDansLesRevenus() {
        Bien b = bien(1, "B1");
        Echeance janvier = echeance(10, b, "2026-01", "3800.00",
            LocalDate.of(2026, 1, 5));
        Echeance fevrier = echeance(11, b, "2026-02", "3800.00",
            LocalDate.of(2026, 2, 5));

        List<Paiement> paiements = List.of(
            paiement(janvier, "3800.00", StatutPaiement.CONFIRME),
            paiement(fevrier, "3800.00", StatutPaiement.DECLARE));

        IndicateursResponse r = calculer(List.of(b),
            List.of(janvier, fevrier), paiements, Set.of(1L), List.of());

        assertEquals(new BigDecimal("7600.00"), r.loyersAttendus());
        assertEquals(new BigDecimal("3800.00"), r.revenusConfirmes());
        // fevrier est depassee et seulement declaree : c'est un impaye
        assertEquals(new BigDecimal("3800.00"), r.impayes());
        assertEquals(1, r.echeancesEnRetard());
    }

    @Test
    void uneEcheanceNonEncoreDepasseeNestPasUnImpaye() {
        Bien b = bien(1, "B1");
        Echeance futur = echeance(10, b, "2027-01", "3800.00",
            LocalDate.of(2027, 1, 5));

        IndicateursResponse r = calculateur.calculer(List.of(b),
            List.of(futur), List.of(), Set.of(1L), List.of(),
            DEBUT, LocalDate.of(2027, 12, 31), AUJOURDHUI);

        assertEquals(new BigDecimal("0.00"), r.impayes());
        assertEquals(0, r.echeancesEnRetard());
    }

    @Test
    void unPaiementPartielLaisseLeSoldeEnImpaye() {
        Bien b = bien(1, "B1");
        Echeance mars = echeance(10, b, "2026-03", "3800.00",
            LocalDate.of(2026, 3, 5));

        IndicateursResponse r = calculer(List.of(b), List.of(mars),
            List.of(paiement(mars, "1000.00", StatutPaiement.CONFIRME)),
            Set.of(1L), List.of());

        assertEquals(new BigDecimal("1000.00"), r.revenusConfirmes());
        assertEquals(new BigDecimal("2800.00"), r.impayes());
    }

    @Test
    void calculeLOccupationEtLaVacance() {
        Bien occupe = bien(1, "B1");
        Bien vacant = bien(2, "B2");

        IndicateursResponse r = calculer(List.of(occupe, vacant),
            List.of(), List.of(), Set.of(1L), List.of());

        assertEquals(2, r.nbBiens());
        assertEquals(1, r.nbBiensOccupes());
        assertEquals(1, r.nbBiensVacants());
        assertEquals(50, r.tauxOccupationPct());
        assertEquals(50, r.tauxVacancePct());
        assertTrue(r.biens().get(0).occupe());
        assertFalse(r.biens().get(1).occupe());
    }

    @Test
    void sansBienLeTauxDOccupationEstZero() {
        IndicateursResponse r = calculer(List.of(), List.of(), List.of(),
            Set.of(), List.of());

        assertEquals(0, r.tauxOccupationPct());
        assertEquals(0, r.tauxVacancePct());
        assertEquals(0, r.pctRevenus());
    }

    @Test
    void neCompteLeCoutQueDesInterventionsTermineesDansLaPeriode() {
        Bien b = bien(1, "B1");

        List<Intervention> interventions = List.of(
            intervention(b, Intervention.CLOTUREE, "400.00",
                LocalDate.of(2026, 6, 10)),
            intervention(b, Intervention.TERMINEE, "100.00",
                LocalDate.of(2026, 7, 1)),
            intervention(b, Intervention.EN_COURS, "999.00", null),
            intervention(b, Intervention.CLOTUREE, "50.00",
                LocalDate.of(2025, 12, 31)));

        IndicateursResponse r = calculer(List.of(b), List.of(), List.of(),
            Set.of(1L), interventions);

        assertEquals(4, r.nbInterventions());
        assertEquals(2, r.nbInterventionsCloturees());
        assertEquals(new BigDecimal("500.00"), r.coutInterventions());
        assertEquals(new BigDecimal("-500.00"), r.resultatNet());
        assertEquals(new BigDecimal("500.00"),
            r.biens().get(0).coutInterventions());
    }

    @Test
    void calculeResultatNetEtSeriesMensuelles() {
        Bien b = bien(1, "B1");
        Echeance janvier = echeance(10, b, "2026-01", "3800.00",
            LocalDate.of(2026, 1, 5));
        Echeance fevrier = echeance(11, b, "2026-02", "3800.00",
            LocalDate.of(2026, 2, 5));

        List<Paiement> paiements = List.of(
            paiement(janvier, "3800.00", StatutPaiement.CONFIRME));
        List<Intervention> interventions = List.of(
            intervention(b, Intervention.CLOTUREE, "600.00",
                LocalDate.of(2026, 1, 15)));

        IndicateursResponse r = calculateur.calculer(
            List.of(b),
            List.of(janvier, fevrier),
            paiements,
            Set.of(1L),
            interventions,
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 2, 28),
            AUJOURDHUI);

        assertEquals(new BigDecimal("3200.00"), r.resultatNet());
        assertEquals(2, r.seriesMensuelles().size());
        assertEquals("2026-01", r.seriesMensuelles().get(0).mois());
        assertEquals(new BigDecimal("3800.00"), r.seriesMensuelles().get(0).revenusConfirmes());
        assertEquals(new BigDecimal("600.00"), r.seriesMensuelles().get(0).coutInterventions());
        assertEquals("2026-02", r.seriesMensuelles().get(1).mois());
        assertEquals(new BigDecimal("3800.00"), r.seriesMensuelles().get(1).impayes());
    }
}
