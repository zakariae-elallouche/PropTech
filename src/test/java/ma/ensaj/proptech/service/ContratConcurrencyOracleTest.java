package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

import ma.ensaj.proptech.exception.ConflitContratException;

/**
 * Test d'intégration Oracle réel prouvant la règle de concurrence C1 :
 * deux signatures concurrentes sur le même Bien et des périodes qui se chevauchent
 * sont sérialisées par le verrou pessimiste {@code SELECT ... FOR UPDATE} sur {@code biens}.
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
class ContratConcurrencyOracleTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ContratService contratService;

    @AfterEach
    void nettoyerContexteSecurite() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void deuxSignaturesConcurrentesSurLeMemeBienSerialisentParVerrouOracleC1() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 18);
        String emailGestionnaire = "gest-c1-" + tag + "@example.invalid";
        String emailProprietaire = "prop-c1-" + tag + "@example.invalid";
        String emailLocataire = "loc-c1-" + tag + "@example.invalid";
        String refBien = "BIEN-C1-" + tag;
        String refContratA = "CTR-C1-A-" + tag;
        String refContratB = "CTR-C1-B-" + tag;

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        FixtureC1 fixture = tx.execute(status -> insererFixture(
            emailGestionnaire,
            emailProprietaire,
            emailLocataire,
            refBien,
            refContratA,
            refContratB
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
                            contratService.signer(fixture.contratAId());
                            verrouAcquis.countDown();
                            attendre(autoriserCommit);
                        });
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                attendre(verrouAcquis);

                Future<ConflitContratException> threadConcurrent = pool.submit(() -> {
                    authentifier(emailGestionnaire);
                    try {
                        tentativeConcurrente.countDown();
                        return assertThrows(
                            ConflitContratException.class,
                            () -> contratService.signer(fixture.contratBId())
                        );
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                attendre(tentativeConcurrente);

                // Preuve directe du verrou Oracle : le thread 2 reste bloqué tant que le thread 1 n'a pas commité.
                assertThrows(
                    TimeoutException.class,
                    () -> threadConcurrent.get(300, TimeUnit.MILLISECONDS)
                );

                autoriserCommit.countDown();

                threadGagnant.get(10, TimeUnit.SECONDS);
                ConflitContratException conflit = threadConcurrent.get(10, TimeUnit.SECONDS);
                assertNotNull(conflit);

                assertEquals(
                    1,
                    jdbc.queryForObject(
                        "SELECT COUNT(*) FROM contrats WHERE bien_id = ? AND statut = 'SIGNE'",
                        Integer.class,
                        fixture.bienId()
                    )
                );
                assertEquals(
                    "SIGNE",
                    jdbc.queryForObject(
                        "SELECT statut FROM contrats WHERE id = ?",
                        String.class,
                        fixture.contratAId()
                    )
                );
                assertEquals(
                    "VALIDE",
                    jdbc.queryForObject(
                        "SELECT statut FROM contrats WHERE id = ?",
                        String.class,
                        fixture.contratBId()
                    )
                );
                assertEquals(
                    1,
                    jdbc.queryForObject(
                        "SELECT COUNT(*) FROM journaux_audit WHERE contrat_id = ? AND action = 'SIGNATURE_CONTRAT'",
                        Integer.class,
                        fixture.contratAId()
                    )
                );
                assertEquals(
                    0,
                    jdbc.queryForObject(
                        "SELECT COUNT(*) FROM journaux_audit WHERE contrat_id = ?",
                        Integer.class,
                        fixture.contratBId()
                    )
                );
                assertEquals(
                    1,
                    jdbc.queryForObject(
                        "SELECT COUNT(*) FROM outbox_events WHERE type_agregat = 'CONTRAT' AND agregat_id = ? AND type_evenement = 'CONTRAT_SIGNE'",
                        Integer.class,
                        fixture.contratAId()
                    )
                );
                assertEquals(
                    0,
                    jdbc.queryForObject(
                        "SELECT COUNT(*) FROM outbox_events WHERE type_agregat = 'CONTRAT' AND agregat_id = ?",
                        Integer.class,
                        fixture.contratBId()
                    )
                );
            } finally {
                autoriserCommit.countDown();
            }
        } finally {
            nettoyerFixture(tx, fixture, emailGestionnaire, emailProprietaire, emailLocataire);
        }
    }

    private FixtureC1 insererFixture(
            String emailGestionnaire,
            String emailProprietaire,
            String emailLocataire,
            String refBien,
            String refContratA,
            String refContratB) {

        long gestionnaireId = insererUtilisateur(emailGestionnaire, "GESTIONNAIRE");
        long proprietaireId = insererUtilisateur(emailProprietaire, "PROPRIETAIRE");
        long locataireId = insererUtilisateur(emailLocataire, "LOCATAIRE");

        jdbc.update(
            "INSERT INTO biens(reference, proprietaire_id, adresse, ville, type, surface, actif) VALUES (?, ?, '12 Rue Concurrence C1', 'El Jadida', 'APPARTEMENT', 75, 1)",
            refBien,
            proprietaireId
        );
        long bienId = jdbc.queryForObject("SELECT id FROM biens WHERE reference = ?", Long.class, refBien);

        Timestamp maintenant = Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC));

        long contratAId = insererContratAvecVersion(
            refContratA,
            bienId,
            locataireId,
            gestionnaireId,
            LocalDate.of(2031, 1, 1),
            LocalDate.of(2031, 12, 31),
            new BigDecimal("4000.00"),
            new BigDecimal("500.00"),
            maintenant
        );
        long contratBId = insererContratAvecVersion(
            refContratB,
            bienId,
            locataireId,
            gestionnaireId,
            LocalDate.of(2031, 6, 1),
            LocalDate.of(2032, 5, 31),
            new BigDecimal("4200.00"),
            new BigDecimal("500.00"),
            maintenant
        );

        return new FixtureC1(bienId, contratAId, contratBId);
    }

    private long insererUtilisateur(String email, String roleNom) {
        jdbc.update(
            "INSERT INTO utilisateurs(email, actif, role_id) VALUES (?, 1, (SELECT id FROM roles WHERE nom = ?))",
            email,
            roleNom
        );
        return jdbc.queryForObject("SELECT id FROM utilisateurs WHERE email = ?", Long.class, email);
    }

    private long insererContratAvecVersion(
            String reference,
            long bienId,
            long locataireId,
            long gestionnaireId,
            LocalDate debut,
            LocalDate fin,
            BigDecimal loyer,
            BigDecimal charges,
            Timestamp creeLe) {

        jdbc.update(
            "INSERT INTO contrats(reference, bien_id, locataire_id, gestionnaire_id, statut, cree_le) VALUES (?, ?, ?, ?, 'VALIDE', ?)",
            reference,
            bienId,
            locataireId,
            gestionnaireId,
            creeLe
        );
        long contratId = jdbc.queryForObject("SELECT id FROM contrats WHERE reference = ?", Long.class, reference);

        jdbc.update(
            "INSERT INTO versions_contrat(contrat_id, numero, date_debut, date_fin, loyer, charges, jour_echeance, statut, date_effet, auteur_id, motif, cree_le) "
                + "VALUES (?, 1, ?, ?, ?, ?, 5, 'VALIDEE', ?, ?, 'Seed test concurrence C1', ?)",
            contratId,
            Date.valueOf(debut),
            Date.valueOf(fin),
            loyer,
            charges,
            Date.valueOf(debut),
            gestionnaireId,
            creeLe
        );
        return contratId;
    }

    private void nettoyerFixture(
            TransactionTemplate tx,
            FixtureC1 fixture,
            String emailGestionnaire,
            String emailProprietaire,
            String emailLocataire) {

        tx.executeWithoutResult(status -> {
            jdbc.update(
                "DELETE FROM outbox_events WHERE type_agregat = 'CONTRAT' AND agregat_id IN (?, ?)",
                fixture.contratAId(),
                fixture.contratBId()
            );
            jdbc.update(
                "DELETE FROM journaux_audit WHERE contrat_id IN (?, ?)",
                fixture.contratAId(),
                fixture.contratBId()
            );
            jdbc.update(
                "DELETE FROM echeances WHERE contrat_id IN (?, ?)",
                fixture.contratAId(),
                fixture.contratBId()
            );
            jdbc.update(
                "DELETE FROM versions_contrat WHERE contrat_id IN (?, ?)",
                fixture.contratAId(),
                fixture.contratBId()
            );
            jdbc.update(
                "DELETE FROM contrats WHERE id IN (?, ?)",
                fixture.contratAId(),
                fixture.contratBId()
            );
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
            assertTrue(latch.await(10, TimeUnit.SECONDS), "Délai d'attente dépassé sur le test C1.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Thread interrompu pendant le test C1.", e);
        }
    }

    private record FixtureC1(long bienId, long contratAId, long contratBId) {}
}
