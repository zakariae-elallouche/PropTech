package ma.ensaj.proptech.controleurs;

import ma.ensaj.proptech.AuthInterceptor;
import ma.ensaj.proptech.WebConfig;
import ma.ensaj.proptech.entites.*;
import ma.ensaj.proptech.repository.AnnonceRepository;
import ma.ensaj.proptech.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.math.BigDecimal;
import java.util.List;
import ma.ensaj.proptech.dto.AnnonceFormulaire;
import org.springframework.validation.BindingResult;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AnnonceControleurTest {
    @Configuration
    @EnableWebMvc
    @Import({WebConfig.class, AuthInterceptor.class, AnnonceControleur.class, AnnonceService.class})
    static class Config {
        @Bean UtilisateurService utilisateurs() { return mock(UtilisateurService.class); }
        @Bean BienService biens() { return mock(BienService.class); }
        @Bean AnnonceRepository annonces() { return mock(AnnonceRepository.class); }
        @Bean ThymeleafViewResolver vues() {
            var templates = new ClassLoaderTemplateResolver();
            templates.setPrefix("templates/");
            templates.setSuffix(".html");
            templates.setCharacterEncoding("UTF-8");
            var moteur = new SpringTemplateEngine();
            moteur.setTemplateResolver(templates);
            var vues = new ThymeleafViewResolver();
            vues.setTemplateEngine(moteur);
            vues.setCharacterEncoding("UTF-8");
            return vues;
        }
    }

    private final AnnotationConfigWebApplicationContext contexte = new AnnotationConfigWebApplicationContext();
    private final MockHttpSession session = new MockHttpSession();
    private final Utilisateur agent = new Utilisateur();
    private final Bien bien = new Bien();
    private AnnonceRepository annonces;
    private MockMvc mvc;

    @BeforeEach
    void initialiser() {
        contexte.setServletContext(new MockServletContext());
        contexte.register(Config.class);
        contexte.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(contexte).build();

        agent.setId(7L);
        Role role = new Role();
        role.setNom("AGENT");
        agent.setRole(role);
        agent.setActif(true);
        session.setAttribute("utilisateurId", 7L);
        when(contexte.getBean(UtilisateurService.class).findById(7L)).thenReturn(agent);
        bien.setId(3L);
        bien.setActif(true);
        BienService biens = contexte.getBean(BienService.class);
        when(biens.findAll()).thenReturn(List.of(bien));
        when(biens.findById(3L)).thenReturn(bien);
        annonces = contexte.getBean(AnnonceRepository.class);
    }

    @AfterEach
    void fermer() {
        contexte.close();
    }

    private String ouvrirFormulaire() throws Exception {
        mvc.perform(get("/annonces/nouveau").session(session))
                .andExpect(status().isOk()).andExpect(view().name("annonces/formulaire"))
                .andExpect(model().attribute("biens", List.of(bien)));
        return (String) session.getAttribute("csrfToken");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/annonces/nouveau", "/annonces/mes-brouillons", "/annonces/42"})
    void protegeLesTroisPagesSansSession(String url) throws Exception {
        mvc.perform(get(url)).andExpect(redirectedUrl("/login"));
        verifyNoInteractions(annonces);
    }

    @Test
    void refuseLePostAnonymeMemeAvecUnJetonValide() throws Exception {
        session.removeAttribute("utilisateurId");
        mvc.perform(get("/annonces/nouveau").session(session)).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/annonces").session(session).param("_csrf", (String) session.getAttribute("csrfToken")))
                .andExpect(redirectedUrl("/login"));
        verifyNoInteractions(annonces);
    }

    @Test
    void refuseLesDeuxPostSansJetonValide() throws Exception {
        ouvrirFormulaire();
        var requete = post("/annonces").session(session).param("bienId", "3").param("titre", "Studio");
        mvc.perform(requete).andExpect(status().isForbidden());
        mvc.perform(requete.param("_csrf", "jeton incorrect")).andExpect(status().isForbidden());
        verifyNoInteractions(annonces);
    }

    @Test
    void refuseLaCreationAuCandidatEtAuCompteDesactive() throws Exception {
        String jeton = ouvrirFormulaire();
        var requete = post("/annonces").session(session).param("_csrf", jeton)
                .param("bienId", "3").param("titre", "Studio");
        agent.getRole().setNom("CANDIDAT");
        mvc.perform(requete).andExpect(status().isForbidden());
        agent.setActif(false);
        mvc.perform(requete).andExpect(redirectedUrl("/login"));
        verifyNoInteractions(annonces);
    }

    @ParameterizedTest
    @ValueSource(strings = {"4500,50", "4500.50"})
    void creeEtRedirigeSurLaFiche(String montant) throws Exception {
        String jeton = ouvrirFormulaire();
        when(annonces.save(any(Annonce.class))).thenAnswer(invocation -> {
            Annonce annonce = invocation.getArgument(0);
            Assertions.assertSame(agent, annonce.getAgent());
            Assertions.assertEquals(new BigDecimal("4500.50"), annonce.getLoyer());
            Assertions.assertEquals(BigDecimal.ZERO, annonce.getCharges());
            annonce.setId(42L);
            return annonce;
        });
        mvc.perform(post("/annonces").session(session).param("_csrf", jeton)
                .param("bienId", "3").param("titre", "Studio").param("conditions", "Meublé")
                .param("loyer", montant).param("charges", "0").param("dateDisponibilite", "2027-03-02")
                .param("agentId", "999"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/annonces/42"));
        verify(annonces).save(any(Annonce.class));
    }

    @Test
    void ignoreLesParametresProtegesLorsDeLaCreation() throws Exception {
        String jeton = ouvrirFormulaire();
        when(annonces.save(any(Annonce.class))).thenAnswer(invocation -> {
            Annonce brouillon = invocation.getArgument(0);
            Assertions.assertNull(brouillon.getId());
            Assertions.assertSame(agent, brouillon.getAgent());
            Assertions.assertEquals("BROUILLON", brouillon.getStatut());
            Assertions.assertNull(brouillon.getCharges());
            brouillon.setId(42L);
            return brouillon;
        });
        mvc.perform(post("/annonces").session(session).param("_csrf", jeton)
                .param("bienId", "3").param("titre", "Studio").param("charges", "")
                .param("id", "999").param("annonceId", "999").param("utilisateurId", "999")
                .param("agent.id", "999").param("statut", "PUBLIEE"))
                .andExpect(redirectedUrl("/annonces/42"));
        verify(annonces).save(any(Annonce.class));
    }

    @Test
    void conserveLaSaisieInvalideSansSauvegarde() throws Exception {
        String jeton = ouvrirFormulaire();
        mvc.perform(post("/annonces").session(session).param("_csrf", jeton)
                .param("bienId", "999").param("titre", " ").param("conditions", "Meublé")
                .param("loyer", "abc").param("charges", "-10").param("dateDisponibilite", "demain"))
                .andExpect(view().name("annonces/formulaire"))
                .andExpect(model().attributeHasFieldErrors("formulaire", "bienId", "titre", "loyer", "charges", "dateDisponibilite"))
                .andExpect(result -> {
                    var erreurs = (BindingResult) result.getModelAndView().getModel().get(BindingResult.MODEL_KEY_PREFIX + "formulaire");
                    String html = result.getResponse().getContentAsString();
                    Assertions.assertTrue(html.contains("value=\"abc\""));
                    Assertions.assertTrue(html.contains("value=\"demain\""));
                    Assertions.assertTrue(html.contains("Saisissez une date au format AAAA-MM-JJ."));
                    Assertions.assertTrue(html.contains("Saisissez un montant"));
                    Assertions.assertEquals("abc", erreurs.getFieldValue("loyer"));
                    Assertions.assertEquals("demain", erreurs.getFieldValue("dateDisponibilite"));
                    Assertions.assertEquals("Meublé", erreurs.getFieldValue("conditions"));
                });
        verifyNoInteractions(annonces);
    }

    @Test
    void preRemplitPuisModifieLeBrouillon() throws Exception {
        Annonce annonce = new Annonce();
        annonce.setId(42L);
        annonce.setBien(bien);
        annonce.setAgent(agent);
        annonce.setTitre("Studio");
        annonce.setCharges(BigDecimal.ZERO);
        when(annonces.findByIdAndAgent_IdAndStatut(42L, 7L, "BROUILLON")).thenReturn(Optional.of(annonce));
        when(annonces.findPourModificationByIdAndAgent_IdAndStatut(42L, 7L, "BROUILLON")).thenReturn(Optional.of(annonce));
        mvc.perform(get("/annonces/42/modifier").session(session))
                .andExpect(view().name("annonces/formulaire")).andExpect(model().attribute("annonceId", 42L))
                .andExpect(result -> {
                    var saisie = (AnnonceFormulaire) result.getModelAndView().getModel().get("formulaire");
                    Assertions.assertEquals(3L, saisie.getBienId());
                    Assertions.assertEquals("Studio", saisie.getTitre());
                    Assertions.assertEquals(BigDecimal.ZERO, saisie.getCharges());
                    Assertions.assertNull(saisie.getLoyer());
                    Assertions.assertNull(saisie.getConditions());
                    Assertions.assertNull(saisie.getDateDisponibilite());
                });
        var requete = post("/annonces/42/modifier").session(session)
                .param("_csrf", (String) session.getAttribute("csrfToken")).param("bienId","3").param("titre","Nouveau");
        mvc.perform(requete.param("charges", "-3")).andExpect(view().name("annonces/formulaire"))
                .andExpect(model().attribute("annonceId", 42L))
                .andExpect(model().attributeHasFieldErrors("formulaire", "charges"));
        Assertions.assertEquals("Studio", annonce.getTitre());
        mvc.perform(post("/annonces/42/modifier").session(session)
                .param("_csrf", (String) session.getAttribute("csrfToken")).param("bienId","3")
                .param("titre","Nouveau").param("loyer","20,50")
                .param("id","999").param("agent.id","999").param("statut","PUBLIEE"))
                .andExpect(redirectedUrl("/annonces/42"));
        Assertions.assertEquals("Nouveau", annonce.getTitre());
        Assertions.assertEquals(42L, annonce.getId());
        Assertions.assertSame(agent, annonce.getAgent());
        Assertions.assertEquals("BROUILLON", annonce.getStatut());
        Assertions.assertNull(annonce.getCharges());
        Assertions.assertEquals(new BigDecimal("20.50"), annonce.getLoyer());
        verify(annonces, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"autre créateur", "autre statut"})
    void refuseDeModifierHorsDuPerimetre(String cas) throws Exception {
        Long proprietaire = cas.equals("autre créateur") ? 8L : 7L;
        String statut = cas.equals("autre statut") ? "PUBLIEE" : "BROUILLON";
        when(annonces.findPourModificationByIdAndAgent_IdAndStatut(42L, proprietaire, statut))
                .thenReturn(Optional.of(new Annonce()));
        mvc.perform(post("/annonces/42/modifier").session(session).param("_csrf", ouvrirFormulaire())
                .param("bienId","3").param("titre","Nouveau")).andExpect(status().isNotFound());
        verify(annonces).findPourModificationByIdAndAgent_IdAndStatut(42L, 7L, "BROUILLON");
        verify(annonces, never()).save(any());
    }

    @Test
    void refuseLaModificationSansCsrfValide() throws Exception {
        ouvrirFormulaire();
        var requete = post("/annonces/42/modifier").session(session).param("bienId","3").param("titre","Studio");
        mvc.perform(requete).andExpect(status().isForbidden());
        mvc.perform(requete.param("_csrf","incorrect")).andExpect(status().isForbidden());
        verifyNoInteractions(annonces);
    }

    @Test
    void afficheLaListeEtLaFichePrivees() throws Exception {
        Annonce privee = new Annonce();
        privee.setId(42L);
        privee.setAgent(agent);
        privee.setBien(bien);
        privee.setTitre("Studio");
        when(annonces.findByAgent_IdAndStatutOrderByIdDesc(7L, "BROUILLON")).thenReturn(List.of(privee));
        when(annonces.findByIdAndAgent_IdAndStatut(42L, 7L, "BROUILLON")).thenReturn(Optional.of(privee));
        mvc.perform(get("/annonces/mes-brouillons").session(session))
                .andExpect(view().name("annonces/mes-brouillons"))
                .andExpect(model().attribute("brouillons", List.of(privee)));
        mvc.perform(get("/annonces/42").session(session))
                .andExpect(view().name("annonces/details")).andExpect(model().attribute("score", 2))
                .andExpect(model().attribute("annonce", privee));
    }

    @Test
    void refuseLaFicheDunAutreAgent() throws Exception {
        // Cette fiche est accessible uniquement au créateur 8.
        when(annonces.findByIdAndAgent_IdAndStatut(42L, 8L, "BROUILLON")).thenReturn(Optional.of(new Annonce()));
        mvc.perform(get("/annonces/42").session(session)).andExpect(status().isNotFound());
        verify(annonces).findByIdAndAgent_IdAndStatut(42L, 7L, "BROUILLON");
        verify(annonces, never()).save(any());
    }
}
