package ma.ensaj.proptech.service;

import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import ma.ensaj.proptech.repository.jpa.VisiteRepository;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"spring.flyway.enabled=false","spring.sql.init.mode=never",
        "proptech.annonces.veille-active=false","spring.jpa.hibernate.ddl-auto=validate"})
@EnabledIfSystemProperty(named="proptech.visites.oracle", matches="true")
@Transactional
class VisiteOracleTest {
    @Autowired JdbcTemplate db;
    @Autowired VisiteRepository visites;
    final String tag=UUID.randomUUID().toString();
    final LocalDateTime debut=LocalDateTime.of(2031,2,20,10,0);

    private long utilisateur(String role) {
        String email=role.toLowerCase(java.util.Locale.ROOT)+"-"+tag+"@example.invalid";
        db.update("insert into utilisateurs(email,actif,role_id) values (?,1,(select id from roles where nom=?))",email,role);
        return db.queryForObject("select id from utilisateurs where email=?",Long.class,email);
    }

    @Test void conflitsEtConsultationRespectentLesBornesEtLesDroits() {
        assertEquals("PROPTECH/FREEPDB1",db.queryForObject(
                "select sys_context('USERENV','SESSION_USER')||'/'||sys_context('USERENV','CON_NAME') from dual",String.class));
        long agent=utilisateur("AGENT"), candidat=utilisateur("CANDIDAT"), proprio=utilisateur("PROPRIETAIRE");
        db.update("insert into biens(reference,proprietaire_id,adresse,ville,type,surface,actif) values (?,?,'Adresse de test','Rabat','STUDIO',35,1)",tag,proprio);
        long bien=db.queryForObject("select id from biens where reference=?",Long.class,tag);
        db.update("insert into affectations_agents_biens(agent_id,bien_id,actif) values (?,?,1)",agent,bien);
        db.update("insert into annonces(bien_id,agent_id,titre,statut) values (?,?,'Test visites','BROUILLON')",bien,agent);
        long annonce=db.queryForObject("select id from annonces where bien_id=?",Long.class,bien);
        db.update("insert into visites(annonce_id,agent_id,candidat_id,debut,fin,statut) values (?,?,?,?,?,'DEMANDEE')",
                annonce,agent,candidat,debut,debut.plusHours(1));
        assertEquals(0,visites.compterConflits(agent,bien,debut,debut.plusMinutes(30)));
        db.update("update visites set statut='CONFIRMEE' where annonce_id=?",annonce);
        assertEquals(1,visites.compterConflits(agent,-1L,debut,debut.plusMinutes(30)));
        assertEquals(1,visites.compterConflits(-1L,bien,debut.plusMinutes(30),debut.plusHours(2)));
        assertEquals(0,visites.compterConflits(agent,bien,debut.plusHours(1),debut.plusHours(2)));
        var page=PageRequest.of(0,20);
        assertEquals(1,visites.findByCandidat_Id(candidat,page).getTotalElements());
        assertTrue(visites.findByCandidat_Id(agent,page).isEmpty());
        assertEquals(1,visites.trouverPourAgent(agent,page).getTotalElements());
        db.update("update affectations_agents_biens set actif=0 where bien_id=? and agent_id=?",bien,agent);
        assertTrue(visites.trouverPourAgent(agent,page).isEmpty());
        db.update("insert into disponibilites(bien_id,debut,motif,bloquante) values (?,?,'Test',1)",bien,debut.toLocalDate());
        assertEquals(0,visites.compterIndisponibilites(bien,debut.toLocalDate().minusDays(2),debut.toLocalDate().minusDays(1)));
        assertEquals(1,visites.compterIndisponibilites(bien,debut.toLocalDate().minusDays(1),debut.toLocalDate()));
    }

    @Autowired CandidatureService dossiers;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;

    @Test @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void indisponibiliteOutboxAnnuleLeDepotOracle() {
        assertEquals("PROPTECH/FREEPDB1",db.queryForObject("select sys_context('USERENV','SESSION_USER')||'/'||sys_context('USERENV','CON_NAME') from dual",String.class));
        org.junit.jupiter.api.Assumptions.assumeTrue(db.queryForObject("select count(*) from user_tables where table_name='OUTBOX_EVENTS'",Integer.class)==0);
        var tx=new org.springframework.transaction.support.TransactionTemplate(transactions);
        var annonceId=new java.util.concurrent.atomic.AtomicLong();
        try {
            assertThrows(org.springframework.transaction.UnexpectedRollbackException.class,()->tx.executeWithoutResult(statut->{
                long agent=utilisateur("AGENT"),candidat=utilisateur("CANDIDAT"),proprio=utilisateur("PROPRIETAIRE");
                db.update("insert into biens(reference,proprietaire_id,adresse,ville,type,surface,actif) values (?,?,'Test atomique','Rabat','STUDIO',35,1)",tag,proprio);
                long bien=db.queryForObject("select id from biens where reference=?",Long.class,tag);
                db.update("insert into affectations_agents_biens(agent_id,bien_id,actif) values (?,?,1)",agent,bien);
                db.update("insert into annonces(bien_id,agent_id,titre,statut,date_disponibilite) values (?,?,'Test atomique','PUBLIEE',?)",bien,agent,debut.toLocalDate());
                annonceId.set(db.queryForObject("select id from annonces where bien_id=?",Long.class,bien));
                var email=db.queryForObject("select email from utilisateurs where id=?",String.class,candidat);
                org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                        org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(email,null,java.util.List.of()));
                assertThrows(OutboxIndisponibleException.class,()->dossiers.deposer(new ma.ensaj.proptech.dto.request.DepotCandidature(annonceId.get(),"Test atomique")));
            }));
            assertEquals(0,db.queryForObject("select count(*) from candidatures where annonce_id=?",Integer.class,annonceId.get()));
            assertEquals(0,db.queryForObject("select count(*) from biens where reference=?",Integer.class,tag));
        } finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
    }
}
