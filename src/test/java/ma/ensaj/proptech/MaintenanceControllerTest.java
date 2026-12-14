package ma.ensaj.proptech;

import ma.ensaj.proptech.controller.IncidentController;
import ma.ensaj.proptech.controller.InterventionController;
import ma.ensaj.proptech.controller.MaintenanceExceptionHandler;
import ma.ensaj.proptech.dto.response.IncidentResponse;
import ma.ensaj.proptech.dto.response.InterventionResponse;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.service.IncidentService;
import ma.ensaj.proptech.service.InterventionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class MaintenanceControllerTest {

    private IncidentService incidentService;
    private InterventionService interventionService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        incidentService = mock(IncidentService.class);
        interventionService = mock(InterventionService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new IncidentController(incidentService, interventionService),
                        new InterventionController(interventionService))
                .setControllerAdvice(new MaintenanceExceptionHandler())
                .build();
    }

    @Test
    void gestionnaireVoitTousLesIncidentsEtRelanceSynchronisation() throws Exception {
        TestingAuthenticationToken auth =
                new TestingAuthenticationToken("gest@test.ma", null, "ROLE_GESTIONNAIRE");
        when(incidentService.tous("gest@test.ma")).thenReturn(List.of(
                new IncidentResponse(1L, "Fuite", "PLOMBERIE", "URGENTE", "OUVERT",
                        LocalDateTime.now(), 10L, "BIEN-001", "loc@test.ma")));

        mockMvc.perform(get("/incidents").principal(auth))
                .andExpect(status().isOk())
                .andExpect(view().name("incidents/liste"))
                .andExpect(model().attribute("gestionnaire", true))
                .andExpect(model().attributeExists("incidents"));

        mockMvc.perform(post("/interventions/12/relancer-rapport").principal(auth))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/interventions/12"))
                .andExpect(flash().attributeExists("succes"));

        verify(interventionService).relancerSynchronisationRapport(12L, "gest@test.ma");
    }

    @Test
    void prestataireAvanceInterventionAvecChecklistEtPieces() throws Exception {
        TestingAuthenticationToken auth =
                new TestingAuthenticationToken("prest@test.ma", null, "ROLE_PRESTATAIRE");

        mockMvc.perform(post("/interventions/12/avancer")
                        .principal(auth)
                        .param("dateFin", "2026-06-02")
                        .param("cout", "320.00")
                        .param("rapport", "Robinet remplace")
                        .param("checklist", "Couper arrivee\nTester etancheite")
                        .param("referencesPieces", "ROB-01, JOINT-02"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/interventions/12"))
                .andExpect(flash().attributeExists("succes"));

        verify(interventionService).avancer(
                eq(12L),
                eq("prest@test.ma"),
                eq(null),
                eq(LocalDate.of(2026, 6, 2)),
                eq("Robinet remplace"),
                eq(new BigDecimal("320.00")),
                eq("Couper arrivee\nTester etancheite"),
                eq("ROB-01, JOINT-02"),
                eq(null));
    }

    @Test
    void interventionIntrouvableRetourne404() throws Exception {
        TestingAuthenticationToken auth =
                new TestingAuthenticationToken("gest@test.ma", null, "ROLE_GESTIONNAIRE");
        when(interventionService.detail(999L, "gest@test.ma"))
                .thenThrow(new ResourceNotFoundException("Intervention introuvable"));

        mockMvc.perform(get("/interventions/999").principal(auth))
                .andExpect(status().isNotFound())
                .andExpect(view().name("erreur"));
    }
}
