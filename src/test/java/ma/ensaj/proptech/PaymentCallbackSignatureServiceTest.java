package ma.ensaj.proptech;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.SignaturePaiementInvalideException;
import ma.ensaj.proptech.integration.PaymentCallbackSignatureService;

class PaymentCallbackSignatureServiceTest {

    private final PaymentCallbackSignatureService signatureService =
            new PaymentCallbackSignatureService("super-secret-de-test");

    @Test
    void devraitSignerEtVerifierUnCallbackValide() {
        PaymentCallbackRequest request = new PaymentCallbackRequest(
            "PAY-2026-001",
            10L,
            new BigDecimal("4800.00"),
            StatutPaiement.CONFIRME,
            null
        );

        String signature = signatureService.signer(request);
        assertDoesNotThrow(() -> signatureService.verifierSignature(request, signature));
    }

    @Test
    void devraitProduireLaMemeSignaturePourMontantsEquivalents() {
        PaymentCallbackRequest sansDecimales = new PaymentCallbackRequest(
            "PAY-2026-001", 10L, new BigDecimal("4800"), StatutPaiement.CONFIRME, null
        );
        PaymentCallbackRequest avecDecimales = new PaymentCallbackRequest(
            "PAY-2026-001", 10L, new BigDecimal("4800.00"), StatutPaiement.CONFIRME, null
        );

        assertEquals(signatureService.signer(sansDecimales), signatureService.signer(avecDecimales));
    }

    @Test
    void devraitRefuserUneRequeteModifieeApresSignature() {
        PaymentCallbackRequest original = new PaymentCallbackRequest(
            "PAY-2026-001", 10L, new BigDecimal("1000.00"), StatutPaiement.CONFIRME, null
        );
        String signatureOriginale = signatureService.signer(original);

        PaymentCallbackRequest falsifie = new PaymentCallbackRequest(
            "PAY-2026-001", 10L, new BigDecimal("4800.00"), StatutPaiement.CONFIRME, null
        );

        assertThrows(
            SignaturePaiementInvalideException.class,
            () -> signatureService.verifierSignature(falsifie, signatureOriginale)
        );
    }

    @Test
    void devraitRefuserSignatureManquanteOuMauvaisSecret() {
        PaymentCallbackRequest request = new PaymentCallbackRequest(
            "PAY-2026-002", 10L, new BigDecimal("4800.00"), StatutPaiement.CONFIRME, null
        );
        PaymentCallbackSignatureService autreSecret =
                new PaymentCallbackSignatureService("autre-secret-different");
        String mauvaiseSignature = autreSecret.signer(request);

        assertThrows(
            SignaturePaiementInvalideException.class,
            () -> signatureService.verifierSignature(request, null)
        );
        assertThrows(
            SignaturePaiementInvalideException.class,
            () -> signatureService.verifierSignature(request, "   ")
        );
        assertThrows(
            SignaturePaiementInvalideException.class,
            () -> signatureService.verifierSignature(request, mauvaiseSignature)
        );
    }
}