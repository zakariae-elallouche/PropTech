package ma.ensaj.proptech.service;

import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;

public interface PaiementCallbackHandler {

    PaymentCallbackResponse traiterCallback(PaymentCallbackRequest request);
}
