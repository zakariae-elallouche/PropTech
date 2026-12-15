package ma.ensaj.proptech.controller.api;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import ma.ensaj.proptech.dto.response.InterventionResponse;
import ma.ensaj.proptech.exception.ApiExceptionHandler;
import ma.ensaj.proptech.service.InterventionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class InterventionApiControllerTest {

    private static final String BASE_URL = "/api/interventions";
    private static final String EMAIL_GESTIONNAIRE = "gestionnaire@proptech.ma";
    private static final String EMAIL_PRESTATAIRE = "prestataire@proptech.ma";

    private InterventionService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = org.mockito.Mockito.mock(InterventionService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new InterventionApiController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void listeGestionnaireAfficheToutesLesInterventions() throws Exception {
        when(service.toutes(EMAIL_GESTIONNAIRE)).thenReturn(List.of(reponse()));

        mockMvc.perform(get(BASE_URL).principal(auth(EMAIL_GESTIONNAIRE, "ROLE_GESTIONNAIRE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(12))
                .andExpect(jsonPath("$[0].statut").value("AFFECTEE"));

        verify(service).toutes(EMAIL_GESTIONNAIRE);
    }

    @Test
    void listePrestataireResteLimiteeASesInterventions() throws Exception {
        when(service.mesInterventions(EMAIL_PRESTATAIRE)).thenReturn(List.of(reponse()));

        mockMvc.perform(get(BASE_URL).principal(auth(EMAIL_PRESTATAIRE, "ROLE_PRESTATAIRE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(12));

        verify(service).mesInterventions(EMAIL_PRESTATAIRE);
    }

    @Test
    void avanceTransmetLesDonneesAuService() throws Exception {
        when(service.avancer(
                org.mockito.ArgumentMatchers.eq(12L),
                org.mockito.ArgumentMatchers.eq(EMAIL_PRESTATAIRE),
                org.mockito.ArgumentMatchers.eq(LocalDate.of(2026, 12, 10)),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull()))
            .thenReturn(reponse());

        mockMvc.perform(post(BASE_URL + "/12/avancer")
                        .principal(auth(EMAIL_PRESTATAIRE, "ROLE_PRESTATAIRE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dateDebut\":\"2026-12-10\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(12));
    }

    @Test
    void correctionRequiertUnMotif() throws Exception {
        mockMvc.perform(post(BASE_URL + "/12/corriger")
                        .principal(auth(EMAIL_GESTIONNAIRE, "ROLE_GESTIONNAIRE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motif\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void erreurMetierDeClotureEstRetourneeEnConflit() throws Exception {
        when(service.cloturer(12L, EMAIL_GESTIONNAIRE))
                .thenThrow(new IllegalStateException("Intervention non terminee"));

        mockMvc.perform(post(BASE_URL + "/12/cloturer")
                        .principal(auth(EMAIL_GESTIONNAIRE, "ROLE_GESTIONNAIRE")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Intervention non terminee"));
    }

    private static TestingAuthenticationToken auth(String email, String role) {
        return new TestingAuthenticationToken(email, null, role);
    }

    private static InterventionResponse reponse() {
        return new InterventionResponse(
                12L, "Remplacer le joint", null,
                LocalDate.of(2026, 12, 10), null,
                new BigDecimal("0.00"), "AFFECTEE", 4L,
                EMAIL_PRESTATAIRE, null, "PENDING", 0, null, "event-12");
    }
}
