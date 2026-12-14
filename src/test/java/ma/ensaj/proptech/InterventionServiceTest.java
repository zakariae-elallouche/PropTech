package ma.ensaj.proptech;

import ma.ensaj.proptech.document.RapportTechnique;
import ma.ensaj.proptech.dto.response.InterventionResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.CorrectionIntervention;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.StatutOutbox;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.mapper.MaintenanceMapper;
import ma.ensaj.proptech.mapper.UtilisateurMapper;
import ma.ensaj.proptech.repository.jpa.CorrectionInterventionRepository;
import ma.ensaj.proptech.repository.jpa.IncidentRepository;
import ma.ensaj.proptech.repository.jpa.InterventionRepository;
import ma.ensaj.proptech.repository.jpa.OutboxEventRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.service.InterventionService;
import ma.ensaj.proptech.service.MaintenanceAcces;
import ma.ensaj.proptech.service.MaintenanceOutboxService;
import ma.ensaj.proptech.service.RapportTechniqueService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InterventionServiceTest {

    private InterventionRepository interventionRepository;
    private IncidentRepository incidentRepository;
    private CorrectionInterventionRepository correctionRepository;
    private UtilisateurRepository utilisateurRepository;
    private OutboxEventRepository outboxRepository;
    private RapportTechniqueService rapportTechniqueService;
    private InterventionService service;

    @BeforeEach
    void setUp() {
        interventionRepository = mock(InterventionRepository.class);
        incidentRepository = mock(IncidentRepository.class);
        correctionRepository = mock(CorrectionInterventionRepository.class);
        utilisateurRepository = mock(UtilisateurRepository.class);
        outboxRepository = mock(OutboxEventRepository.class);
        rapportTechniqueService = mock(RapportTechniqueService.class);

        MaintenanceOutboxService outboxService = new MaintenanceOutboxService(
                outboxRepository, JsonMapper.builder().build());

        service = new InterventionService(
                interventionRepository,
                incidentRepository,
                correctionRepository,
                utilisateurRepository,
                new MaintenanceAcces(utilisateurRepository),
                new MaintenanceMapper(),
                new UtilisateurMapper(),
                outboxService,
                rapportTechniqueService);
    }

    private Utilisateur compte(long id, String email, String role) {
        Utilisateur u = new Utilisateur();
        u.setId(id);
        u.setEmail(email);
        u.setActif(true);
        u.setRole(new Role(1L, role));
        when(utilisateurRepository.findById(id)).thenReturn(Optional.of(u));
        when(utilisateurRepository.findByEmail(email)).thenReturn(Optional.of(u));
        return u;
    }

    private Incident incident(long id, String statut) {
        Bien b = new Bien();
        b.setId(100L);
        b.setReference("BIEN-100");
        Utilisateur loc = new Utilisateur();
        loc.setId(2L);
        loc.setEmail("loc@test.ma");
        Incident inc = new Incident(
                id, "Panne chaudiere", "CHAUFFAGE", "URGENTE", statut,
                LocalDateTime.now(), b, loc);
        when(incidentRepository.findById(id)).thenReturn(Optional.of(inc));
        return inc;
    }

    private Intervention intervention(long id, Incident inc, Utilisateur prest, String statut) {
        Intervention i = new Intervention();
        i.setId(id);
        i.setIncident(inc);
        i.setPrestataire(prest);
        i.setStatut(statut);
        i.setDateDebut(LocalDate.of(2026, 6, 1));
        when(interventionRepository.findById(id)).thenReturn(Optional.of(i));
        return i;
    }

    @Test
    void affectationReouvreIncidentResoluEtRefusePrestataireInvalide() {
        compte(1L, "gest@test.ma", "GESTIONNAIRE");
        compte(20L, "prest@test.ma", "PRESTATAIRE");
        compte(21L, "loc@test.ma", "LOCATAIRE");
        Incident inc = incident(5L, Incident.RESOLU);

        when(interventionRepository.save(any(Intervention.class))).thenAnswer(inv -> {
            Intervention i = inv.getArgument(0);
            i.setId(77L);
            return i;
        });

        InterventionResponse res = service.affecter(5L, 20L, "Controle bruleur", "gest@test.ma");

        assertEquals(Intervention.AFFECTEE, res.statut());
        assertEquals(Incident.EN_COURS, inc.getStatut());

        assertThrows(IllegalArgumentException.class,
                () -> service.affecter(5L, 21L, "Test", "gest@test.ma"));
    }

    @Test
    void transitionsPrestataireEtEmissionOutboxVersMongoDB() {
        Utilisateur prest = compte(20L, "prest@test.ma", "PRESTATAIRE");
        compte(22L, "autre@test.ma", "PRESTATAIRE");
        Incident inc = incident(5L, Incident.EN_COURS);
        Intervention it = intervention(12L, inc, prest, Intervention.AFFECTEE);
        it.setDateDebut(null);

        // Un autre prestataire est refuse
        assertThrows(AccessDeniedException.class,
                () -> service.avancer(12L, "autre@test.ma", null, null, null, null));

        // AFFECTEE -> EN_COURS
        InterventionResponse enCours = service.avancer(
                12L, "prest@test.ma", LocalDate.of(2026, 6, 1), null, null, null);
        assertEquals(Intervention.EN_COURS, enCours.statut());
        assertEquals(LocalDate.of(2026, 6, 1), enCours.dateDebut());

        // EN_COURS -> TERMINEE sans rapport refuse
        assertThrows(IllegalArgumentException.class,
                () -> service.avancer(12L, "prest@test.ma", null,
                        LocalDate.of(2026, 6, 2), "   ", new BigDecimal("250.00")));

        // Date fin avant debut refusee
        assertThrows(IllegalArgumentException.class,
                () -> service.avancer(12L, "prest@test.ma", null,
                        LocalDate.of(2026, 5, 31), "Joint remplace", new BigDecimal("250.00")));

        when(outboxRepository.countByTypeAgregatAndAgregatId(OutboxEvent.AGREGAT_INTERVENTION, 12L))
                .thenReturn(0L);

        InterventionResponse terminee = service.avancer(
                12L, "prest@test.ma", null, LocalDate.of(2026, 6, 2),
                "Thermostat remplace", new BigDecimal("450.00"),
                "Purge circuit\nTest pression", "REF-TH-01, REF-J-02", null);

        assertEquals(Intervention.TERMINEE, terminee.statut());

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxRepository).save(captor.capture());
        OutboxEvent event = captor.getValue();
        assertEquals(OutboxEvent.TYPE_RAPPORT_SOUMIS, event.getTypeEvenement());
        assertEquals(StatutOutbox.PENDING, event.getStatut());
        assertTrue(event.getPayload().contains("Thermostat remplace"));
        assertTrue(event.getPayload().contains("Purge circuit"));
        assertTrue(event.getPayload().contains("REF-TH-01"));
    }

    @Test
    void clotureEtCorrectionTraceeRg03() {
        compte(1L, "gest@test.ma", "GESTIONNAIRE");
        Utilisateur prest = compte(20L, "prest@test.ma", "PRESTATAIRE");
        Incident inc = incident(5L, Incident.EN_COURS);
        Intervention it = intervention(12L, inc, prest, Intervention.TERMINEE);
        it.setDateFin(LocalDate.of(2026, 6, 2));
        it.setCout(new BigDecimal("450.00"));

        when(interventionRepository.countByIncidentIdAndStatutNot(5L, Intervention.CLOTUREE))
                .thenReturn(0L);

        InterventionResponse cloturee = service.cloturer(12L, "gest@test.ma");
        assertEquals(Intervention.CLOTUREE, cloturee.statut());
        assertEquals(Incident.RESOLU, inc.getStatut());

        // Modification directe par prestataire interdite apres cloture (RG03)
        assertThrows(IllegalStateException.class,
                () -> service.avancer(12L, "prest@test.ma", null, null, null, null));

        // Correction tracee avec mise a jour rapport MongoDB
        RapportTechnique precedent = new RapportTechnique(
                "int-12-v1", 12L, 1, "CHAUFFAGE", "Ancien texte",
                List.of("Verif"), List.of("P1"), Map.of(), 20L, "ev-1", LocalDateTime.now());
        when(rapportTechniqueService.dernierRapport(12L)).thenReturn(Optional.of(precedent));
        when(outboxRepository.countByTypeAgregatAndAgregatId(OutboxEvent.AGREGAT_INTERVENTION, 12L))
                .thenReturn(1L);

        service.corriger(12L, "gest@test.ma", "Erreur de saisie sur le cout et les observations",
                null, null, "Nouvelles observations corrigees", new BigDecimal("500.00"));

        assertEquals(new BigDecimal("500.00"), it.getCout());

        ArgumentCaptor<CorrectionIntervention> corrCaptor =
                ArgumentCaptor.forClass(CorrectionIntervention.class);
        verify(correctionRepository).save(corrCaptor.capture());
        assertTrue(corrCaptor.getValue().getAnciennesValeurs().contains("cout=450.00"));
        assertTrue(corrCaptor.getValue().getNouvellesValeurs().contains("cout=500.00"));
        assertTrue(corrCaptor.getValue().getNouvellesValeurs().contains("v2: Nouvelles observations corrigees"));

        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxRepository).save(outboxCaptor.capture());
        assertEquals(OutboxEvent.TYPE_RAPPORT_CORRIGE, outboxCaptor.getValue().getTypeEvenement());
        assertTrue(outboxCaptor.getValue().getPayload().contains("\"version\":2"));
    }

    @Test
    void detailResteDisponibleSiMongoIndisponibleEtExposeStatutOutbox() {
        compte(1L, "gest@test.ma", "GESTIONNAIRE");
        Utilisateur prest = compte(20L, "prest@test.ma", "PRESTATAIRE");
        Incident inc = incident(5L, Incident.EN_COURS);
        Intervention it = intervention(12L, inc, prest, Intervention.TERMINEE);
        it.setCout(new BigDecimal("200.00"));

        OutboxEvent failed = new OutboxEvent();
        failed.setId("ev-99");
        failed.setStatut(StatutOutbox.FAILED);
        failed.setTentatives(5);
        failed.setDerniereErreur("MongoTimeoutException");

        when(rapportTechniqueService.dernierRapport(12L)).thenReturn(Optional.empty());
        when(outboxRepository.findTopByTypeAgregatAndAgregatIdOrderByCreeLeDesc(
                OutboxEvent.AGREGAT_INTERVENTION, 12L)).thenReturn(Optional.of(failed));

        InterventionResponse detail = service.detail(12L, "gest@test.ma");

        assertNotNull(detail);
        assertNull(detail.rapportTechnique());
        assertEquals("FAILED", detail.syncStatut());
        assertEquals(5, detail.syncTentatives());
        assertEquals("MongoTimeoutException", detail.syncErreur());
    }
}
