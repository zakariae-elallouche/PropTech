package ma.ensaj.proptech.integration;

import java.math.BigDecimal;
import java.util.List;

import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;

public interface PaymentGatewayClient {

    record PaymentInitiationRequest(
        String referenceExterne,
        Long echeanceId,
        BigDecimal montant,
        PaymentSimulationScenario scenario
    ) {}

    record SignedPaymentNotification(
        PaymentCallbackRequest payload,
        String signature
    ) {}

    List<SignedPaymentNotification> simulerPaiement(PaymentInitiationRequest request);
}