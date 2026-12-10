package ma.ensaj.proptech.integration.persistence;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.exception.ArchivageBienException;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.service.BienService;
import ma.ensaj.proptech.service.EquipementService;
import ma.ensaj.proptech.service.archivage.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Les guards permissifs n'existent que dans ce contexte de test, jamais en production. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(BienArchivageIntegrationTest.GuardConfiguration.class)
@Tag("external")
@Transactional
class BienArchivageIntegrationTest {
    @Autowired private BienService service;
    @Autowired private EquipementService equipements;
    @Autowired private BienRepository biens;
    @Autowired private UtilisateurRepository utilisateurs;
    @Autowired private RoleRepository roles;
    @Autowired private EntityManager em;
    @Autowired private MockMvc mvc;
    @Autowired private TestChecks checks;
    private Bien bien;
    private Utilisateur gestionnaire;
    private Long documentId;
    private Long equipementId;
    private Long affectationId;
    private Long disponibiliteId;

    @BeforeEach
    void setUp() {
        checks.blocages.clear();
        gestionnaire = utilisateur("GESTIONNAIRE");
        var proprietaire = utilisateur("PROPRIETAIRE");
        bien = new Bien();
        bien.setReference("ARCHIVE-TEST-" + UUID.randomUUID());
        bien.setProprietaire(proprietaire);
        bien.setAdresse("Adresse de test");
        bien.setVille("El Jadida");
        bien.setType("APPARTEMENT");
        bien.setSurface(new BigDecimal("90.00"));
        biens.saveAndFlush(bien);
        var equipement = new Equipement();
        equipement.setBien(bien);
        equipement.setNom("Équipement historique");
        equipement.setEtat("Bon");
        em.persist(equipement);
        equipementId = equipement.getId();
        var document = new Document();
        document.setBien(bien);
        document.setAuteur(gestionnaire);
        document.setContexte(ContexteDocument.BIEN);
        document.setNomOriginal("archive.pdf");
        document.setCleStockage(UUID.randomUUID() + ".pdf");
        document.setTypeContenu("application/pdf");
        document.setTailleOctets(12);
        document.setCreeLe(LocalDateTime.now());
        em.persist(document);
        documentId = document.getId();
        var affectation = new AffectationAgentBien();
        affectation.setBien(bien);
        affectation.setAgent(utilisateur("AGENT"));
        em.persist(affectation);
        affectationId = affectation.getId();
        var disponibilite = new Disponibilite();
        disponibilite.setBien(bien);
        disponibilite.setDebut(java.time.LocalDate.of(2026, 1, 1));
        disponibilite.setFin(java.time.LocalDate.of(2026, 1, 2));
        disponibilite.setMotif("Historique de test");
        em.persist(disponibilite);
        disponibiliteId = disponibilite.getId();
        em.flush();
        em.clear();
        gestionnaire = utilisateurs.findById(gestionnaire.getId()).orElseThrow();
        bien = biens.findById(bien.getId()).orElseThrow();
        authentifier(gestionnaire);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    private Utilisateur utilisateur(String role) {
        var u = new Utilisateur();
        u.setEmail(UUID.randomUUID() + "@example.com");
        u.setRole(roles.findByNom(role).orElseThrow());
        return utilisateurs.saveAndFlush(u);
    }

    private void authentifier(Utilisateur u) {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(u.getEmail(), "unused", java.util.List.of()));
    }

    @Test
    void shouldArchiveInOracleAndPreserveHistoricalDataAndActiveFilters() {
        Long id = bien.getId();
        service.archiver(id);
        em.flush();
        em.clear();
        assertFalse(biens.findById(id).orElseThrow().isActif());
        assertNotNull(em.find(Document.class, documentId));
        assertNotNull(em.find(Equipement.class, equipementId));
        assertTrue(em.find(AffectationAgentBien.class, affectationId).isActif());
        assertNotNull(em.find(Disponibilite.class, disponibiliteId));
        assertEquals(equipementId, equipements.findById(id, equipementId).id());
        assertFalse(service.findById(id).actif());
        assertTrue(biens.findByActifTrue(org.springframework.data.domain.Pageable.unpaged())
            .stream().noneMatch(b -> b.getId().equals(id)));
        assertTrue(biens.findByProprietaire_IdAndActifTrue(bien.getProprietaire().getId(),
            org.springframework.data.domain.Pageable.unpaged()).isEmpty());
        service.archiver(id);
    }

    @Test
    void shouldKeepOracleStateAndHistoryOnConflict() {
        checks.blocages.add(DependanceArchivage.CONTRATS);
        assertThrows(ArchivageBienException.class, () -> service.archiver(bien.getId()));
        em.clear();
        assertTrue(biens.findById(bien.getId()).orElseThrow().isActif());
        assertNotNull(em.find(Document.class, documentId));
        assertNotNull(em.find(Equipement.class, equipementId));
    }

    @Test
    void shouldRejectInactiveGestionnaireFromCurrentDatabaseState() {
        gestionnaire.setActif(false);
        em.flush();
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            () -> service.archiver(bien.getId()));
        assertTrue(bien.isActif());
    }

    @Test
    void shouldRejectNonGestionnaireFromCurrentDatabaseState() {
        authentifier(utilisateur("CANDIDAT"));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            () -> service.archiver(bien.getId()));
        assertTrue(bien.isActif());
    }

    @Test
    void shouldReturn401ThroughRealSecurityFilterChain() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(delete("/api/biens/{id}", bien.getId())).andExpect(status().isUnauthorized());
        assertTrue(bien.isActif());
    }

    @Test
    void shouldReturn204ThroughRealSecurityAndDatabaseChecks() throws Exception {
        mvc.perform(delete("/api/biens/{id}", bien.getId())
            .with(jwt().jwt(j -> j.subject(gestionnaire.getEmail()))))
            .andExpect(status().isNoContent()).andExpect(content().string(""));
        assertFalse(bien.isActif());
    }

    @Test
    void shouldRejectForgedManagerAuthorityForCandidate() throws Exception {
        var candidat = utilisateur("CANDIDAT");
        mvc.perform(delete("/api/biens/{id}", bien.getId())
            .with(jwt().jwt(j -> j.subject(candidat.getEmail()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("GESTIONNAIRE"))))
            .andExpect(status().isForbidden());
        assertTrue(bien.isActif());
    }

    @Test
    void shouldReturn403ForDisabledManagerEvenWithManagerAuthority() throws Exception {
        gestionnaire.setActif(false);
        em.flush();
        mvc.perform(delete("/api/biens/{id}", bien.getId())
            .with(jwt().jwt(j -> j.subject(gestionnaire.getEmail()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("GESTIONNAIRE"))))
            .andExpect(status().isForbidden());
        assertTrue(bien.isActif());
    }

    static class TestChecks {
        final EnumSet<DependanceArchivage> blocages = EnumSet.noneOf(DependanceArchivage.class);
    }

    @TestConfiguration
    static class GuardConfiguration {
        @Bean TestChecks testChecks() { return new TestChecks(); }
        @Bean BienArchiveGuard contrats(TestChecks c, EntityManager em) { return guard(DependanceArchivage.CONTRATS, c, em); }
        @Bean BienArchiveGuard annonces(TestChecks c, EntityManager em) { return guard(DependanceArchivage.ANNONCES, c, em); }
        @Bean BienArchiveGuard visites(TestChecks c, EntityManager em) { return guard(DependanceArchivage.VISITES, c, em); }
        @Bean BienArchiveGuard candidatures(TestChecks c, EntityManager em) { return guard(DependanceArchivage.CANDIDATURES, c, em); }
        @Bean BienArchiveGuard incidents(TestChecks c, EntityManager em) { return guard(DependanceArchivage.INCIDENTS, c, em); }
        @Bean BienArchiveGuard interventions(TestChecks c, EntityManager em) { return guard(DependanceArchivage.INTERVENTIONS, c, em); }

        private BienArchiveGuard guard(DependanceArchivage domaine, TestChecks checks, EntityManager em) {
            return new BienArchiveGuard() {
                public DependanceArchivage dependance() { return domaine; }
                public boolean estBloquant(Long id) {
                    assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
                    assertFalse(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
                    var b = em.find(Bien.class, id);
                    assertTrue(b.getReference().startsWith("ARCHIVE-TEST-"));
                    assertEquals(LockModeType.PESSIMISTIC_WRITE, em.getLockMode(b));
                    return checks.blocages.contains(domaine);
                }
            };
        }
    }
}
