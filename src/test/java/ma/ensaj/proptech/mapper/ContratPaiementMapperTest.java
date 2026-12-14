package ma.ensaj.proptech.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.dto.response.EcheanceResponse;
import ma.ensaj.proptech.dto.response.JournalAuditResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.JournalAudit;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.VersionContrat;
import ma.ensaj.proptech.service.PaiementSoldeCalculator;

class ContratPaiementMapperTest {

    private final ContratMapper contratMapper = new ContratMapper();
    private final PaiementMapper paiementMapper = new PaiementMapper(new PaiementSoldeCalculator());

    @Test
    void devraitMapperContratVersionEtAuditSansExposerDeSecrets() {
        Bien bien = new Bien();
        bien.setId(10L);
        bien.setReference("BIEN-010");

        Utilisateur locataire = new Utilisateur();
        locataire.setId(2L);
        locataire.setEmail("locataire@proptech.ma");
        locataire.setPasswordHash("$2a$10$secretHashNeJamaisExposer");

        Utilisateur gestionnaire = new Utilisateur();
        gestionnaire.setId(3L);
        gestionnaire.setEmail("gestionnaire@proptech.ma");

        Contrat contrat = new Contrat();
        contrat.setId(100L);
        contrat.setReference("CTR-2026-001");
        contrat.setStatut(StatutContrat.BROUILLON);
        contrat.setBien(bien);
        contrat.setLocataire(locataire);
        contrat.setGestionnaire(gestionnaire);
        contrat.setCreeLe(LocalDateTime.of(2026, 1, 1, 10, 0));

        VersionContrat version = new VersionContrat();
        version.setId(200L);
        version.setContrat(contrat);
        version.setNumero(1);
        version.setDateDebut(LocalDate.of(2026, 2, 1));
        version.setDateFin(LocalDate.of(2027, 1, 31));
        version.setLoyer(new BigDecimal("4500.00"));
        version.setCharges(new BigDecimal("300.00"));
        version.setJourEcheance(5);
        version.setStatut(StatutVersionContrat.VALIDEE);
        version.setDateEffet(LocalDate.of(2026, 2, 1));
        version.setAuteur(gestionnaire);
        version.setMotif("Création initiale");
        version.setCreeLe(LocalDateTime.of(2026, 1, 1, 10, 0));

        ContratResponse response = contratMapper.toResponse(contrat, version);

        assertEquals(100L, response.id());
        assertEquals("CTR-2026-001", response.reference());
        assertEquals("BIEN-010", response.bienReference());
        assertEquals("locataire@proptech.ma", response.locataireEmail());
        assertEquals("gestionnaire@proptech.ma", response.gestionnaireEmail());
        assertEquals(1, response.versionCourante().numero());
        assertEquals(new BigDecimal("4500.00"), response.versionCourante().loyer());

        JournalAudit audit = new JournalAudit();
        audit.setId(300L);
        audit.setContrat(contrat);
        audit.setAuteur(gestionnaire);
        audit.setAction("CREATION_CONTRAT");
        audit.setDateAction(LocalDateTime.of(2026, 1, 1, 10, 0));
        audit.setDetails("Version 1 créée");

        JournalAuditResponse auditResponse = contratMapper.toAuditResponse(audit);
        assertEquals("CREATION_CONTRAT", auditResponse.action());
        assertEquals("gestionnaire@proptech.ma", auditResponse.auteurEmail());
    }

    @Test
    void devraitCalculerSoldeEtRetardUniquementAvecPaiementsConfirmes() {
        Contrat contrat = new Contrat();
        contrat.setId(100L);
        contrat.setReference("CTR-2026-001");

        Echeance echeance = new Echeance();
        echeance.setId(50L);
        echeance.setContrat(contrat);
        echeance.setPeriode("2026-02");
        echeance.setMontant(new BigDecimal("4800.00"));
        echeance.setDateLimite(LocalDate.of(2026, 2, 5));

        Paiement confirme = new Paiement();
        confirme.setId(1L);
        confirme.setEcheance(echeance);
        confirme.setMontant(new BigDecimal("3000.00"));
        confirme.setStatut(StatutPaiement.CONFIRME);
        confirme.setDateVersement(LocalDateTime.of(2026, 2, 2, 9, 0));

        Paiement declare = new Paiement();
        declare.setId(2L);
        declare.setEcheance(echeance);
        declare.setMontant(new BigDecimal("1800.00"));
        declare.setStatut(StatutPaiement.DECLARE);
        declare.setDateVersement(LocalDateTime.of(2026, 2, 4, 9, 0));

        Paiement refuse = new Paiement();
        refuse.setId(3L);
        refuse.setEcheance(echeance);
        refuse.setMontant(new BigDecimal("1800.00"));
        refuse.setStatut(StatutPaiement.REFUSE);
        refuse.setDateVersement(LocalDateTime.of(2026, 2, 4, 10, 0));

        EcheanceResponse response = paiementMapper.toEcheanceResponse(
            echeance,
            List.of(confirme, declare, refuse),
            LocalDate.of(2026, 2, 10)
        );

        assertEquals(new BigDecimal("3000.00"), response.totalConfirme());
        assertEquals(new BigDecimal("1800.00"), response.soldeRestant());
        assertFalse(response.soldee());
        assertTrue(response.enRetard());
        assertEquals(3, response.paiements().size());
    }
}