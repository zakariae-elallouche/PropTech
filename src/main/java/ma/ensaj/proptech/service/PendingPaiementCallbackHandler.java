package ma.ensaj.proptech.service;

import org.springframework.context.annotation.Fallback;
import org.springframework.stereotype.Service;

import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;

@Service
@Fallback
public class PendingPaiementCallbackHandler implements PaiementCallbackHandler {

    @Override
    public PaymentCallbackResponse traiterCallback(PaymentCallbackRequest request) {
        throw new UnsupportedOperationException(
            "Le traitement persistant des callbacks paiement sera activé à l'étape 4 (PaiementService)."
        );
    }
}
