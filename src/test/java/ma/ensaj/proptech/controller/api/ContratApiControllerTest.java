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

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ma.ensaj.proptech.config.SecurityConfig;
import ma.ensaj.proptech.dto.request.ContratCreateRequest;
import ma.ensaj.proptech.dto.request.OtpVerificationRequest;
import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.dto.response.VersionContratResponse;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.exception.ApiExceptionHandler;
import ma.ensaj.proptech.exception.ConflitContratException;
import ma.ensaj.proptech.exception.OtpException;
import ma.ensaj.proptech.security.CustomOidcUserService;
import ma.ensaj.proptech.security.CustomUserDetailsService;
import ma.ensaj.proptech.service.ContratService;
import ma.ensaj.proptech.service.PaiementService;
import ma.ensaj.proptech.service.ProfilService;
import tools.jackson.databind.ObjectMapper;

@WebMvcTest(
    controllers = ContratApiController.class,
    properties = {
        "spring.security.oauth2.client.registration.google.client-id=api-test-client",
        "spring.security.oauth2.client.registration.google.client-secret=api-test-secret"
    }
)
@Import({SecurityConfig.class, ApiExceptionHandler.class})
class ContratApiControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private ContratService contratService;
    @MockitoBean private PaiementService paiementService;
    @MockitoBean private ProfilService profilService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private PasswordEncoder passwordEncoder;
    @MockitoBean private CustomOidcUserService customOidcUserService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private ClientRegistrationRepository clientRegistrationRepository;

    @Test
    void devraitRetourner401SansJetonJwt() throws Exception {
        mockMvc.perform(get("/api/contrats"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(contratService);
    }

    @Test
    void devraitCreerContratEtRetourner201() throws Exception {
        ContratCreateRequest request = new ContratCreateRequest(
            "CTR-2026-001",
            10L,
            2L,
            null,
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            new BigDecimal("4500.00"),
            new BigDecimal("300.00"),
            5,
            "Bail initial"
        );

        when(contratService.creer(any(ContratCreateRequest.class)))
            .thenReturn(exempleContratResponse(100L, StatutContrat.BROUILLON));

        mockMvc.perform(post("/api/contrats")
                .with(jwt().jwt(j -> j.subject("gestionnaire@proptech.ma")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", "/api/contrats/100"))
            .andExpect(jsonPath("$.id").value(100))
            .andExpect(jsonPath("$.statut").value("BROUILLON"));
    }

    @Test
    void devraitRetourner400QuandCreationInvalide() throws Exception {
        ContratCreateRequest invalide = new ContratCreateRequest(
            " ",
            10L,
            2L,
            null,
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            new BigDecimal("-50.00"),
            new BigDecimal("300.00"),
            31,
            null
        );

        mockMvc.perform(post("/api/contrats")
                .with(jwt().jwt(j -> j.subject("gestionnaire@proptech.ma")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalide)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.fieldErrors.reference").exists())
            .andExpect(jsonPath("$.fieldErrors.loyer").exists())
            .andExpect(jsonPath("$.fieldErrors.jourEcheance").exists());

        verifyNoInteractions(contratService);
    }

    @Test
    void devraitRetourner409EnCasDeConflitChevauchement() throws Exception {
        when(contratService.signer(100L))
            .thenThrow(new ConflitContratException("Chevauchement détecté avec un contrat actif."));

        mockMvc.perform(post("/api/contrats/100/signer")
                .with(jwt().jwt(j -> j.subject("gestionnaire@proptech.ma"))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.message").value("Chevauchement détecté avec un contrat actif."));
    }

    @Test
    void devraitActiverContratAvecOtpValide() throws Exception {
        when(contratService.activer(eq(100L), any(OtpVerificationRequest.class)))
            .thenReturn(exempleContratResponse(100L, StatutContrat.ACTIF));

        mockMvc.perform(post("/api/contrats/100/activer")
                .with(jwt().jwt(j -> j.subject("gestionnaire@proptech.ma")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new OtpVerificationRequest(50L, "123456"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statut").value("ACTIF"));
    }

    @Test
    void devraitRetourner400QuandOtpExpireOuInvalide() throws Exception {
        when(contratService.activer(eq(100L), any(OtpVerificationRequest.class)))
            .thenThrow(new OtpException("Code OTP invalide."));

        mockMvc.perform(post("/api/contrats/100/activer")
                .with(jwt().jwt(j -> j.subject("gestionnaire@proptech.ma")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new OtpVerificationRequest(50L, "999999"))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.message").value("Code OTP invalide."));
    }

    @Test
    void devraitRetourner403PourAccesNonAutorise() throws Exception {
        when(contratService.trouverParId(100L))
            .thenThrow(new AccessDeniedException("Accès interdit"));

        mockMvc.perform(get("/api/contrats/100")
                .with(jwt().jwt(j -> j.subject("autre@proptech.ma"))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.status").value(403));
    }

    private ContratResponse exempleContratResponse(Long id, StatutContrat statut) {
        VersionContratResponse version = new VersionContratResponse(
            200L, id, 1,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4500.00"), new BigDecimal("300.00"), 5,
            StatutVersionContrat.VALIDEE, LocalDate.of(2026, 1, 1),
            3L, "gestionnaire@proptech.ma", "Bail initial", LocalDateTime.of(2026, 1, 1, 10, 0)
        );
        return new ContratResponse(
            id, "CTR-2026-001", statut,
            10L, "BIEN-010",
            2L, "locataire@proptech.ma",
            3L, "gestionnaire@proptech.ma",
            null, LocalDateTime.of(2026, 1, 1, 10, 0), version
        );
    }
}
