package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.exception.PaiementInvalideException;

/**
 * Tests d'intégration Oracle réels prouvant :
 * 1) la règle de concurrence C3 : deux confirmations concurrentes dépassant le solde d'une
 *    même échéance sont sérialisées par le verrou pessimiste {@code SELECT ... FOR UPDATE} sur {@code echeances} ;
 * 2) la règle d'idempotence S3 : deux callbacks simultanés portant la même {@code referenceExterne}
 *    ne créent qu'un seul paiement confirmé.
 *
 * Exclu par défaut avec {@code -Dproptech.external-tests=false} (cf. TESTING.md).
 */
@Tag("external")
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.show-sql=false",
    "spring.task.scheduling.enabled=false",
    "proptech.annonces.veille-active=false"
})
class PaiementConcurrencyOracleTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private PaiementService paiementService;

    @AfterEach
    void nettoyerContexteSecurite() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void deuxConfirmationsConcurrentesSurLaMemeEcheanceRespectentLeSoldeC3() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 18);
        String emailGestionnaire = "gest-c3-" + tag + "@example.invalid";
        String emailProprietaire = "prop-c3-" + tag + "@example.invalid";
        String emailLocataire = "loc-c3-" + tag + "@example.invalid";

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        FixtureC3 fixture = tx.execute(status -> insererFixture(
            tag,
            emailGestionnaire,
            emailProprietaire,
            emailLocataire,
            true
        ));
        assertNotNull(fixture);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            CountDownLatch verrouAcquis = new CountDownLatch(1);
            CountDownLatch tentativeConcurrente = new CountDownLatch(1);
            CountDownLatch autoriserCommit = new CountDownLatch(1);

            try {
                Future<?> threadGagnant = pool.submit(() -> {
                    authentifier(emailGestionnaire);
                    try {
                        tx.executeWithoutResult(status -> {
                            paiementService.confirmerPaiement(fixture.paiementAId());
                            verrouAcquis.countDown();
                            attendre(autoriserCommit);
                        });
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                attendre(verrouAcquis);

                Future<PaiementInvalideException> threadConcurrent = pool.submit(() -> {
                    authentifier(emailGestionnaire);
                    try {
                        tentativeConcurrente.countDown();
                        return assertThrows(
                            PaiementInvalideException.class,
                            () -> paiementService.confirmerPaiement(fixture.paiementBId())
                        );
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                attendre(tentativeConcurrente);

                // Preuve directe du verrou Oracle : le thread 2 reste bloqué sur echeances FOR UPDATE.
                assertThrows(
                    TimeoutException.class,
                    () -> threadConcurrent.get(300, TimeUnit.MILLISECONDS)
                );

                autoriserCommit.countDown();

                threadGagnant.get(10, TimeUnit.SECONDS);
                PaiementInvalideException erreurSolde = threadConcurrent.get(10, TimeUnit.SECONDS);
                assertNotNull(erreurSolde);

                assertEquals(
                    "CONFIRME",
                    jdbc.queryForObject(
                        "SELECT statut FROM paiements WHERE id = ?",
                        String.class,
                        fixture.paiementAId()
                    )
                );
                assertEquals(
                    "DECLARE",
                    jdbc.queryForObject(
                        "SELECT statut FROM paiements WHERE id = ?",
                        String.class,
                        fixture.paiementBId()
                    )
                );

                BigDecimal totalConfirme = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(montant), 0) FROM paiements WHERE echeance_id = ? AND statut = 'CONFIRME'",
                    BigDecimal.class,
                    fixture.echeanceId()
                );
                assertNotNull(totalConfirme);
                assertEquals(0, new BigDecimal("3000.00").compareTo(totalConfirme));

                assertEquals(
                    1,
                    jdbc.queryForObject(
                        "SELECT COUNT(*) FROM outbox_events WHERE type_agregat = 'PAIEMENT' AND agregat_id = ? AND type_evenement = 'PAIEMENT_CONFIRME'",
                        Integer.class,
                        fixture.paiementAId()
                    )
                );
                assertEquals(
                    0,
                    jdbc.queryForObject(
                        "SELECT COUNT(*) FROM outbox_events WHERE type_agregat = 'PAIEMENT' AND agregat_id = ?",
                        Integer.class,
                        fixture.paiementBId()
                    )
                );
            } finally {
                autoriserCommit.countDown();
            }
        } finally {
            nettoyerFixture(tx, fixture, emailGestionnaire, emailProprietaire, emailLocataire);
        }
    }

    @Test
    void deuxCallbacksConcurrentsAvecMemeReferenceExterneSontIdempotentsS3() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 18);
        String emailGestionnaire = "gest-s3-" + tag + "@example.invalid";
        String emailProprietaire = "prop-s3-" + tag + "@example.invalid";
        String emailLocataire = "loc-s3-" + tag + "@example.invalid";
        String refExterne = "EXT-S3-" + tag;

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        FixtureC3 fixture = tx.execute(status -> insererFixture(
            tag,
            emailGestionnaire,
            emailProprietaire,
            emailLocataire,
            false
        ));
        assertNotNull(fixture);

        PaymentCallbackRequest callback = new PaymentCallbackRequest(
            refExterne,
            fixture.echeanceId(),
            new BigDecimal("4800.00"),
            StatutPaiement.CONFIRME,
            "Simulation S3 concurrente"
        );

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            CountDownLatch verrouAcquis = new CountDownLatch(1);
            CountDownLatch tentativeConcurrente = new CountDownLatch(1);
            CountDownLatch autoriserCommit = new CountDownLatch(1);

            try {
                Future<PaymentCallbackResponse> threadPremier = pool.submit(() ->
                    tx.execute(status -> {
                        PaymentCallbackResponse reponse = paiementService.traiterCallback(callback);
                        verrouAcquis.countDown();
                        attendre(autoriserCommit);
                        return reponse;
                    })
                );

                attendre(verrouAcquis);

                Future<PaymentCallbackResponse> threadDoublon = pool.submit(() -> {
                    tentativeConcurrente.countDown();
                    return paiementService.traiterCallback(callback);
                });

                attendre(tentativeConcurrente);

                assertThrows(
                    TimeoutException.class,
                    () -> threadDoublon.get(300, TimeUnit.MILLISECONDS)
                );

                autoriserCommit.countDown();

                PaymentCallbackResponse premiereReponse = threadPremier.get(10, TimeUnit.SECONDS);
                PaymentCallbackResponse secondeReponse = threadDoublon.get(10, TimeUnit.SECONDS);

                assertFalse(premiereReponse.dejaTraite());
                assertEquals(StatutPaiement.CONFIRME, premiereReponse.statut());
                assertTrue(secondeReponse.dejaTraite());
                assertEquals(StatutPaiement.CONFIRME, secondeReponse.statut());

                assertEquals(
                    1,
                    jdbc.queryForObject(
                        "SELECT COUNT(*) FROM paiements WHERE reference_externe = ?",
                        Integer.class,
                        refExterne
                    )
                );
                Long paiementId = jdbc.queryForObject(
                    "SELECT id FROM paiements WHERE reference_externe = ?",
                    Long.class,
                    refExterne
                );
                assertEquals(
                    1,
                    jdbc.queryForObject(
                        "SELECT COUNT(*) FROM outbox_events WHERE type_agregat = 'PAIEMENT' AND agregat_id = ? AND type_evenement = 'PAIEMENT_CONFIRME'",
                        Integer.class,
                        paiementId
                    )
                );
            } finally {
                autoriserCommit.countDown();
            }
        } finally {
            nettoyerFixture(tx, fixture, emailGestionnaire, emailProprietaire, emailLocataire);
        }
    }

    private FixtureC3 insererFixture(
            String tag,
            String emailGestionnaire,
            String emailProprietaire,
            String emailLocataire,
            boolean creerPaiementsDeclares) {

        long gestionnaireId = insererUtilisateur(emailGestionnaire, "GESTIONNAIRE");
        long proprietaireId = insererUtilisateur(emailProprietaire, "PROPRIETAIRE");
        long locataireId = insererUtilisateur(emailLocataire, "LOCATAIRE");

        String refBien = "BIEN-C3-" + tag;
        jdbc.update(
            "INSERT INTO biens(reference, proprietaire_id, adresse, ville, type, surface, actif) VALUES (?, ?, '45 Avenue Concurrence C3', 'El Jadida', 'APPARTEMENT', 85, 1)",
            refBien,
            proprietaireId
        );
        long bienId = jdbc.queryForObject("SELECT id FROM biens WHERE reference = ?", Long.class, refBien);

        Timestamp maintenant = Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC));
        String refContrat = "CTR-C3-" + tag;
        jdbc.update(
            "INSERT INTO contrats(reference, bien_id, locataire_id, gestionnaire_id, statut, cree_le) VALUES (?, ?, ?, ?, 'ACTIF', ?)",
            refContrat,
            bienId,
            locataireId,
            gestionnaireId,
            maintenant
        );
        long contratId = jdbc.queryForObject("SELECT id FROM contrats WHERE reference = ?", Long.class, refContrat);

        jdbc.update(
            "INSERT INTO versions_contrat(contrat_id, numero, date_debut, date_fin, loyer, charges, jour_echeance, statut, date_effet, auteur_id, motif, cree_le) "
                + "VALUES (?, 1, ?, ?, 4300.00, 500.00, 5, 'VALIDEE', ?, ?, 'Seed test concurrence C3', ?)",
            contratId,
            Date.valueOf(LocalDate.of(2031, 5, 1)),
            Date.valueOf(LocalDate.of(2032, 4, 30)),
            Date.valueOf(LocalDate.of(2031, 5, 1)),
            gestionnaireId,
            maintenant
        );

        jdbc.update(
            "INSERT INTO echeances(contrat_id, periode, montant, date_limite) VALUES (?, '2031-05', 4800.00, ?)",
            contratId,
            Date.valueOf(LocalDate.of(2031, 5, 5))
        );
        long echeanceId = jdbc.queryForObject(
            "SELECT id FROM echeances WHERE contrat_id = ? AND periode = '2031-05'",
            Long.class,
            contratId
        );

        Long paiementAId = null;
        Long paiementBId = null;
        if (creerPaiementsDeclares) {
            String refA = "PAY-A-" + tag;
            String refB = "PAY-B-" + tag;
            jdbc.update(
                "INSERT INTO paiements(echeance_id, montant, statut, reference_externe, mode_paiement, motif, date_versement) "
                    + "VALUES (?, 3000.00, 'DECLARE', ?, 'VIREMENT', 'Versement A', ?)",
                echeanceId,
                refA,
                maintenant
            );
            jdbc.update(
                "INSERT INTO paiements(echeance_id, montant, statut, reference_externe, mode_paiement, motif, date_versement) "
                    + "VALUES (?, 3000.00, 'DECLARE', ?, 'VIREMENT', 'Versement B', ?)",
                echeanceId,
                refB,
                maintenant
            );
            paiementAId = jdbc.queryForObject("SELECT id FROM paiements WHERE reference_externe = ?", Long.class, refA);
            paiementBId = jdbc.queryForObject("SELECT id FROM paiements WHERE reference_externe = ?", Long.class, refB);
        }

        return new FixtureC3(bienId, contratId, echeanceId, paiementAId, paiementBId);
    }

    private long insererUtilisateur(String email, String roleNom) {
        jdbc.update(
            "INSERT INTO utilisateurs(email, actif, role_id) VALUES (?, 1, (SELECT id FROM roles WHERE nom = ?))",
            email,
            roleNom
        );
        return jdbc.queryForObject("SELECT id FROM utilisateurs WHERE email = ?", Long.class, email);
    }

    private void nettoyerFixture(
            TransactionTemplate tx,
            FixtureC3 fixture,
            String emailGestionnaire,
            String emailProprietaire,
            String emailLocataire) {

        tx.executeWithoutResult(status -> {
            jdbc.update(
                "DELETE FROM outbox_events WHERE type_agregat = 'PAIEMENT' AND agregat_id IN (SELECT id FROM paiements WHERE echeance_id = ?)",
                fixture.echeanceId()
            );
            jdbc.update("DELETE FROM paiements WHERE echeance_id = ?", fixture.echeanceId());
            jdbc.update("DELETE FROM journaux_audit WHERE contrat_id = ?", fixture.contratId());
            jdbc.update("DELETE FROM echeances WHERE id = ?", fixture.echeanceId());
            jdbc.update("DELETE FROM versions_contrat WHERE contrat_id = ?", fixture.contratId());
            jdbc.update("DELETE FROM contrats WHERE id = ?", fixture.contratId());
            jdbc.update("DELETE FROM biens WHERE id = ?", fixture.bienId());
            jdbc.update(
                "DELETE FROM utilisateurs WHERE email IN (?, ?, ?)",
                emailGestionnaire,
                emailProprietaire,
                emailLocataire
            );
        });
    }

    private static void authentifier(String email) {
        SecurityContextHolder.getContext().setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(email, null, List.of())
        );
    }

    private static void attendre(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS), "Délai d'attente dépassé sur le test C3.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Thread interrompu pendant le test C3.", e);
        }
    }

    private record FixtureC3(
        long bienId,
        long contratId,
        long echeanceId,
        Long paiementAId,
        Long paiementBId
    ) {}
}
