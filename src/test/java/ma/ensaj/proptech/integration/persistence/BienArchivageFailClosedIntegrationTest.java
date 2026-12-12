package ma.ensaj.proptech.integration.persistence;

import java.math.BigDecimal;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.exception.ArchivageBienException;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.service.BienService;
import ma.ensaj.proptech.service.archivage.BienArchiveService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Contexte de production, sans aucun faux guard permissif. Aucune fixture n'est commitée. */
@SpringBootTest
@AutoConfigureMockMvc
@Tag("external")
class BienArchivageFailClosedIntegrationTest {
    @Autowired private BienArchiveService controles;
    @Autowired private BienService service;
    @Autowired private BienRepository biens;
    @Autowired private UtilisateurRepository utilisateurs;
    @Autowired private RoleRepository roles;
    @Autowired private EntityManager em;
    @Autowired private MockMvc mvc;
    @Autowired private PlatformTransactionManager transactionManager;

    @AfterEach
    void clearSecurity() { SecurityContextHolder.clearContext(); }

    @Test
    void shouldRejectGuardOrchestrationWithoutTransaction() {
        assertThrows(IllegalTransactionStateException.class, () -> controles.verifier(1L));
    }

    @Test
    void shouldFailClosedWithProductionWiringAndRollBackOracleTransaction() {
        Long[] ids = new Long[2];
        var tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            var u = new Utilisateur();
            u.setEmail(UUID.randomUUID() + "@example.com");
            u.setRole(roles.findByNom("GESTIONNAIRE").orElseThrow());
            utilisateurs.saveAndFlush(u);
            ids[0] = u.getId();
            var b = new Bien();
            b.setReference("ARCHIVE-TEST-" + UUID.randomUUID());
            // Propriétaire réel de test, aucun changement des données préexistantes.
            var p = new Utilisateur();
            p.setEmail(UUID.randomUUID() + "@example.com");
            p.setRole(roles.findByNom("PROPRIETAIRE").orElseThrow());
            utilisateurs.saveAndFlush(p);
            b.setProprietaire(p);
            b.setAdresse("Adresse de test"); b.setVille("El Jadida");
            b.setType("APPARTEMENT"); b.setSurface(BigDecimal.TEN);
            biens.saveAndFlush(b);
            ids[1] = b.getId();
            SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(u.getEmail(), "unused", java.util.List.of()));
            assertDoesNotThrow(() -> mvc.perform(delete("/api/biens/{id}", b.getId())
                .with(jwt().jwt(j -> j.subject(u.getEmail()))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.motifs.length()").value(6)));
            SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(u.getEmail(), "unused", java.util.List.of()));
            var ex = assertThrows(ArchivageBienException.class, () -> service.archiver(b.getId()));
            assertTrue(ex.isIndisponible());
            assertEquals(6, ex.getMotifs().size());
            assertTrue(b.isActif());
            // L'exception de service doit avoir marqué la transaction Oracle rollback-only.
            assertTrue(status.isRollbackOnly());
            status.setRollbackOnly();
        });
        tx.executeWithoutResult(status -> {
            assertFalse(utilisateurs.existsById(ids[0]));
            assertFalse(biens.existsById(ids[1]));
        });
    }
}
