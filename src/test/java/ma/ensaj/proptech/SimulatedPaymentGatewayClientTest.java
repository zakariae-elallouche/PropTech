package ma.ensaj.proptech;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.PaymentProviderException;
import ma.ensaj.proptech.integration.PaymentCallbackSignatureService;
import ma.ensaj.proptech.integration.PaymentGatewayClient.PaymentInitiationRequest;
import ma.ensaj.proptech.integration.PaymentGatewayClient.SignedPaymentNotification;
import ma.ensaj.proptech.integration.PaymentSimulationScenario;
import ma.ensaj.proptech.integration.SimulatedPaymentGatewayClient;

class SimulatedPaymentGatewayClientTest {

    private final PaymentCallbackSignatureService signatureService =
            new PaymentCallbackSignatureService("secret-simulateur-test");
    private final SimulatedPaymentGatewayClient simulator =
            new SimulatedPaymentGatewayClient(signatureService);

    @Test
    void devraitSimulerUnPaiementConfirmeAvecSignatureValide() {
        List<SignedPaymentNotification> notifications = simulator.simulerPaiement(
            new PaymentInitiationRequest("PAY-001", 10L, new BigDecimal("4800"), PaymentSimulationScenario.CONFIRME)
        );

        assertEquals(1, notifications.size());
        SignedPaymentNotification notif = notifications.get(0);
        assertEquals(StatutPaiement.CONFIRME, notif.payload().statut());
        assertEquals(new BigDecimal("4800.00"), notif.payload().montant());
        assertDoesNotThrow(() -> signatureService.verifierSignature(notif.payload(), notif.signature()));
    }

    @Test
    void devraitSimulerUnPaiementRefuseAvecSignatureValide() {
        List<SignedPaymentNotification> notifications = simulator.simulerPaiement(
            new PaymentInitiationRequest("PAY-002", 10L, new BigDecimal("4800.00"), PaymentSimulationScenario.REFUSE)
        );

        assertEquals(1, notifications.size());
        SignedPaymentNotification notif = notifications.get(0);
        assertEquals(StatutPaiement.REFUSE, notif.payload().statut());
        assertDoesNotThrow(() -> signatureService.verifierSignature(notif.payload(), notif.signature()));
    }

    @Test
    void devraitSimulerUneNotificationEnDoublon() {
        List<SignedPaymentNotification> notifications = simulator.simulerPaiement(
            new PaymentInitiationRequest("PAY-003", 10L, new BigDecimal("4800.00"), PaymentSimulationScenario.DOUBLON)
        );

        assertEquals(2, notifications.size());
        assertEquals(notifications.get(0), notifications.get(1));
        assertDoesNotThrow(() -> signatureService.verifierSignature(
            notifications.get(0).payload(), notifications.get(0).signature()
        ));
    }

    @Test
    void devraitSimulerUnMontantIncorrect() {
        BigDecimal montantAttendu = new BigDecimal("4800.00");
        List<SignedPaymentNotification> notifications = simulator.simulerPaiement(
            new PaymentInitiationRequest("PAY-004", 10L, montantAttendu, PaymentSimulationScenario.MONTANT_INCORRECT)
        );

        assertEquals(1, notifications.size());
        SignedPaymentNotification notif = notifications.get(0);
        assertNotEquals(montantAttendu, notif.payload().montant());
        assertEquals(new BigDecimal("4801.00"), notif.payload().montant());
        assertDoesNotThrow(() -> signatureService.verifierSignature(notif.payload(), notif.signature()));
    }

    @Test
    void devraitSimulerUneErreurPrestataire() {
        assertThrows(
            PaymentProviderException.class,
            () -> simulator.simulerPaiement(
                new PaymentInitiationRequest("PAY-005", 10L, new BigDecimal("4800.00"), PaymentSimulationScenario.ERREUR_PRESTATAIRE)
            )
        );
    }

    @Test
    void devraitRefuserRequeteInvalide() {
        assertThrows(IllegalArgumentException.class, () -> simulator.simulerPaiement(null));
        assertThrows(IllegalArgumentException.class, () -> simulator.simulerPaiement(
            new PaymentInitiationRequest(" ", 10L, new BigDecimal("4800.00"), PaymentSimulationScenario.CONFIRME)
        ));
        assertThrows(IllegalArgumentException.class, () -> simulator.simulerPaiement(
            new PaymentInitiationRequest("PAY-006", null, new BigDecimal("4800.00"), PaymentSimulationScenario.CONFIRME)
        ));
        assertThrows(IllegalArgumentException.class, () -> simulator.simulerPaiement(
            new PaymentInitiationRequest("PAY-006", 10L, BigDecimal.ZERO, PaymentSimulationScenario.CONFIRME)
        ));
        assertThrows(IllegalArgumentException.class, () -> simulator.simulerPaiement(
            new PaymentInitiationRequest("PAY-006", 10L, new BigDecimal("4800.00"), null)
        ));
    }
}