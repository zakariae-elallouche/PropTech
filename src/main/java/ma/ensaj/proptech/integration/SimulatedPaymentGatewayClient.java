package ma.ensaj.proptech.integration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.PaymentProviderException;

@Component
@RequiredArgsConstructor
public class SimulatedPaymentGatewayClient implements PaymentGatewayClient {

    private static final BigDecimal ECART_MONTANT_INCORRECT = new BigDecimal("1.00");

    private final PaymentCallbackSignatureService signatureService;

    @Override
    public List<SignedPaymentNotification> simulerPaiement(PaymentInitiationRequest request) {
        validerRequete(request);

        BigDecimal montantNormalise = request.montant().setScale(2, RoundingMode.HALF_UP);

        return switch (request.scenario()) {
            case CONFIRME -> List.of(
                creerNotificationSignee(
                    request.referenceExterne(),
                    request.echeanceId(),
                    montantNormalise,
                    StatutPaiement.CONFIRME,
                    "Paiement confirmé par le simulateur."
                )
            );
            case REFUSE -> List.of(
                creerNotificationSignee(
                    request.referenceExterne(),
                    request.echeanceId(),
                    montantNormalise,
                    StatutPaiement.REFUSE,
                    "Paiement refusé par le simulateur (fonds insuffisants)."
                )
            );
            case DOUBLON -> {
                SignedPaymentNotification notification = creerNotificationSignee(
                    request.referenceExterne(),
                    request.echeanceId(),
                    montantNormalise,
                    StatutPaiement.CONFIRME,
                    "Paiement confirmé (notification répétée simulée)."
                );
                yield List.of(notification, notification);
            }
            case MONTANT_INCORRECT -> List.of(
                creerNotificationSignee(
                    request.referenceExterne(),
                    request.echeanceId(),
                    montantNormalise.add(ECART_MONTANT_INCORRECT),
                    StatutPaiement.CONFIRME,
                    "Notification avec montant incohérent simulée."
                )
            );
            case ERREUR_PRESTATAIRE -> throw new PaymentProviderException(
                "Erreur simulée du prestataire de paiement pour la référence " + request.referenceExterne()
            );
        };
    }

    private void validerRequete(PaymentInitiationRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("La requête de simulation est obligatoire.");
        }
        if (request.referenceExterne() == null || request.referenceExterne().isBlank()) {
            throw new IllegalArgumentException("La référence externe est obligatoire.");
        }
        if (request.echeanceId() == null) {
            throw new IllegalArgumentException("L'identifiant de l'échéance est obligatoire.");
        }
        if (request.montant() == null || request.montant().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le montant doit être strictement positif.");
        }
        if (request.scenario() == null) {
            throw new IllegalArgumentException("Le scénario de simulation est obligatoire.");
        }
    }

    private SignedPaymentNotification creerNotificationSignee(
            String referenceExterne,
            Long echeanceId,
            BigDecimal montant,
            StatutPaiement statut,
            String motif) {

        PaymentCallbackRequest payload = new PaymentCallbackRequest(
            referenceExterne,
            echeanceId,
            montant,
            statut,
            motif
        );
        String signature = signatureService.signer(payload);
        return new SignedPaymentNotification(payload, signature);
    }
}