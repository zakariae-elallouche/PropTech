package ma.ensaj.proptech.integration.persistence;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import jakarta.persistence.EntityManager;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.repository.jpa.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Tag("external")
class PatrimoineMvcIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired UtilisateurRepository utilisateurs;
    @Autowired RoleRepository roles;
    @Autowired BienRepository biens;
    @Autowired PasswordEncoder encoder;
    private final Map<String,Utilisateur> comptes = new HashMap<>();
    private Bien bien;
    private Bien autre;
    private Bien archive;
    private Long equipementId;
    private Long documentId;

    @BeforeEach
    void setUp() {
        for (String role : List.of("GESTIONNAIRE","PROPRIETAIRE","AGENT","CANDIDAT","LOCATAIRE","PRESTATAIRE")) {
            comptes.put(role, compte(role));
        }
        bien = bien(comptes.get("PROPRIETAIRE"),true);
        autre = bien(compte("PROPRIETAIRE"),true);
        archive = bien(comptes.get("PROPRIETAIRE"),false);
        affecter(bien); affecter(archive);
        var e = new Equipement(); e.setBien(bien); e.setNom("Four"); e.setEtat("Bon");
        em.persist(e); equipementId=e.getId();
        var doc = new Document(); doc.setBien(bien); doc.setAuteur(comptes.get("GESTIONNAIRE"));
        doc.setContexte(ContexteDocument.BIEN); doc.setNomOriginal("plan.pdf");
        doc.setCleStockage(UUID.randomUUID()+".pdf"); doc.setTypeContenu("application/pdf");
        doc.setTailleOctets(1); doc.setCreeLe(LocalDateTime.now());
        em.persist(doc); documentId=doc.getId();
        em.flush();
    }

    private Utilisateur compte(String role) {
        var u = new Utilisateur(); u.setEmail(UUID.randomUUID()+"@example.com");
        u.setRole(roles.findByNom(role).orElseThrow());
        return utilisateurs.saveAndFlush(u);
    }

    private Bien bien(Utilisateur proprietaire,boolean actif) {
        var b = new Bien(); b.setReference("MVC-TEST-"+UUID.randomUUID()); b.setProprietaire(proprietaire);
        b.setAdresse("Adresse de test"); b.setVille("El Jadida"); b.setType("Maison"); b.setSurface(BigDecimal.TEN); b.setActif(actif);
        return biens.saveAndFlush(b);
    }

    private void affecter(Bien b) {
        var a = new AffectationAgentBien(); a.setBien(b); a.setAgent(comptes.get("AGENT")); em.persist(a);
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.UserRequestPostProcessor acteur(String role) {
        return user(comptes.get(role).getEmail()).roles(role);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROPRIETAIRE","AGENT"})
    void shouldScopePropertyListsIncludingArchivesToAuthorizedResources(String role) throws Exception {
        var result = mvc.perform(get("/patrimoine/biens").param("statut","TOUS").with(acteur(role)))
            .andExpect(status().isOk()).andReturn();
        String html=result.getResponse().getContentAsString();
        assertTrue(html.contains(bien.getReference())); assertTrue(html.contains(archive.getReference()));
        assertFalse(html.contains(autre.getReference()));
        mvc.perform(get("/patrimoine/biens").param("statut","ARCHIVES").with(acteur(role)))
            .andExpect(status().isOk()).andExpect(content().string(containsString(archive.getReference())))
            .andExpect(content().string(not(containsString(bien.getReference()))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANDIDAT","LOCATAIRE","PRESTATAIRE"})
    void shouldRefuseF1ToOtherRolesEvenWithForgedAuthority(String role) throws Exception {
        mvc.perform(get("/patrimoine/biens").with(user(comptes.get(role).getEmail()).roles("GESTIONNAIRE")))
            .andExpect(status().isForbidden());
        mvc.perform(get("/dashboard").with(acteur(role))).andExpect(status().isOk())
            .andExpect(model().attribute("statistiques",Map.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROPRIETAIRE","AGENT"})
    void shouldRejectDirectAccessToForeignPropertyAndChildren(String role) throws Exception {
        String base="/patrimoine/biens/"+autre.getId();
        for(String path:List.of(base,base+"/equipements",base+"/documents",base+"/disponibilites",
                base+"/documents/"+documentId+"/telecharger")) {
            mvc.perform(get(path).with(acteur(role))).andExpect(status().isForbidden());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROPRIETAIRE","AGENT","CANDIDAT","LOCATAIRE","PRESTATAIRE"})
    void shouldRefuseManagerActionsServerSide(String role) throws Exception {
        String base="/patrimoine/biens/"+bien.getId();
        mvc.perform(get("/patrimoine/biens/nouveau").with(acteur(role))).andExpect(status().isForbidden());
        mvc.perform(get(base+"/modifier").with(acteur(role))).andExpect(status().isForbidden());
        mvc.perform(post(base+"/archiver").with(acteur(role)).with(csrf()).param("confirmation","true"))
            .andExpect(status().isForbidden());
        mvc.perform(post(base+"/equipements").with(acteur(role)).with(csrf()).param("nom","Injected").param("etat","Bon"))
            .andExpect(status().isForbidden());
        var file=new MockMultipartFile("file","a.pdf","application/pdf",new byte[]{1});
        mvc.perform(multipart(base+"/documents").file(file).with(acteur(role)).with(csrf())).andExpect(status().isForbidden());
        assertTrue(bien.isActif());
    }

    @Test
    void shouldRenderHistoricalDetailWithoutWriteActionsForOwner() throws Exception {
        mvc.perform(get("/patrimoine/biens/"+archive.getId()).with(acteur("PROPRIETAIRE")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Ce bien est archivé")))
            .andExpect(content().string(not(containsString("/archiver"))))
            .andExpect(content().string(not(containsString("Gérer les affectations"))));
        mvc.perform(get("/patrimoine/biens/"+bien.getId()+"/equipements").with(acteur("PROPRIETAIRE")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Four")));
    }

    @Test
    void shouldRejectDisabledSessionFromCurrentOracleState() throws Exception {
        comptes.get("GESTIONNAIRE").setActif(false); em.flush();
        mvc.perform(get("/dashboard").with(acteur("GESTIONNAIRE"))).andExpect(status().isForbidden());
        mvc.perform(get("/patrimoine/biens").with(acteur("GESTIONNAIRE"))).andExpect(status().isForbidden());
    }

    @Test
    void shouldRefuseTamperedChildIdWithoutMutation() throws Exception {
        mvc.perform(post("/patrimoine/biens/"+autre.getId()+"/equipements/"+equipementId+"/supprimer")
            .with(acteur("GESTIONNAIRE")).with(csrf())).andExpect(status().isNotFound());
        assertNotNull(em.find(Equipement.class,equipementId));
    }

    @Test
    void shouldKeepFailClosedArchiveInRealMvc() throws Exception {
        mvc.perform(post("/patrimoine/biens/"+bien.getId()+"/archiver").param("confirmation","true")
            .with(acteur("GESTIONNAIRE")).with(csrf())).andExpect(status().isServiceUnavailable())
            .andExpect(content().string(containsString("CONTRATS")))
            .andExpect(content().string(containsString("INTERVENTIONS")));
        assertTrue(bien.isActif());
    }

    @Test
    void shouldRefuseWriteToArchivedPropertyInRealServices() throws Exception {
        String base="/patrimoine/biens/"+archive.getId();
        mvc.perform(get(base+"/equipements/nouveau").with(acteur("GESTIONNAIRE"))).andExpect(status().isConflict());
        mvc.perform(post(base+"/equipements").param("nom","Four").param("etat","Bon")
            .with(acteur("GESTIONNAIRE")).with(csrf())).andExpect(status().isConflict());
        mvc.perform(post(base+"/disponibilites").param("debut","2026-12-10").param("motif","Travaux").param("bloquante","true")
            .with(acteur("GESTIONNAIRE")).with(csrf())).andExpect(status().isConflict());
        mvc.perform(post(base+"/affectations").param("agentId",comptes.get("AGENT").getId().toString())
            .with(acteur("GESTIONNAIRE")).with(csrf())).andExpect(status().isConflict());
    }

    @Test
    void shouldCreateRealCandidateDespiteForgedRegistrationRole() throws Exception {
        String email=UUID.randomUUID()+"@example.com";
        mvc.perform(post("/register").with(csrf()).param("email",email).param("password","MvcTestPassword123!")
            .param("role","GESTIONNAIRE")).andExpect(redirectedUrl("/login"));
        var u=utilisateurs.findByEmail(email).orElseThrow();
        assertEquals("CANDIDAT",u.getRole().getNom());
        assertTrue(encoder.matches("MvcTestPassword123!",u.getPasswordHash()));
    }

    @Test
    void shouldRenderRealDashboardWithSevenManagerMetricsAndScopedOwnerMetrics() throws Exception {
        var result=mvc.perform(get("/dashboard").with(acteur("GESTIONNAIRE"))).andExpect(status().isOk()).andReturn();
        var statistiques=(Map<?,?>)result.getModelAndView().getModel().get("statistiques");
        assertEquals(7,statistiques.size());
        var owner=mvc.perform(get("/dashboard").with(acteur("PROPRIETAIRE"))).andExpect(status().isOk()).andReturn();
        assertEquals(Map.of("Mes biens actifs",1L,"Mes biens archivés",1L),owner.getModelAndView().getModel().get("statistiques"));
    }
}
