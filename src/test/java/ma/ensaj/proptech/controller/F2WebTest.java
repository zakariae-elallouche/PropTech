package ma.ensaj.proptech.controller;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import ma.ensaj.proptech.config.*;
import ma.ensaj.proptech.controller.api.*;
import ma.ensaj.proptech.controller.mvc.*;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.exception.*;
import ma.ensaj.proptech.mapper.*;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.security.*;
import ma.ensaj.proptech.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.*;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.oauth2.client.registration.*;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import static org.hamcrest.Matchers.containsString;
import java.time.LocalDateTime;
import java.util.*;
import static ma.ensaj.proptech.testsupport.MetierFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real official filter chains, controllers, services and Thymeleaf; mocked persistence only. */
class F2WebTest {
    @Configuration @EnableWebMvc
    @Import({SecurityConfig.class, PasswordConfig.class, UtilisateurCourant.class,
            AccueilSignatureController.class, AuthMvcController.class, PhotoAnnonceService.class, StockagePhoto.class,
            AnnonceController.class, CreneauAgentController.class, AnnonceApiController.class,
            CreneauAgentApiController.class, AnnonceService.class, CreneauAgentService.class,
            AnnonceMapper.class, CreneauAgentMapper.class, F2ApiExceptionHandler.class, F2MvcExceptionHandler.class})
    static class Config {
        @Bean UtilisateurRepository utilisateurs() { return mock(UtilisateurRepository.class); }
        @Bean UtilisateurService utilisateurService() { return mock(UtilisateurService.class); }
        @Bean IdentiteExterneRepository identites() { return mock(IdentiteExterneRepository.class); }
        @Bean BienRepository biens() { return mock(BienRepository.class); }
        @Bean AffectationAgentBienRepository affectations() { return mock(AffectationAgentBienRepository.class); }
        @Bean PhotoAnnonceRepository photos() { return mock(PhotoAnnonceRepository.class); }
        @Bean AnnonceRepository annonces() { return mock(AnnonceRepository.class); }
        @Bean CreneauAgentRepository creneaux() { return mock(CreneauAgentRepository.class); }
        @Bean CustomUserDetailsService details() { return mock(CustomUserDetailsService.class); }
        @Bean CustomOidcUserService oidc() { return mock(CustomOidcUserService.class); }
        @Bean JwtDecoder jwtDecoder() { return mock(JwtDecoder.class); }
        @Bean Validator validator() { return Validation.buildDefaultValidatorFactory().getValidator(); }
        @Bean ClientRegistrationRepository clients() {
            return new InMemoryClientRegistrationRepository(ClientRegistration.withRegistrationId("test")
                    .clientId("test-client").authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                    .authorizationUri("https://issuer.example.com/auth").tokenUri("https://issuer.example.com/token")
                    .userInfoUri("https://issuer.example.com/userinfo").userNameAttributeName("sub").build());
        }
        @Bean ThymeleafViewResolver vues() {
            var templates = new ClassLoaderTemplateResolver(); templates.setPrefix("templates/"); templates.setSuffix(".html");
            templates.setCharacterEncoding("UTF-8"); var moteur = new SpringTemplateEngine(); moteur.setTemplateResolver(templates);
            var vues = new ThymeleafViewResolver(); vues.setTemplateEngine(moteur); vues.setCharacterEncoding("UTF-8"); return vues;
        }
    }

    private AnnotationConfigWebApplicationContext contexte;
    private MockMvc mvc;
    private Utilisateur agent;
    private Bien bien;
    private AnnonceRepository annonces;
    private AffectationAgentBienRepository affectations;

    @Test void accueilSignatureEtRetourPublics() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(view().name("accueil-signature"))
                .andExpect(content().string(containsString("pt-wire")))
                .andExpect(content().string(containsString("pt-floating")));
        mvc.perform(head("/")).andExpect(status().isOk());
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Revenir à l'accueil")))
                .andExpect(content().string(containsString("href=\"/\"")));
        mvc.perform(get("/dashboard")).andExpect(redirectedUrl("/login"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"AGENT", "CANDIDAT"})
    void connexionDepuisAccueilSelonRole(String role) throws Exception {
        String secret = UUID.randomUUID().toString();
        var encoder = contexte.getBean(org.springframework.security.crypto.password.PasswordEncoder.class);
        var compte = org.springframework.security.core.userdetails.User.withUsername("test@example.org")
                .password(encoder.encode(secret)).roles(role).build();
        when(contexte.getBean(CustomUserDetailsService.class).loadUserByUsername(compte.getUsername()))
                .thenReturn(compte);
        mvc.perform(post("/login").with(csrf()).param("email", compte.getUsername()).param("password", secret))
                .andExpect(redirectedUrl(role.equals("AGENT") ? "/dashboard" : "/annonces/catalogue"));
    }

    @BeforeEach void initialiser() {
        contexte = new AnnotationConfigWebApplicationContext(); contexte.setServletContext(new MockServletContext());
        contexte.register(Config.class); contexte.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(contexte).apply(springSecurity()).build();
        agent = utilisateur(7L, "AGENT"); bien = bien();
        var utilisateurs = contexte.getBean(UtilisateurRepository.class);
        when(utilisateurs.findByEmail(agent.getEmail())).thenReturn(Optional.of(agent));
        when(utilisateurs.findByIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(contexte.getBean(BienRepository.class).findById(3L)).thenReturn(Optional.of(bien));
        when(contexte.getBean(BienRepository.class).findAutorises(eq(7L), any()))
                .thenReturn(new PageImpl<>(List.of(bien), PageRequest.of(0, 100), 1));
        affectations = contexte.getBean(AffectationAgentBienRepository.class);
        when(affectations.existsByBien_IdAndAgent_IdAndActifTrue(3L, 7L)).thenReturn(true);
        annonces = contexte.getBean(AnnonceRepository.class);
        when(annonces.save(any())).thenAnswer(i -> { Annonce a = i.getArgument(0); a.setId(42L); return a; });
        when(annonces.findByIdAndAgent_IdAndStatut(42L, 7L, StatutAnnonce.BROUILLON))
                .thenReturn(Optional.of(annonce(agent, bien)));
        when(annonces.findByIdAndAgent_Id(42L, 7L)).thenReturn(Optional.of(annonce(agent, bien)));
        when(annonces.findPourModification(42L, 7L, StatutAnnonce.BROUILLON))
                .thenReturn(Optional.of(annonce(agent, bien)));
        when(annonces.findAutorisees(eq(7L), eq(StatutAnnonce.BROUILLON), any()))
                .thenReturn(new PageImpl<>(List.of(annonce(agent, bien))));
        when(contexte.getBean(CreneauAgentRepository.class).findByAgent_IdOrderByDebutAscIdAsc(eq(7L), any()))
                .thenReturn(Page.empty());
        when(contexte.getBean(CreneauAgentRepository.class).save(any())).thenAnswer(i -> i.getArgument(0));
    }
    @AfterEach void fermer() { contexte.close(); }

    @ParameterizedTest @ValueSource(strings = {"/annonces/nouveau", "/annonces/mes-brouillons", "/annonces/42", "/creneaux-agents"})
    void protegeLesPagesSansSession(String url) throws Exception {
        mvc.perform(get(url)).andExpect(status().is3xxRedirection()); verifyNoInteractions(annonces);
    }
    @Test void refuseApiAnonyme() throws Exception {
        mvc.perform(get("/api/annonces")).andExpect(status().isUnauthorized()); verifyNoInteractions(annonces);
    }
    @Test void refuseJwtInvalideDansLesVraisFiltres() throws Exception {
        when(contexte.getBean(JwtDecoder.class).decode("invalid-token")).thenThrow(new BadJwtException("invalid"));
        mvc.perform(get("/api/annonces").header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized()); verifyNoInteractions(annonces);
    }
    @ParameterizedTest @ValueSource(strings = {"/annonces", "/annonces/42/modifier", "/creneaux-agents"})
    void refusePostSansCsrf(String url) throws Exception {
        mvc.perform(post(url).with(user(agent.getEmail()).roles("AGENT")))
                .andExpect(status().isForbidden()); verifyNoInteractions(annonces);
    }
    @Test void refuseCsrfIncorrect() throws Exception {
        mvc.perform(post("/annonces").with(user(agent.getEmail())).with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
    }
    @Test void formulaireContientUnVraiCsrfEtEchappeLesTextes() throws Exception {
        bien.setAdresse("Studio <A>");
        mvc.perform(get("/annonces/nouveau").with(user(agent.getEmail()).roles("AGENT")))
                .andExpect(status().isOk()).andExpect(view().name("annonces/formulaire"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"_csrf\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Studio &lt;A&gt;")));
    }
    @ParameterizedTest @ValueSource(strings = {"4500,50", "4500.50"})
    void creeEtRedirigeSansAccepterLesChampsProteges(String montant) throws Exception {
        mvc.perform(post("/annonces").with(user(agent.getEmail())).with(csrf())
                .param("bienId", "3").param("titre", "Studio").param("loyer", montant).param("charges", "0")
                .param("agentId", "999").param("agent.id", "999").param("statut", "PUBLIEE").param("id", "999"))
                .andExpect(redirectedUrl("/annonces/42"));
        verify(annonces).save(argThat(a -> a.getAgent() == agent && a.getId().equals(42L)
                && a.getStatut() == StatutAnnonce.BROUILLON && a.getLoyer().toPlainString().equals("4500.50")));
    }
    @Test void conserveLesSaisiesInvalidesSansSauvegarde() throws Exception {
        mvc.perform(post("/annonces").with(user(agent.getEmail())).with(csrf())
                .param("bienId", "3").param("titre", " ").param("loyer", "abc").param("dateDisponibilite", "demain"))
                .andExpect(view().name("annonces/formulaire"))
                .andExpect(model().attributeHasFieldErrors("formulaire", "titre", "loyer", "dateDisponibilite"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"abc\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"demain\"")));
        verify(annonces, never()).save(any());
    }
    @Test void refuseRoleFalsifieOuCompteDesactive() throws Exception {
        agent.getRole().setNom("CANDIDAT");
        mvc.perform(get("/annonces/nouveau").with(user(agent.getEmail()).roles("AGENT"))).andExpect(status().isForbidden());
        agent.getRole().setNom("AGENT"); agent.setActif(false);
        mvc.perform(get("/api/annonces").with(jwt().jwt(j -> j.subject(agent.getEmail())))).andExpect(status().isForbidden());
        verifyNoInteractions(annonces);
    }
    @Test void refuseBienNonAffecteEtBrouillonEtranger() throws Exception {
        when(affectations.existsByBien_IdAndAgent_IdAndActifTrue(3L, 7L)).thenReturn(false);
        mvc.perform(get("/annonces/42").with(user(agent.getEmail()))).andExpect(status().isNotFound());
        mvc.perform(post("/annonces").with(user(agent.getEmail())).with(csrf()).param("bienId", "3").param("titre", "Studio"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/annonces/99").with(jwt().jwt(j -> j.subject(agent.getEmail())))).andExpect(status().isNotFound());
    }
    @Test void afficheListeDetailsEtModification() throws Exception {
        for (String url : List.of("/annonces/mes-brouillons", "/annonces/42", "/annonces/42/modifier", "/creneaux-agents")) {
            mvc.perform(get(url).with(user(agent.getEmail()))).andExpect(status().isOk());
        }
        mvc.perform(post("/annonces/42/modifier").with(user(agent.getEmail())).with(csrf())
                .param("bienId", "3").param("titre", "Nouveau")).andExpect(redirectedUrl("/annonces/42"));
        verify(annonces, never()).save(any());
    }
    @Test void apiCreeEtRemplaceLeBrouillonAvecDto() throws Exception {
        String json = "{\"bienId\":3,\"titre\":\"Studio\",\"charges\":0}";
        mvc.perform(post("/api/annonces").with(jwt().jwt(j -> j.subject(agent.getEmail())))
                .contentType("application/json").content(json))
                .andExpect(status().isCreated()).andExpect(header().string("Location", "/api/annonces/42"))
                .andExpect(jsonPath("$.statut").value("BROUILLON")).andExpect(jsonPath("$.completude").value(3))
                .andExpect(jsonPath("$.agent").doesNotExist()).andExpect(jsonPath("$.bien.proprietaire").doesNotExist());
        mvc.perform(put("/api/annonces/42").with(jwt().jwt(j -> j.subject(agent.getEmail())))
                .contentType("application/json").content(json)).andExpect(status().isOk());
    }
    @Test void apiValideEtRetourneUnePaginationStable() throws Exception {
        mvc.perform(post("/api/annonces").with(jwt().jwt(j -> j.subject(agent.getEmail())))
                .contentType("application/json").content("{\"titre\":\" \"}"))
                .andExpect(status().isBadRequest()).andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        mvc.perform(get("/api/annonces").with(jwt().jwt(j -> j.subject(agent.getEmail()))))
                .andExpect(jsonPath("$.content[0].id").value(42)).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/annonces?taille=101").with(jwt().jwt(j -> j.subject(agent.getEmail()))))
                .andExpect(status().isBadRequest());
    }
    @Test void creneauxSontAccessiblesEtLesConflitsRetournent409() throws Exception {
        String json = "{\"debut\":\"2027-01-05T10:00:00\",\"fin\":\"2027-01-05T11:00:00\"}";
        mvc.perform(post("/api/creneaux-agents").with(jwt().jwt(j -> j.subject(agent.getEmail())))
                .contentType("application/json").content(json)).andExpect(status().isCreated());
        when(contexte.getBean(CreneauAgentRepository.class).existsByAgent_IdAndDebutLessThanAndFinGreaterThan(eq(7L), any(), any()))
                .thenReturn(true);
        mvc.perform(post("/api/creneaux-agents").with(jwt().jwt(j -> j.subject(agent.getEmail())))
                .contentType("application/json").content(json)).andExpect(status().isConflict());
        mvc.perform(get("/api/creneaux-agents").with(jwt().jwt(j -> j.subject(agent.getEmail()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
    }

    @Test void protegeLaModificationMemeSiLeFormulaireEstInvalide() throws Exception {
        mvc.perform(post("/annonces/99/modifier").with(user(agent.getEmail())).with(csrf())
                .param("titre", " ")).andExpect(status().isNotFound());
        verify(annonces, never()).save(any());
    }

    @Test void formulaireSansBienEtListeVideRestentLisibles() throws Exception {
        when(contexte.getBean(BienRepository.class).findAutorises(eq(7L), any())).thenReturn(Page.empty());
        when(annonces.findAutorisees(eq(7L), eq(StatutAnnonce.BROUILLON), any())).thenReturn(Page.empty());
        mvc.perform(get("/annonces/nouveau").with(user(agent.getEmail())))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Aucun bien autorisé")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("disabled=")));
        mvc.perform(get("/annonces").with(user(agent.getEmail())))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("aucun brouillon")));
    }

    @Test void ficheMinimalePuisCompleteAvecValeursEchappees() throws Exception {
        mvc.perform(get("/annonces/42").with(user(agent.getEmail())))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2 sur 6")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("À renseigner")));
        var a = annonce(agent, bien); a.setTitre("Studio <script>"); a.setConditions("Meublé");
        a.setLoyer(new java.math.BigDecimal("950.50")); a.setCharges(java.math.BigDecimal.ZERO);
        a.setDateDisponibilite(java.time.LocalDate.of(2027, 3, 1));
        when(annonces.findByIdAndAgent_Id(42L, 7L)).thenReturn(Optional.of(a));
        mvc.perform(get("/annonces/42").with(user(agent.getEmail())))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("6 sur 6")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("950,50 DH")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("0,00 DH")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("01/03/2027")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Studio &lt;script&gt;")));
    }

    @Test void modificationInvalideConserveLesChampsEtLienAnnuler() throws Exception {
        mvc.perform(post("/annonces/42/modifier").with(user(agent.getEmail())).with(csrf())
                .param("bienId", "3").param("titre", "Nouveau").param("charges", "-3"))
                .andExpect(view().name("annonces/formulaire"))
                .andExpect(model().attributeHasFieldErrors("formulaire", "charges"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/annonces/42\">Annuler")));
        verify(annonces, never()).findPourModification(any(), any(), any());
    }

    @Test void brouillonIncompletSignaleLesChampsSansConfondreZeroEtAbsence() throws Exception {
        var a = annonce(agent,bien);
        a.setCharges(java.math.BigDecimal.ZERO);
        when(annonces.findAutorisees(eq(7L),eq(StatutAnnonce.BROUILLON),any()))
                .thenReturn(new PageImpl<>(List.of(a)));
        mvc.perform(get("/annonces/mes-annonces").with(user(agent.getEmail())))
                .andExpect(content().string(containsString("Conditions de location")))
                .andExpect(content().string(containsString("Date de disponibilité")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Charges (0 DH accepté)"))))
                .andExpect(content().string(containsString("disabled=\"disabled\"")))
                .andExpect(content().string(containsString(">Modifier</a>")));
    }

    @ParameterizedTest @ValueSource(strings={"BROUILLON","PUBLIEE","DESACTIVEE"})
    void actionsDesCartesEtDeLaFicheSelonStatut(String nom) throws Exception {
        var statut = StatutAnnonce.valueOf(nom);
        var a = annonce(agent,bien);
        a.setStatut(statut); a.setConditions("Meublé"); a.setLoyer(java.math.BigDecimal.TEN);
        a.setCharges(java.math.BigDecimal.ZERO); a.setDateDisponibilite(java.time.LocalDate.of(2030,1,10));
        when(annonces.findAutorisees(eq(7L),eq(statut),any())).thenReturn(new PageImpl<>(List.of(a)));
        when(annonces.findByIdAndAgent_Id(42L,7L)).thenReturn(Optional.of(a));
        for (var page : List.of(get("/annonces/mes-annonces").param("statut",nom),get("/annonces/42"))) {
            var html = mvc.perform(page.with(user(agent.getEmail()))).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertEquals(statut == StatutAnnonce.BROUILLON, html.contains("/42/modifier"));
            assertEquals(statut == StatutAnnonce.BROUILLON, html.contains("/42/publier"));
            assertEquals(statut == StatutAnnonce.PUBLIEE, html.contains("/42/desactiver"));
            assertEquals(statut != StatutAnnonce.DESACTIVEE, html.contains("<dialog"));
        }
    }

    @Test void publicationMvcExigeCsrfPuisAfficheLaMemeFiche() throws Exception {
        var a = annonce(agent, bien);
        when(annonces.verrouillerAnnonce(42L, 7L)).thenReturn(Optional.of(a));
        when(annonces.verrouillerBien(3L)).thenReturn(Optional.of(bien));
        var url = "/annonces/42/publier";
        mvc.perform(post(url).with(user(agent.getEmail()))).andExpect(status().isForbidden());
        verify(annonces, never()).verrouillerAnnonce(any(), any());
        mvc.perform(post(url).with(user(agent.getEmail())).with(csrf()))
                .andExpect(redirectedUrl("/annonces/42")).andExpect(flash().attributeExists("refus"));
        a.setConditions("Meublé"); a.setLoyer(java.math.BigDecimal.TEN); a.setCharges(java.math.BigDecimal.ZERO);
        a.setDateDisponibilite(java.time.LocalDate.of(2027, 4, 1));
        mvc.perform(post(url).with(user(agent.getEmail())).with(csrf()))
                .andExpect(redirectedUrl("/annonces/42")).andExpect(flash().attributeExists("succes"));
        when(annonces.findByIdAndAgent_Id(42L, 7L)).thenReturn(Optional.of(a));
        mvc.perform(get("/annonces/42").with(user(agent.getEmail())))
                .andExpect(content().string(containsString("PUBLIEE")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Confirmer la publication"))));
    }

    @Test void apiPublicationProtegeeEtDoubleEnvoiRefuse() throws Exception {
        String url = "/api/annonces/42/publier";
        mvc.perform(post(url)).andExpect(status().isUnauthorized());
        var auth = jwt().jwt(j -> j.subject(agent.getEmail()));
        mvc.perform(post(url).with(auth)).andExpect(status().isNotFound());
        var a = annonce(agent, bien);
        a.setConditions("Meublé"); a.setLoyer(java.math.BigDecimal.TEN); a.setCharges(java.math.BigDecimal.ZERO);
        a.setDateDisponibilite(java.time.LocalDate.of(2027, 4, 1));
        when(annonces.verrouillerAnnonce(42L, 7L)).thenReturn(Optional.of(a));
        when(annonces.verrouillerBien(3L)).thenReturn(Optional.of(bien));
        mvc.perform(post(url).with(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("PUBLIEE")).andExpect(jsonPath("$.id").value(42));
        mvc.perform(post(url).with(auth)).andExpect(status().isConflict());
        agent.setActif(false);
        mvc.perform(post(url).with(auth)).andExpect(status().isForbidden());
    }

    @Test void desactivationMvcExigeCsrfEtProprietePuisConfirme() throws Exception {
        var url = "/annonces/42/desactiver";
        mvc.perform(post(url).with(user(agent.getEmail()))).andExpect(status().isForbidden());
        verify(annonces,never()).verrouillerAnnonce(any(),any());
        mvc.perform(post(url).with(user(agent.getEmail())).with(csrf())).andExpect(status().isNotFound());
        var a = annonce(agent,bien); a.setStatut(StatutAnnonce.PUBLIEE);
        when(annonces.findByIdAndAgent_Id(42L,7L)).thenReturn(Optional.of(a));
        when(annonces.verrouillerAnnonce(42L,7L)).thenReturn(Optional.of(a));
        when(annonces.verrouillerBien(3L)).thenReturn(Optional.of(bien));
        mvc.perform(get("/annonces/42").with(user(agent.getEmail())))
                .andExpect(content().string(containsString("Confirmer la désactivation")));
        mvc.perform(post(url).with(user(agent.getEmail())).with(csrf())).andExpect(redirectedUrl("/annonces/42"))
                .andExpect(flash().attributeExists("succes"));
        mvc.perform(post("/api/annonces/42/desactiver").with(jwt().jwt(j->j.subject(agent.getEmail()))))
                .andExpect(status().isConflict());
        assertEquals(StatutAnnonce.DESACTIVEE,a.getStatut());
    }

    @Test void candidatConsulteUniquementLeCataloguePublie() throws Exception {
        agent.getRole().setNom("CANDIDAT");
        var a=annonce(agent,bien); a.setStatut(StatutAnnonce.PUBLIEE); a.setLoyer(java.math.BigDecimal.TEN);
        a.setCharges(java.math.BigDecimal.ZERO); a.setDateDisponibilite(java.time.LocalDate.of(2030,1,10));
        when(annonces.catalogue(eq("Rabat"),isNull(),isNull(),isNull(),isNull(),any()))
                .thenReturn(new PageImpl<>(List.of(a)));
        mvc.perform(get("/annonces/catalogue").param("ville","Rabat").with(user(agent.getEmail())))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Studio")));
        mvc.perform(get("/api/annonces/catalogue").param("ville","Rabat").with(jwt().jwt(j->j.subject(agent.getEmail()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].statut").value("PUBLIEE"));
        mvc.perform(get("/api/annonces/catalogue")).andExpect(status().isUnauthorized());
        mvc.perform(get("/annonces/mes-annonces").with(user(agent.getEmail()))).andExpect(status().isForbidden());
        mvc.perform(post("/api/annonces/42/desactiver").with(jwt().jwt(j->j.subject(agent.getEmail()))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/annonces/catalogue").param("budget","-1").with(jwt().jwt(j->j.subject(agent.getEmail()))))
                .andExpect(status().isBadRequest());
        agent.setActif(false);
        mvc.perform(get("/api/annonces/catalogue").with(jwt().jwt(j->j.subject(agent.getEmail()))))
                .andExpect(status().isForbidden());
    }

    @Test void listeParStatutMvcEtApiEtRefusDeRevocation() throws Exception {
        var a=annonce(agent,bien); a.setStatut(StatutAnnonce.PUBLIEE);
        when(annonces.findAutorisees(eq(7L),eq(StatutAnnonce.PUBLIEE),any())).thenReturn(new PageImpl<>(List.of(a)));
        mvc.perform(get("/annonces/mes-annonces").param("statut","PUBLIEE").with(user(agent.getEmail())))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Studio")));
        mvc.perform(get("/api/annonces/mes-annonces").param("statut","PUBLIEE").with(jwt().jwt(j->j.subject(agent.getEmail()))))
                .andExpect(jsonPath("$.content[0].id").value(42));
        var auth=jwt().jwt(j->j.subject(agent.getEmail()));
        when(annonces.verrouillerAnnonce(42L,7L)).thenReturn(Optional.of(a));
        when(annonces.verrouillerBien(3L)).thenReturn(Optional.of(bien));
        when(affectations.existsByBien_IdAndAgent_IdAndActifTrue(3L,7L)).thenReturn(false);
        mvc.perform(post("/api/annonces/42/desactiver").with(auth)).andExpect(status().isNotFound());
        assertEquals(StatutAnnonce.PUBLIEE,a.getStatut());
        when(affectations.existsByBien_IdAndAgent_IdAndActifTrue(3L,7L)).thenReturn(true);
        mvc.perform(post("/api/annonces/42/desactiver").with(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("DESACTIVEE"));
    }

    @Test void creneauMvcValidePuisChevauchant() throws Exception {
        mvc.perform(post("/creneaux-agents").with(user(agent.getEmail())).with(csrf())
                .param("debut", "2027-01-05T10:00").param("fin", "2027-01-05T11:00"))
                .andExpect(redirectedUrl("/creneaux-agents"));
        when(contexte.getBean(CreneauAgentRepository.class).existsByAgent_IdAndDebutLessThanAndFinGreaterThan(eq(7L), any(), any()))
                .thenReturn(true);
        mvc.perform(post("/creneaux-agents").with(user(agent.getEmail())).with(csrf())
                .param("debut", "2027-01-05T10:00").param("fin", "2027-01-05T11:00"))
                .andExpect(view().name("creneaux/liste"))
                .andExpect(model().attributeHasErrors("formulaire"));
    }

    @Test void calendrierDecoupeLeCreneauEntreDeuxSemaines() throws Exception {
        var lundi = LocalDateTime.of(2027, 1, 11, 0, 0);
        var plage = new CreneauAgent();
        plage.setDebut(lundi.minusHours(2));
        plage.setFin(lundi.plusDays(1).plusHours(1));
        var repo = contexte.getBean(CreneauAgentRepository.class);
        when(repo.chercherSurPeriode(7L, lundi.minusWeeks(1), lundi)).thenReturn(List.of(plage));
        when(repo.chercherSurPeriode(7L, lundi, lundi.plusWeeks(1))).thenReturn(List.of(plage));

        var page = new PageImpl<>(List.of(plage), PageRequest.of(1, 20), 45);
        when(repo.findByAgent_IdOrderByDebutAscIdAsc(eq(7L), any())).thenReturn(page);
        mvc.perform(get("/creneaux-agents").with(user(agent.getEmail()))
                        .param("semaine", "2027-01-10").param("page", "1"))
                .andExpect(content().string(containsString("22:00 – 24:00")))
                .andExpect(content().string(containsString("data-jour=\"2027-01-10\"")))
                .andExpect(content().string(containsString("page=2")))
                .andExpect(content().string(containsString("page=0")));
        mvc.perform(get("/creneaux-agents").with(user(agent.getEmail())).param("semaine", "2027-01-11"))
                .andExpect(content().string(containsString("00:00 – 24:00")))
                .andExpect(content().string(containsString("00:00 – 01:00")))
                .andExpect(content().string(containsString("semaine=2027-01-18")))
                .andExpect(content().string(containsString("semaine=2027-01-04")));
    }

    @Test void creationDepuisCalendrierEtRetourApresErreur() throws Exception {
        var repo = contexte.getBean(CreneauAgentRepository.class);
        var saisie = post("/creneaux-agents").with(user(agent.getEmail())).with(csrf())
                .param("semaine", "2027-01-03").param("debut", "2027-01-05T10:00")
                .param("fin", "2027-01-05T11:00").param("agentId", "999");
        mvc.perform(saisie).andExpect(redirectedUrl("/creneaux-agents?semaine=2027-01-04"));
        verify(repo).save(argThat(c -> c.getAgent() == agent));
        when(repo.existsByAgent_IdAndDebutLessThanAndFinGreaterThan(eq(7L), any(), any())).thenReturn(true);
        mvc.perform(saisie).andExpect(model().attributeHasErrors("formulaire"))
                .andExpect(content().string(containsString("Du 28/12/2026 au 03/01/2027")))
                .andExpect(content().string(containsString("chevauche")))
                .andExpect(content().string(containsString("2027-01-05T10:00")));
        mvc.perform(post("/creneaux-agents").with(user(agent.getEmail())).with(csrf())
                        .param("debut", "2027-01-05T12:00").param("fin", "2027-01-05T10:00"))
                .andExpect(model().attributeHasFieldErrors("formulaire", "periodeOrdonnee"));
        verify(repo, times(1)).save(any());
    }

    @Test void apiPeriodeLimiteeAuCompteDuJeton() throws Exception {
        var lundi = LocalDateTime.of(2027, 1, 4, 0, 0);
        var autre = utilisateur(8L, "AGENT");
        var repo = contexte.getBean(CreneauAgentRepository.class);
        var c = new CreneauAgent();
        c.setId(42L);
        c.setDebut(lundi.minusHours(1));
        c.setFin(lundi.plusHours(1));
        when(repo.chercherSurPeriode(7L, lundi, lundi.plusWeeks(1))).thenReturn(List.of(c));
        when(contexte.getBean(UtilisateurRepository.class).findByEmail(autre.getEmail())).thenReturn(Optional.of(autre));
        var requete = get("/api/creneaux-agents/periode").param("debut", lundi.toString())
                .param("fin", lundi.plusWeeks(1).toString()).param("agentId", "7");
        mvc.perform(requete).andExpect(status().isUnauthorized());
        mvc.perform(requete.with(jwt().jwt(j -> j.subject(agent.getEmail()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(42))
                .andExpect(jsonPath("$[0].agent").doesNotExist());
        mvc.perform(requete.with(jwt().jwt(j -> j.subject(autre.getEmail()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        verify(repo).chercherSurPeriode(8L, lundi, lundi.plusWeeks(1));
        autre.setActif(false);
        mvc.perform(requete).andExpect(status().isForbidden());
    }

    @Test void apiPeriodeRefuseBornesInvalides() throws Exception {
        var req = get("/api/creneaux-agents/periode").with(jwt().jwt(j -> j.subject(agent.getEmail())))
                .param("debut", "2027-01-05T12:00");
        mvc.perform(req).andExpect(status().isBadRequest());
        mvc.perform(req.param("fin", "2027-01-05T11:00")).andExpect(status().isBadRequest());
    }
}
