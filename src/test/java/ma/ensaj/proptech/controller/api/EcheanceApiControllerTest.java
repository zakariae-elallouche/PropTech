package ma.ensaj.proptech.controller.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ma.ensaj.proptech.config.SecurityConfig;
import ma.ensaj.proptech.dto.request.PaiementCreateRequest;
import ma.ensaj.proptech.dto.response.EcheanceResponse;
import ma.ensaj.proptech.dto.response.PaiementResponse;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.ApiExceptionHandler;
import ma.ensaj.proptech.exception.PaiementInvalideException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.security.CustomOidcUserService;
import ma.ensaj.proptech.security.CustomUserDetailsService;
import ma.ensaj.proptech.service.PaiementService;
import ma.ensaj.proptech.service.ProfilService;
import tools.jackson.databind.ObjectMapper;

@WebMvcTest(
    controllers = EcheanceApiController.class,
    properties = {
        "spring.security.oauth2.client.registration.google.client-id=api-test-client",
        "spring.security.oauth2.client.registration.google.client-secret=api-test-secret"
    }
)
@Import({SecurityConfig.class, ApiExceptionHandler.class})
class EcheanceApiControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private PaiementService paiementService;
    @MockitoBean private ProfilService profilService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private PasswordEncoder passwordEncoder;
    @MockitoBean private CustomOidcUserService customOidcUserService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private ClientRegistrationRepository clientRegistrationRepository;

    @Test
    void devraitRetourner401SansJetonJwt() throws Exception {
        mockMvc.perform(get("/api/echeances"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(paiementService);
    }

    @Test
    void devraitConsulterEcheanceAvecSoldeEtRetardCalcules() throws Exception {
        EcheanceResponse response = new EcheanceResponse(
            50L, 100L, "CTR-2026-001", "2026-02",
            new BigDecimal("4800.00"), LocalDate.of(2026, 2, 5),
            new BigDecimal("3000.00"), new BigDecimal("1800.00"),
            false, true, List.of()
        );
        when(paiementService.trouverEcheanceParId(50L)).thenReturn(response);

        mockMvc.perform(get("/api/echeances/50")
                .with(jwt().jwt(j -> j.subject("locataire@proptech.ma"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(50))
            .andExpect(jsonPath("$.totalConfirme").value(3000.00))
            .andExpect(jsonPath("$.soldeRestant").value(1800.00))
            .andExpect(jsonPath("$.enRetard").value(true));
    }

    @Test
    void devraitDeclarerPaiementEtRetourner201() throws Exception {
        PaiementCreateRequest request = new PaiementCreateRequest(
            new BigDecimal("3000.00"), "VIREMENT", "VIR-001", "Paiement partiel"
        );
        PaiementResponse response = new PaiementResponse(
            1L, 50L, new BigDecimal("3000.00"), StatutPaiement.DECLARE,
            "VIR-001", "VIREMENT", "Paiement partiel",
            LocalDateTime.of(2026, 2, 2, 10, 0), null
        );
        when(paiementService.declarerPaiement(eq(50L), any(PaiementCreateRequest.class)))
            .thenReturn(response);

        mockMvc.perform(post("/api/echeances/50/paiements")
                .with(jwt().jwt(j -> j.subject("gestionnaire@proptech.ma")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", "/api/echeances/50"))
            .andExpect(jsonPath("$.statut").value("DECLARE"));
    }

    @Test
    void devraitRetourner400QuandMontantPaiementNegatif() throws Exception {
        PaiementCreateRequest invalide = new PaiementCreateRequest(
            new BigDecimal("-10.00"), "VIREMENT", null, null
        );

        mockMvc.perform(post("/api/echeances/50/paiements")
                .with(jwt().jwt(j -> j.subject("gestionnaire@proptech.ma")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalide)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.fieldErrors.montant").exists());

        verifyNoInteractions(paiementService);
    }

    @Test
    void devraitRetourner409QuandConfirmationDepasseSolde() throws Exception {
        when(paiementService.confirmerPaiement(2L))
            .thenThrow(new PaiementInvalideException("Le montant du paiement dépasse le solde restant."));

        mockMvc.perform(post("/api/echeances/paiements/2/confirmer")
                .with(jwt().jwt(j -> j.subject("gestionnaire@proptech.ma"))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void devraitRetourner404QuandEcheanceIntrouvable() throws Exception {
        when(paiementService.trouverEcheanceParId(999L))
            .thenThrow(new ResourceNotFoundException("Échéance introuvable : 999"));

        mockMvc.perform(get("/api/echeances/999")
                .with(jwt().jwt(j -> j.subject("gestionnaire@proptech.ma"))))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404));
    }
}
