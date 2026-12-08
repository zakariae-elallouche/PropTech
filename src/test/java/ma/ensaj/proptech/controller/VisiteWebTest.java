package ma.ensaj.proptech.controller;

import java.util.Optional;
import ma.ensaj.proptech.controller.api.VisiteApiController;
import ma.ensaj.proptech.controller.mvc.VisiteController;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.service.VisiteService;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.Page;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import static ma.ensaj.proptech.testsupport.MetierFixtures.utilisateur;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VisiteWebTest {
    @Configuration
    @Import({F2WebTest.Config.class, ma.ensaj.proptech.controller.mvc.NavigationF2F3.class, VisiteService.class, VisiteController.class, VisiteApiController.class, ma.ensaj.proptech.controller.api.CandidatureApiController.class,
            ma.ensaj.proptech.controller.mvc.CandidatureController.class, ma.ensaj.proptech.service.CandidatureService.class,
            ma.ensaj.proptech.service.PieceCandidatureService.class})
    static class Config {
        @Bean ma.ensaj.proptech.service.ProducteurOutbox outbox() { return mock(ma.ensaj.proptech.service.ProducteurOutbox.class); }
        @Bean CandidatureRepository dossiers() { return mock(CandidatureRepository.class); }
        @Bean PieceCandidatureRepository pieces() { return mock(PieceCandidatureRepository.class); }
        @Bean VisiteRepository visites() { return mock(VisiteRepository.class); }
    }
    AnnotationConfigWebApplicationContext contexte;
    MockMvc mvc;
    VisiteRepository visites;
    UtilisateurRepository utilisateurs;

    @BeforeEach void preparer() {
        contexte = new AnnotationConfigWebApplicationContext();
        contexte.setServletContext(new MockServletContext());
        contexte.register(Config.class);
        contexte.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(contexte).apply(springSecurity()).build();
        visites = contexte.getBean(VisiteRepository.class);
        utilisateurs = contexte.getBean(UtilisateurRepository.class);
    }
    @AfterEach void fermer() { contexte.close(); }

    @Test void candidatNePeutPasChoisirUnAutreCompte() throws Exception {
        var u = utilisateur(27L,"CANDIDAT");
        when(utilisateurs.findByEmail(u.getEmail())).thenReturn(Optional.of(u));
        when(visites.findByCandidat_Id(eq(27L),any())).thenReturn(Page.empty());
        mvc.perform(get("/visites").param("candidatId","99").with(user(u.getEmail())))
                .andExpect(status().isOk()).andExpect(view().name("visites/liste"));
        verify(visites).findByCandidat_Id(eq(27L),any());
        verifyNoMoreInteractions(visites);
    }

    @Test void apiExigeJwtEtCompteAgentActif() throws Exception {
        mvc.perform(get("/api/visites")).andExpect(status().isUnauthorized());
        var u = utilisateur(7L,"AGENT");
        when(utilisateurs.findByEmail(u.getEmail())).thenReturn(Optional.of(u));
        when(visites.trouverPourAgent(eq(7L),any())).thenReturn(Page.empty());
        mvc.perform(get("/api/visites").with(jwt().jwt(j->j.subject(u.getEmail()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        u.setActif(false);
        mvc.perform(get("/api/visites").with(jwt().jwt(j->j.subject(u.getEmail()))))
                .andExpect(status().isForbidden());
        verify(visites,times(1)).trouverPourAgent(eq(7L),any());
    }

    @Test void depotMvcExigeCsrf() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/candidatures")
                .with(user("candidat")).param("annonceId","42")).andExpect(status().isForbidden());
        verifyNoInteractions(contexte.getBean(CandidatureRepository.class));
    }

    @Test void kanbanDuCandidatEtApiPrivee() throws Exception {
        var u=utilisateur(27L,"CANDIDAT");
        when(utilisateurs.findByEmail(u.getEmail())).thenReturn(Optional.of(u));
        var dossiers=contexte.getBean(CandidatureRepository.class);
        when(dossiers.findByCandidat_Id(eq(27L),any())).thenReturn(Page.empty());
        mvc.perform(get("/candidatures").with(user(u.getEmail())))
                .andExpect(status().isOk()).andExpect(view().name("candidatures/pipeline"));
        mvc.perform(get("/api/candidatures/99/pieces")).andExpect(status().isUnauthorized());
        verify(dossiers).findByCandidat_Id(eq(27L),any());
    }

    @Test void agentConsulteLaCarteEtLaDecisionAvecCsrf() throws Exception {
        var agent=utilisateur(7L,"AGENT");
        when(utilisateurs.findByEmail(agent.getEmail())).thenReturn(Optional.of(agent));
        var c=new ma.ensaj.proptech.entity.Candidature(); c.setId(9L); c.setDateDepot(java.time.LocalDateTime.now());
        c.setAnnonce(ma.ensaj.proptech.testsupport.MetierFixtures.annonce(agent,ma.ensaj.proptech.testsupport.MetierFixtures.bien()));
        c.setCandidat(utilisateur(27L,"CANDIDAT"));
        var dossiers=contexte.getBean(CandidatureRepository.class);
        when(dossiers.dossiersAgent(eq(7L),any())).thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(c)));
        mvc.perform(get("/candidatures").with(user(agent.getEmail()))).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Valider la décision")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("_csrf")));
    }
}
