package ma.ensaj.proptech;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ma.ensaj.proptech.config.SecurityConfig;
import ma.ensaj.proptech.controller.api.PaymentCallbackController;
import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.ApiExceptionHandler;
import ma.ensaj.proptech.exception.PaiementInvalideException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.integration.PaymentCallbackSignatureService;
import ma.ensaj.proptech.security.CustomOidcUserService;
import ma.ensaj.proptech.security.CustomUserDetailsService;
import ma.ensaj.proptech.service.PaiementCallbackHandler;
import ma.ensaj.proptech.service.ProfilService;
import tools.jackson.databind.ObjectMapper;

@WebMvcTest(controllers = PaymentCallbackController.class)
@Import({
    SecurityConfig.class,
    PaymentCallbackSignatureService.class,
    ApiExceptionHandler.class
})
@TestPropertySource(properties = "app.payment.callback-secret=secret-callback-mockmvc-test")
class PaymentCallbackControllerTest {

    private static final String CALLBACK_URL = "/api/integrations/paiements/callback";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentCallbackSignatureService signatureService;

    @MockitoBean
    private PaiementCallbackHandler paiementCallbackHandler;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private CustomOidcUserService customOidcUserService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private ClientRegistrationRepository clientRegistrationRepository;
    
    @MockitoBean
    private ProfilService profilService;

    @Test
    void devraitAccepterUnCallbackConfirmeValide() throws Exception {
        PaymentCallbackRequest request = new PaymentCallbackRequest(
            "PAY-2026-101",
            15L,
            new BigDecimal("4800.00"),
            StatutPaiement.CONFIRME,
            "Paiement confirmé par le simulateur."
        );
        String signature = signatureService.signer(request);

        when(paiementCallbackHandler.traiterCallback(any(PaymentCallbackRequest.class)))
            .thenReturn(new PaymentCallbackResponse(
                "PAY-2026-101",
                StatutPaiement.CONFIRME,
                false,
                "Paiement confirmé."
            ));

        mockMvc.perform(post(CALLBACK_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(PaymentCallbackSignatureService.SIGNATURE_HEADER, signature)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.referenceExterne").value("PAY-2026-101"))
            .andExpect(jsonPath("$.statut").value("CONFIRME"))
            .andExpect(jsonPath("$.dejaTraite").value(false))
            .andExpect(jsonPath("$.message").value("Paiement confirmé."));

        verify(paiementCallbackHandler).traiterCallback(request);
    }

    @Test
    void devraitAccepterUnCallbackRefuseValide() throws Exception {
        PaymentCallbackRequest request = new PaymentCallbackRequest(
            "PAY-2026-102",
            15L,
            new BigDecimal("4800.00"),
            StatutPaiement.REFUSE,
            "Fonds insuffisants."
        );
        String signature = signatureService.signer(request);

        when(paiementCallbackHandler.traiterCallback(any(PaymentCallbackRequest.class)))
            .thenReturn(new PaymentCallbackResponse(
                "PAY-2026-102",
                StatutPaiement.REFUSE,
                false,
                "Paiement refusé enregistré."
            ));

        mockMvc.perform(post(CALLBACK_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(PaymentCallbackSignatureService.SIGNATURE_HEADER, signature)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.referenceExterne").value("PAY-2026-102"))
            .andExpect(jsonPath("$.statut").value("REFUSE"))
            .andExpect(jsonPath("$.dejaTraite").value(false));
    }

    @Test
    void devraitAccepterUnCallbackDoublonDeFaconIdempotente() throws Exception {
        PaymentCallbackRequest request = new PaymentCallbackRequest(
            "PAY-2026-103",
            15L,
            new BigDecimal("4800.00"),
            StatutPaiement.CONFIRME,
            "Notification répétée."
        );
        String signature = signatureService.signer(request);

        when(paiementCallbackHandler.traiterCallback(any(PaymentCallbackRequest.class)))
            .thenReturn(new PaymentCallbackResponse(
                "PAY-2026-103",
                StatutPaiement.CONFIRME,
                true,
                "Notification déjà traitée."
            ));

        mockMvc.perform(post(CALLBACK_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(PaymentCallbackSignatureService.SIGNATURE_HEADER, signature)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.referenceExterne").value("PAY-2026-103"))
            .andExpect(jsonPath("$.statut").value("CONFIRME"))
            .andExpect(jsonPath("$.dejaTraite").value(true));
    }

    @Test
    void devraitRetourner400QuandLeDtoEstInvalide() throws Exception {
        PaymentCallbackRequest requestInvalide = new PaymentCallbackRequest(
            "   ",
            null,
            new BigDecimal("-100.00"),
            null,
            null
        );

        mockMvc.perform(post(CALLBACK_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(PaymentCallbackSignatureService.SIGNATURE_HEADER, "signature-quelconque")
                .content(objectMapper.writeValueAsString(requestInvalide)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.path").value(CALLBACK_URL))
            .andExpect(jsonPath("$.fieldErrors.referenceExterne").exists())
            .andExpect(jsonPath("$.fieldErrors.echeanceId").exists())
            .andExpect(jsonPath("$.fieldErrors.montant").exists())
            .andExpect(jsonPath("$.fieldErrors.statut").exists());

        verifyNoInteractions(paiementCallbackHandler);
    }

    @Test
    void devraitRetourner400QuandLeJsonEstMalforme() throws Exception {
        mockMvc.perform(post(CALLBACK_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(PaymentCallbackSignatureService.SIGNATURE_HEADER, "signature-quelconque")
                .content("{ json invalide"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.path").value(CALLBACK_URL));

        verifyNoInteractions(paiementCallbackHandler);
    }

    @Test
    void devraitRetourner401QuandLaSignatureEstManquante() throws Exception {
        PaymentCallbackRequest request = new PaymentCallbackRequest(
            "PAY-2026-104",
            15L,
            new BigDecimal("4800.00"),
            StatutPaiement.CONFIRME,
            null
        );

        mockMvc.perform(post(CALLBACK_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.path").value(CALLBACK_URL));

        verifyNoInteractions(paiementCallbackHandler);
    }

    @Test
    void devraitRetourner401QuandLaSignatureEstInvalide() throws Exception {
        PaymentCallbackRequest request = new PaymentCallbackRequest(
            "PAY-2026-105",
            15L,
            new BigDecimal("4800.00"),
            StatutPaiement.CONFIRME,
            null
        );

        mockMvc.perform(post(CALLBACK_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(PaymentCallbackSignatureService.SIGNATURE_HEADER, "signature-falsifiee")
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.path").value(CALLBACK_URL));

        verifyNoInteractions(paiementCallbackHandler);
    }

    @Test
    void devraitRetourner404QuandLEcheanceEstIntrouvable() throws Exception {
        PaymentCallbackRequest request = new PaymentCallbackRequest(
            "PAY-2026-106",
            999L,
            new BigDecimal("4800.00"),
            StatutPaiement.CONFIRME,
            null
        );
        String signature = signatureService.signer(request);

        when(paiementCallbackHandler.traiterCallback(any(PaymentCallbackRequest.class)))
            .thenThrow(new ResourceNotFoundException("Échéance introuvable : 999"));

        mockMvc.perform(post(CALLBACK_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(PaymentCallbackSignatureService.SIGNATURE_HEADER, signature)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.message").value("Échéance introuvable : 999"));
    }

    @Test
    void devraitRetourner409QuandLeMontantOuUneRegleMetierEstInvalide() throws Exception {
        PaymentCallbackRequest request = new PaymentCallbackRequest(
            "PAY-2026-107",
            15L,
            new BigDecimal("4801.00"),
            StatutPaiement.CONFIRME,
            "Montant incohérent."
        );
        String signature = signatureService.signer(request);

        when(paiementCallbackHandler.traiterCallback(any(PaymentCallbackRequest.class)))
            .thenThrow(new PaiementInvalideException("Le montant du paiement dépasse le solde restant."));

        mockMvc.perform(post(CALLBACK_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(PaymentCallbackSignatureService.SIGNATURE_HEADER, signature)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.message").value("Le montant du paiement dépasse le solde restant."));
    }
}
