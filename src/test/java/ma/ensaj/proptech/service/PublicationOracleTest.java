package ma.ensaj.proptech.service;

import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import ma.ensaj.proptech.exception.ConflitMetierException;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"spring.flyway.enabled=false", "spring.sql.init.mode=never",
        "spring.jpa.hibernate.ddl-auto=validate", "spring.jpa.show-sql=false", "proptech.annonces.veille-active=false"})
@EnabledIfSystemProperty(named="proptech.publication.oracle", matches="true")
class PublicationOracleTest {
    @Autowired JdbcTemplate db;
    @Autowired PlatformTransactionManager transactions;
    @Autowired AnnonceService service;
    @Autowired AnnonceRepository annonces;

    private final String tag = UUID.randomUUID().toString();
    private final String email = "agent-" + tag + "@example.invalid";
    private final String proprietaire = "proprio-" + tag + "@example.invalid";
    private final LocalDate date = LocalDate.of(2030, 4, 15);
    private long bien, premier, second;

    @BeforeEach void verifierCible() {
        assertEquals("PROPTECH/FREEPDB1", db.queryForObject(
                "select sys_context('USERENV','SESSION_USER')||'/'||sys_context('USERENV','CON_NAME') from dual", String.class));
    }

    private long utilisateur(String adresse, String role) {
        db.update("insert into utilisateurs(email,actif,role_id) values (?,1,(select id from roles where nom=?))", adresse, role);
        return db.queryForObject("select id from utilisateurs where email=?", Long.class, adresse);
    }

    private long brouillon(long agent, String titre) {
        db.update("insert into annonces(bien_id,agent_id,titre,conditions,loyer,charges,date_disponibilite,statut) "
                + "values (?,?,?,'Location annuelle',1500,0,?,'BROUILLON')", bien, agent, titre, date);
        return db.queryForObject("select id from annonces where bien_id=? and titre=?", Long.class, bien, titre);
    }

    private void preparer() {
        long agent = utilisateur(email, "AGENT");
        long proprio = utilisateur(proprietaire, "PROPRIETAIRE");
        db.update("insert into biens(reference,proprietaire_id,adresse,ville,type,surface,actif) "
                + "values (?,?,'Adresse de test','El Jadida','APPARTEMENT',70,1)", tag, proprio);
        bien = db.queryForObject("select id from biens where reference=?", Long.class, tag);
        db.update("insert into affectations_agents_biens(bien_id,agent_id,actif) values (?,?,1)", bien, agent);
        premier = brouillon(agent, "Premier"); second = brouillon(agent, "Second");
    }

    private void connecter() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(email, null, java.util.List.of()));
    }
    @AfterEach void deconnecter() { SecurityContextHolder.clearContext(); }

    @Test void periodesInclusivesOuOuvertesEtIndisponibiliteNonBloquante() {
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            preparer();
            db.update("insert into disponibilites(bien_id,debut,fin,motif,bloquante) values (?,?,?,'Test',1)",
                    bien, date, date.plusDays(2));
            db.update("insert into disponibilites(bien_id,debut,motif,bloquante) values (?,?,'Test',1)", bien, date.plusDays(4));
            db.update("insert into disponibilites(bien_id,debut,motif,bloquante) values (?,?,'Test',0)", bien, date.minusDays(1));
            for (int i : new int[]{0,1,2,4,365}) assertEquals(1, annonces.compterIndisponibilites(bien, date.plusDays(i)));
            for (int i : new int[]{-1,3}) assertEquals(0, annonces.compterIndisponibilites(bien, date.plusDays(i)));
            connecter();
            var refus = assertThrows(ConflitMetierException.class, () -> service.publier(premier));
            assertTrue(refus.getMessage().contains("indisponible"));
        });
    }

    @Test void publicationPersisteSurLaMemeLigneDansLaTransaction() {
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            preparer(); connecter();
            assertEquals(premier, service.publier(premier).id());
            annonces.flush();
            assertEquals("PUBLIEE", db.queryForObject("select statut from annonces where id=?", String.class, premier));
            var refus = assertThrows(ConflitMetierException.class, () -> service.publier(second));
            assertTrue(refus.getMessage().contains("déjà publiée"));
        });
    }

    private boolean visible(String ville, String type, String budget, String surface, LocalDate jour) {
        var filtre = new ma.ensaj.proptech.dto.request.FiltreCatalogue(ville, type,
                budget == null ? null : new java.math.BigDecimal(budget),
                surface == null ? null : new java.math.BigDecimal(surface), jour);
        return service.catalogue(filtre, 0, 100).stream().anyMatch(a -> a.id() == premier);
    }

    @Test void parcoursCompletBrouillonPublicationCatalogueEtDesactivation() {
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            preparer(); connecter();
            var f = new ma.ensaj.proptech.dto.request.AnnonceFormulaire();
            f.setBienId(bien); f.setTitre("Visite du parcours F2");
            var initiale = service.creerBrouillon(f);
            premier = initiale.id();
            assertEquals(2, initiale.completude());
            assertFalse(visible(null,null,null,null,null));
            f.setConditions("Location annuelle"); f.setLoyer(new java.math.BigDecimal("2400"));
            f.setCharges(new java.math.BigDecimal("100")); f.setDateDisponibilite(date);
            assertEquals(6, service.modifierBrouillon(premier, f).completude());
            assertEquals(premier, service.publier(premier).id());
            assertTrue(visible(" el jadida ","appartement","2500","70",date));
            assertFalse(visible("Rabat",null,null,null,null));
            assertFalse(visible(null,"DUPLEX",null,null,null));
            assertFalse(visible(null,null,"2499.99",null,null));
            assertFalse(visible(null,null,null,"70.01",null));
            assertFalse(visible(null,null,null,null,date.minusDays(1)));
            assertEquals(ma.ensaj.proptech.entity.StatutAnnonce.DESACTIVEE, service.desactiver(premier).statut());
            assertFalse(visible(null,null,null,null,null));
            var liste = service.listerMesAnnonces(ma.ensaj.proptech.entity.StatutAnnonce.DESACTIVEE,0,20);
            assertEquals(premier, liste.getContent().getFirst().id());
            assertTrue(service.listerMesBrouillons(0,20).stream().noneMatch(a -> a.id() == premier));
            assertEquals(second, service.publier(second).id());
        });
    }

    @Test void indisponibiliteAjouteeApresPublicationMasquePuisDesactive() {
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            preparer(); connecter(); service.publier(premier); annonces.flush();
            db.update("insert into disponibilites(bien_id,debut,motif,bloquante) values (?,?,'Test F2',1)", bien,date.plusDays(1));
            assertTrue(visible(null,null,null,null,date));
            assertFalse(visible(null,null,null,null,date.plusDays(1)));
            db.update("insert into disponibilites(bien_id,debut,fin,motif,bloquante) values (?,?,?,'Test F2',1)",bien,date,date);
            assertFalse(visible(null,null,null,null,null));
            assertTrue(annonces.trouverIncompatibles(org.springframework.data.domain.PageRequest.of(0,100)).contains(premier));
            service.desactiverSiIncompatible(premier); annonces.flush();
            assertEquals("DESACTIVEE",db.queryForObject("select statut from annonces where id=?",String.class,premier));
        });
    }

    // Seul ce scénario exige des fixtures commitées, visibles des deux connexions.
    @Test @EnabledIfSystemProperty(named="proptech.publication.concurrente", matches="true")
    void deuxTransactionsPourDeuxBrouillonsDuMemeBien() throws Exception {
        var tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(s -> preparer());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var verrouAcquis = new CountDownLatch(1);
            var tentative = new CountDownLatch(1);
            var autoriserCommit = new CountDownLatch(1);
            try {
                var gagnant = pool.submit(() -> {
                    connecter();
                    try {
                        tx.executeWithoutResult(s -> {
                            service.publier(premier);
                            verrouAcquis.countDown();
                            attendre(autoriserCommit);
                        });
                    } finally { deconnecter(); }
                });
                attendre(verrouAcquis);
                var concurrent = pool.submit(() -> {
                    connecter();
                    try {
                        tentative.countDown();
                        return assertThrows(ConflitMetierException.class, () -> service.publier(second));
                    } finally { deconnecter(); }
                });
                attendre(tentative);
                assertThrows(TimeoutException.class, () -> concurrent.get(300, TimeUnit.MILLISECONDS));
                autoriserCommit.countDown();
                gagnant.get(10, TimeUnit.SECONDS);
                assertTrue(concurrent.get(10, TimeUnit.SECONDS).getMessage().contains("déjà publiée"));
                assertEquals(1, db.queryForObject("select count(*) from annonces where bien_id=? and statut='PUBLIEE'", Integer.class, bien));
                assertEquals("BROUILLON", db.queryForObject("select statut from annonces where id=?", String.class, second));
            } finally { autoriserCommit.countDown(); }
        } finally {
            tx.executeWithoutResult(s -> {
                db.update("delete from annonces where id in (?,?) and bien_id=?", premier, second, bien);
                db.update("delete from affectations_agents_biens where bien_id=?", bien);
                db.update("delete from biens where id=? and reference=?", bien, tag);
                db.update("delete from utilisateurs where email in (?,?)", email, proprietaire);
            });
        }
    }

    private static void attendre(CountDownLatch signal) {
        try { assertTrue(signal.await(10, TimeUnit.SECONDS), "Délai du test de concurrence dépassé"); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
    }
}
