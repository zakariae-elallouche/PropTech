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
@EnabledIfSystemProperty(named="proptech.visites.oracle", matches="true")
class ConfirmationOracleTest {
    @Autowired JdbcTemplate db;
    @Autowired PlatformTransactionManager transactions;
    @Autowired VisiteService service;
    @Autowired CandidatureService candidatures;
    @org.springframework.test.context.bean.override.mockito.MockitoBean ProducteurOutbox outbox;

    private final String tag = UUID.randomUUID().toString();
    private final String email = "agent-" + tag + "@example.invalid";
    private final String proprietaire = "proprio-" + tag + "@example.invalid";
    private final LocalDate date = LocalDate.now().plusMonths(2);
    private long agent, bien, premier, second, annonce, autreBien, autreAnnonce;

    @BeforeEach void verifierCible() {
        assertEquals("PROPTECH/FREEPDB1", db.queryForObject(
                "select sys_context('USERENV','SESSION_USER')||'/'||sys_context('USERENV','CON_NAME') from dual", String.class));
    }

    private long utilisateur(String adresse, String role) {
        db.update("insert into utilisateurs(email,actif,role_id) values (?,1,(select id from roles where nom=?))", adresse, role);
        return db.queryForObject("select id from utilisateurs where email=?", Long.class, adresse);
    }


    private void preparer(boolean biensDistincts) {
        agent=utilisateur(email,"AGENT");
        long proprio=utilisateur(proprietaire,"PROPRIETAIRE");
        long candidat=utilisateur("c-"+tag+"@example.invalid","CANDIDAT");
        var debut=date.atTime(10,0);
        db.update("insert into biens(reference,proprietaire_id,adresse,ville,type,surface,actif) values (?,?,'Test C2','Rabat','STUDIO',40,1)",tag,proprio);
        bien=db.queryForObject("select id from biens where reference=?",Long.class,tag);
        db.update("insert into affectations_agents_biens(bien_id,agent_id,actif) values (?,?,1)",bien,agent);
        db.update("insert into annonces(bien_id,agent_id,titre,conditions,loyer,charges,date_disponibilite,statut) values (?,?,'Test C2','Test',2000,0,?,'PUBLIEE')",bien,agent,date.plusDays(7));
        annonce=db.queryForObject("select id from annonces where bien_id=?",Long.class,bien);

        autreBien=bien; autreAnnonce=annonce;
        if(biensDistincts) {
            db.update("insert into biens(reference,proprietaire_id,adresse,ville,type,surface,actif) values (?,?,'Test C2','Rabat','STUDIO',40,1)","B-"+tag,proprio);
            autreBien=db.queryForObject("select id from biens where reference=?",Long.class,"B-"+tag);
            db.update("insert into affectations_agents_biens(bien_id,agent_id,actif) values (?,?,1)",autreBien,agent);
            db.update("insert into annonces(bien_id,agent_id,titre,conditions,loyer,charges,date_disponibilite,statut) values (?,?,'Test C2','Test',2000,0,?,'PUBLIEE')",autreBien,agent,date.plusDays(7));
            autreAnnonce=db.queryForObject("select id from annonces where bien_id=?",Long.class,autreBien);
        }
        db.update("insert into creneaux_agents(agent_id,debut,fin) values (?,?,?)",agent,debut,debut.plusHours(2));
        for(var heure : java.util.List.of(debut,debut.plusMinutes(15))) {
            db.update("insert into visites(annonce_id,agent_id,candidat_id,debut,fin,statut) values (?,?,?,?,?,'DEMANDEE')",heure.equals(debut)?annonce:autreAnnonce,agent,candidat,heure,heure.plusMinutes(30));
        }
        premier=db.queryForObject("select min(id) from visites where annonce_id=?",Long.class,annonce);
        second=db.queryForObject("select max(id) from visites where annonce_id=?",Long.class,autreAnnonce);
    }

    private void connecter() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(email, null, java.util.List.of()));
    }
    @AfterEach void deconnecter() { SecurityContextHolder.clearContext(); }

    // Seul ce scénario exige des fixtures commitées, visibles des deux connexions.
    @org.junit.jupiter.params.ParameterizedTest @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void deuxConfirmationsConcurrentesSurLaMemePlage(boolean biensDistincts) throws Exception {
        var tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(s -> preparer(biensDistincts));
        try (var pool = Executors.newFixedThreadPool(2)) {
            var verrouAcquis = new CountDownLatch(1);
            var tentative = new CountDownLatch(1);
            var autoriserCommit = new CountDownLatch(1);
            try {
                var gagnant = pool.submit(() -> {
                    connecter();
                    try {
                        tx.executeWithoutResult(s -> {
                            service.traiter(premier,ma.ensaj.proptech.entity.StatutVisite.CONFIRMEE,null);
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
                        return assertThrows(ConflitMetierException.class, () -> service.traiter(second,ma.ensaj.proptech.entity.StatutVisite.CONFIRMEE,null));
                    } finally { deconnecter(); }
                });
                attendre(tentative);
                assertThrows(TimeoutException.class, () -> concurrent.get(300, TimeUnit.MILLISECONDS));
                autoriserCommit.countDown();
                gagnant.get(10, TimeUnit.SECONDS);
                assertTrue(concurrent.get(10, TimeUnit.SECONDS).getMessage().contains("occupe déjà"));
                assertEquals(1, db.queryForObject("select count(*) from visites where annonce_id in (?,?) and statut='CONFIRMEE'", Integer.class, annonce,autreAnnonce));
                assertEquals("DEMANDEE", db.queryForObject("select statut from visites where id=?", String.class, second));
            } finally { autoriserCommit.countDown(); }
        } finally {
            tx.executeWithoutResult(s -> {
                db.update("delete from visites where annonce_id in (?,?)",annonce,autreAnnonce);
                db.update("delete from creneaux_agents where agent_id=?",agent);
                db.update("delete from annonces where id in (?,?)",annonce,autreAnnonce);
                db.update("delete from affectations_agents_biens where bien_id in (?,?)", bien,autreBien);
                db.update("delete from biens where id in (?,?) and reference in (?,?)", bien,autreBien,tag,"B-"+tag);
                db.update("delete from utilisateurs where email in (?,?,?)", email, proprietaire,"c-"+tag+"@example.invalid");
            });
        }
    }

    @Test @org.springframework.transaction.annotation.Transactional
    void parcoursCandidatEtAgentAvecOutboxSimulee() {
        preparer(false);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("c-"+tag+"@example.invalid",null,java.util.List.of()));
        var dossier=candidatures.deposer(new ma.ensaj.proptech.dto.request.DepotCandidature(annonce,"Disponible en matinée"));
        var h=date.atTime(11,0);
        var visite=service.demander(new ma.ensaj.proptech.dto.request.DemandeVisite(annonce,h,h.plusMinutes(20)));
        assertEquals(dossier.id(),candidatures.detail(dossier.id()).id());
        assertEquals(visite.id(),service.detail(visite.id()).id());
        connecter();
        assertEquals(ma.ensaj.proptech.entity.StatutVisite.CONFIRMEE,service.traiter(visite.id(),ma.ensaj.proptech.entity.StatutVisite.CONFIRMEE,null).statut());
        candidatures.decider(dossier.id(),new ma.ensaj.proptech.dto.request.DecisionCandidature(ma.ensaj.proptech.entity.StatutCandidature.EN_ETUDE,null));
        candidatures.decider(dossier.id(),new ma.ensaj.proptech.dto.request.DecisionCandidature(ma.ensaj.proptech.entity.StatutCandidature.REFUSEE,"Décision de test"));
        assertTrue(candidatures.consulter(0,20).stream().anyMatch(c->c.id().equals(dossier.id()) && c.statut()==ma.ensaj.proptech.entity.StatutCandidature.REFUSEE));
        org.mockito.Mockito.verify(outbox).enregistrer("CANDIDATURE",dossier.id(),annonce,ma.ensaj.proptech.entity.StatutCandidature.EN_ETUDE,ma.ensaj.proptech.entity.StatutCandidature.REFUSEE);
    }

    private static void attendre(CountDownLatch signal) {
        try { assertTrue(signal.await(10, TimeUnit.SECONDS), "Délai du test de concurrence dépassé"); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
    }
}
