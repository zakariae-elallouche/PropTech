package ma.ensaj.proptech.controller.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;
import ma.ensaj.proptech.integration.PaymentCallbackSignatureService;
import ma.ensaj.proptech.service.PaiementCallbackHandler;

@RestController
@RequestMapping("/api/integrations/paiements")
@RequiredArgsConstructor
public class PaymentCallbackController {

    private final PaymentCallbackSignatureService signatureService;
    private final PaiementCallbackHandler paiementCallbackHandler;

    @PostMapping("/callback")
    public ResponseEntity<PaymentCallbackResponse> recevoirCallback(
            @RequestHeader(value = PaymentCallbackSignatureService.SIGNATURE_HEADER, required = false) String signature,
            @Valid @RequestBody PaymentCallbackRequest request) {

        signatureService.verifierSignature(request, signature);
        PaymentCallbackResponse response = paiementCallbackHandler.traiterCallback(request);
        return ResponseEntity.ok(response);
    }
}
