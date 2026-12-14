package ma.ensaj.proptech.controller.mvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ma.ensaj.proptech.config.SecurityConfig;
import ma.ensaj.proptech.dto.request.OtpVerificationRequest;
import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.dto.response.EcheanceResponse;
import ma.ensaj.proptech.dto.response.OtpResponse;
import ma.ensaj.proptech.dto.response.PaiementResponse;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.dto.response.VersionContratResponse;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.exception.MvcExceptionHandler;
import ma.ensaj.proptech.exception.OtpException;
import ma.ensaj.proptech.security.CustomOidcUserService;
import ma.ensaj.proptech.security.CustomUserDetailsService;
import ma.ensaj.proptech.service.ContratService;
import ma.ensaj.proptech.service.PaiementService;
import ma.ensaj.proptech.service.ProfilService;

@WebMvcTest(
    controllers = {ContratMvcController.class, EcheanceMvcController.class},
    properties = {
        "spring.security.oauth2.client.registration.google.client-id=mvc-test-client",
        "spring.security.oauth2.client.registration.google.client-secret=mvc-test-secret",
        "spring.mvc.format.date=yyyy-MM-dd"
    }
)
@Import({SecurityConfig.class, MvcModelAdvice.class, MvcExceptionHandler.class})
class ContratEcheanceMvcTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ContratService contratService;
    @MockitoBean private PaiementService paiementService;
    @MockitoBean private ProfilService profilService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private PasswordEncoder passwordEncoder;
    @MockitoBean private CustomOidcUserService customOidcUserService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private ClientRegistrationRepository clientRegistrationRepository;

    @BeforeEach
    void setUp() {
        when(profilService.courant()).thenReturn(
            new UtilisateurResponse(3L, "gestionnaire@proptech.ma", true, "GESTIONNAIRE")
        );
    }

    @Test
    void devraitRedirigerVersLoginSansSession() throws Exception {
        mockMvc.perform(get("/contrats"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"));

        verifyNoInteractions(contratService);
    }

    @Test
    void devraitAfficherListeContratsAvecRenduThymeleaf() throws Exception {
        when(contratService.lister(eq(null), eq(null), any()))
            .thenReturn(new PageImpl<>(List.of(exempleContrat(100L, StatutContrat.ACTIF)), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/contrats")
                .with(user("gestionnaire@proptech.ma").roles("GESTIONNAIRE")))
            .andExpect(status().isOk())
            .andExpect(view().name("contrats/liste"))
            .andExpect(content().string(containsString("CTR-2026-001")))
            .andExpect(content().string(containsString("BIEN-010")));
    }

    @Test
    void devraitRefuserPostSansJetonCsrf() throws Exception {
        mockMvc.perform(post("/contrats/100/valider")
                .with(user("gestionnaire@proptech.ma").roles("GESTIONNAIRE")))
            .andExpect(status().isForbidden());

        verifyNoInteractions(contratService);
    }

    @Test
    void devraitDemanderOtpEtRedirigerAvecChallengeIdEnFlash() throws Exception {
        when(contratService.demanderOtpActivation(100L))
            .thenReturn(new OtpResponse(77L, LocalDateTime.of(2026, 1, 1, 10, 5), 60));

        mockMvc.perform(post("/contrats/100/otp")
                .with(user("gestionnaire@proptech.ma").roles("GESTIONNAIRE"))
                .with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/contrats/100"))
            .andExpect(flash().attribute("otpChallengeId", 77L))
            .andExpect(flash().attributeExists("succes"));
    }

    @Test
    void devraitGererErreurOtpEnFlashSansCrash() throws Exception {
        when(contratService.activer(eq(100L), any(OtpVerificationRequest.class)))
            .thenThrow(new OtpException("Code OTP invalide."));

        mockMvc.perform(post("/contrats/100/activer")
                .with(user("gestionnaire@proptech.ma").roles("GESTIONNAIRE"))
                .with(csrf())
                .param("challengeId", "77")
                .param("code", "999999"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/contrats/100"))
            .andExpect(flash().attribute("erreur", "Code OTP invalide."));
    }

    @Test
    void devraitAfficherDetailEcheanceAvecSoldeEtRetard() throws Exception {
        PaiementResponse paiement = new PaiementResponse(
            1L, 50L, new BigDecimal("3000.00"), StatutPaiement.DECLARE,
            "VIR-001", "VIREMENT", null, LocalDateTime.of(2026, 2, 2, 10, 0), null
        );
        EcheanceResponse echeance = new EcheanceResponse(
            50L, 100L, "CTR-2026-001", "2026-02",
            new BigDecimal("4800.00"), LocalDate.of(2026, 2, 5),
            new BigDecimal("0.00"), new BigDecimal("4800.00"),
            false, true, List.of(paiement)
        );
        when(paiementService.trouverEcheanceParId(50L)).thenReturn(echeance);

        mockMvc.perform(get("/echeances/50")
                .with(user("gestionnaire@proptech.ma").roles("GESTIONNAIRE")))
            .andExpect(status().isOk())
            .andExpect(view().name("echeances/detail"))
            .andExpect(content().string(containsString("2026-02")))
            .andExpect(content().string(containsString("4800.00 DH")))
            .andExpect(content().string(containsString("VIR-001")));
    }

    @Test
    void devraitConfirmerPaiementAvecCsrfEtRedirigerPrg() throws Exception {
        mockMvc.perform(post("/echeances/paiements/1/confirmer")
                .with(user("gestionnaire@proptech.ma").roles("GESTIONNAIRE"))
                .with(csrf())
                .param("echeanceId", "50"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/echeances/50"))
            .andExpect(flash().attributeExists("succes"));

        verify(paiementService).confirmerPaiement(1L);
    }

    @Test
    void devraitRetourner403SurContratInterdit() throws Exception {
        when(contratService.trouverParId(100L))
            .thenThrow(new AccessDeniedException("Accès interdit"));

        mockMvc.perform(get("/contrats/100")
                .with(user("autre@proptech.ma").roles("LOCATAIRE")))
            .andExpect(status().isForbidden())
            .andExpect(view().name("error/status"));
    }

    private ContratResponse exempleContrat(Long id, StatutContrat statut) {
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
