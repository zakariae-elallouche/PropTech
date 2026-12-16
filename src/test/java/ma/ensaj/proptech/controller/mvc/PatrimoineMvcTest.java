package ma.ensaj.proptech.controller.mvc;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import ma.ensaj.proptech.config.*;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.exception.*;
import ma.ensaj.proptech.security.*;
import ma.ensaj.proptech.service.*;
import ma.ensaj.proptech.service.archivage.*;
import ma.ensaj.proptech.service.storage.DocumentDownload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.*;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@WebMvcTest(controllers = {AuthMvcController.class, DashboardMvcController.class, BienMvcController.class,
    AffectationMvcController.class, EquipementMvcController.class, DisponibiliteMvcController.class,
    DocumentMvcController.class}, properties = {
        "spring.security.oauth2.client.registration.google.client-id=mvc-test-client",
        "spring.security.oauth2.client.registration.google.client-secret=mvc-test-only",
        "spring.mvc.format.date=yyyy-MM-dd"})
@Import({SecurityConfig.class, PasswordConfig.class, MvcModelAdvice.class, MvcExceptionHandler.class, FileStorageProperties.class})
class PatrimoineMvcTest {
    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder encoder;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean CustomUserDetailsService userDetails;
    @MockitoBean CustomOidcUserService oidc;
    @MockitoBean ProfilService profil;
    @MockitoBean PatrimoineLectureService lecture;
    @MockitoBean UtilisateurService utilisateurs;
    @MockitoBean BienAccessService acces;
    @MockitoBean BienService biens;
    @MockitoBean EquipementService equipements;
    @MockitoBean DisponibiliteService disponibilites;
    @MockitoBean DocumentService documents;
    @MockitoBean AffectationAgentBienService affectations;
    private BienResponse bien;
    private static final String BASE = "/patrimoine/biens/10";

    @BeforeEach
    void setUp() {
        bien = new BienResponse(10L, "BIEN-10", "12 rue des Fleurs", "El Jadida", "Appartement", BigDecimal.TEN, 3L, true);
        when(profil.courant()).thenReturn(new UtilisateurResponse(1L,"manager@example.com",true,"GESTIONNAIRE"));
        when(lecture.statistiques()).thenReturn(Map.of("Biens actifs", 1L));
        when(lecture.lister(any(),any())).thenReturn(new PageImpl<>(List.of(new BienLigneResponse(bien,"owner@example.com"))));
        when(lecture.modifiable(10L)).thenReturn(bien);
        when(lecture.proprietaire(10L)).thenReturn("owner@example.com");
        when(lecture.eligibles("PROPRIETAIRE")).thenReturn(List.of(new UtilisateurResponse(3L,"owner@example.com",true,"PROPRIETAIRE")));
        when(lecture.eligibles("AGENT")).thenReturn(List.of(new UtilisateurResponse(4L,"agent@example.com",true,"AGENT")));
        when(biens.findById(10L)).thenReturn(bien);
        when(biens.create(any())).thenReturn(bien);
        var e = new EquipementResponse(5L, "Chauffage", "Bon état", 10L);
        when(equipements.findByBien(eq(10L),any())).thenReturn(new PageImpl<>(List.of(e)));
        when(equipements.findById(10L,5L)).thenReturn(e);
        var d = new DisponibiliteResponse(6L,10L,LocalDate.of(2026,12,1),null,"Travaux",true);
        when(disponibilites.findByBien(eq(10L),any())).thenReturn(new PageImpl<>(List.of(d)));
        when(disponibilites.findById(10L,6L)).thenReturn(d);
        var doc = new DocumentResponse(7L,10L,1L,"manager@example.com","plan.pdf","application/pdf",1024L,
            LocalDateTime.of(2026,12,1,12,0),"/api/biens/10/documents/7/download");
        when(documents.findByBien(eq(10L),any())).thenReturn(new PageImpl<>(List.of(doc)));
        when(affectations.findHistoriqueByBien(eq(10L),any())).thenReturn(new PageImpl<>(List.of(
            new AffectationAgentBienResponse(8L,10L,"BIEN-10",4L,"agent@example.com",true))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/login","/register"})
    void shouldRenderPublicPagesWithCsrf(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(content().string(containsString("name=\"_csrf\"")))
            .andExpect(content().string(containsString("href=\"/css/proptech-signature.css\"")))
            .andExpect(content().string(containsString("href=\"/images/branding/favicon.png\"")))
            .andExpect(content().string(containsString("<main class=\"signature-auth\">")))
            .andExpect(content().string(containsString("src=\"/images/branding/proptech-ivoire.png\"")))
            .andExpect(content().string(not(containsString("localStorage"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/dashboard","/patrimoine/biens","/patrimoine/biens/10","/patrimoine/biens/10/documents/7/telecharger"})
    void shouldRedirectAnonymousUsersToLogin(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
    }

    @Test
    void shouldAuthenticateBySessionAndLogoutWithCsrf() throws Exception {
        when(userDetails.loadUserByUsername("manager@example.com")).thenReturn(User.withUsername("manager@example.com")
            .password(encoder.encode("MvcTestPassword123!" )).roles("GESTIONNAIRE").build());
        var result = mvc.perform(post("/login").with(csrf()).param("email","manager@example.com")
            .param("password","MvcTestPassword123!")).andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/dashboard")).andReturn();
        var session = (org.springframework.mock.web.MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session.getAttribute("SPRING_SECURITY_CONTEXT"));
        mvc.perform(post("/logout").session(session).with(csrf())).andExpect(redirectedUrl("/login?logout"));
        assertTrue(session.isInvalid());
    }

    @Test
    void shouldRedirectFailedLoginWithoutLeakingDetails() throws Exception {
        when(userDetails.loadUserByUsername(any())).thenThrow(new org.springframework.security.core.userdetails.UsernameNotFoundException("Private SQL"));
        mvc.perform(post("/login").with(csrf()).param("email","wrong@example.com").param("password","wrong"))
            .andExpect(redirectedUrl("/login?error"));
        mvc.perform(get("/login?error")).andExpect(status().isOk()).andExpect(content().string(not(containsString("Private SQL"))));
    }

    @Test
    void shouldExposeGoogleAuthorizationEntry() throws Exception {
        mvc.perform(get("/login")).andExpect(content().string(containsString("/oauth2/authorization/google")));
        mvc.perform(get("/oauth2/authorization/google")).andExpect(status().is3xxRedirection())
            .andExpect(header().string("Location",startsWith("https://accounts.google.com/")));
    }

    @Test
    void shouldRegisterThroughExistingDtoIgnoringSubmittedRole() throws Exception {
        mvc.perform(post("/register").with(csrf()).param("email","new@example.com")
            .param("password","MvcTestPassword123!").param("role","GESTIONNAIRE"))
            .andExpect(redirectedUrl("/login")).andExpect(flash().attributeExists("succes"));
        verify(utilisateurs).register(new RegisterRequest("new@example.com","MvcTestPassword123!"));
    }

    @Test
    void shouldRetainEmailButNeverRenderSubmittedPasswordOnInvalidRegistration() throws Exception {
        mvc.perform(post("/register").with(csrf()).param("email","new@example.com").param("password","secret12"))
            .andExpect(status().isBadRequest()).andExpect(model().attributeHasFieldErrors("form","password"))
            .andExpect(content().string(containsString("new@example.com")))
            .andExpect(content().string(not(containsString("secret12"))));
        verifyNoInteractions(utilisateurs);
    }

    @Test
    void shouldHandleDuplicateEmailWithoutRenderingPassword() throws Exception {
        when(utilisateurs.register(any())).thenThrow(new EmailAlreadyExistsException("Email existant"));
        mvc.perform(post("/register").with(csrf()).param("email","new@example.com").param("password","MvcTestPassword123!"))
            .andExpect(status().isBadRequest()).andExpect(model().attributeHasFieldErrors("form","email"))
            .andExpect(content().string(not(containsString("MvcTestPassword123!"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/dashboard","/patrimoine/biens","/patrimoine/biens/nouveau","/patrimoine/biens/10",
        "/patrimoine/biens/10/modifier","/patrimoine/biens/10/equipements","/patrimoine/biens/10/equipements/nouveau",
        "/patrimoine/biens/10/equipements/5/modifier","/patrimoine/biens/10/disponibilites",
        "/patrimoine/biens/10/disponibilites/nouveau","/patrimoine/biens/10/disponibilites/6/modifier",
        "/patrimoine/biens/10/documents","/patrimoine/biens/10/affectations"})
    void shouldActuallyRenderEveryMvcPage(String path) throws Exception {
        mvc.perform(get(path).with(user("manager@example.com").roles("GESTIONNAIRE")))
            .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
            .andExpect(content().string(matchesPattern("(?s).*href=\"/css/proptech.css\".*href=\"/css/proptech-signature.css\".*href=\"/css/maintenance-signature.css\".*href=\"/css/patrimoine-signature.css\".*</head>.*")))
            .andExpect(content().string(containsString("class=\"espace-maintenance patrimoine-layout\"")))
            .andExpect(content().string(containsString("class=\"navigation-espace\"")))
            .andExpect(content().string(matchesPattern("(?s).*<nav[^>]*class=\"navigation-espace\".*<div class=\"profil\".*<form[^>]*action=\"/logout\".*name=\"_csrf\".*</nav>.*<main.*")))
            .andExpect(content().string(not(containsString("class=\"app-header\""))))
            .andExpect(content().string(not(containsString("class=\"workspace\""))))
            .andExpect(content().string(containsString("href=\"/images/branding/favicon.png\"")))
            .andExpect(content().string(containsString("src=\"/images/branding/proptech-ivoire.png\"")))
            .andExpect(content().string(not(containsString("À venir dans votre espace"))))
            .andExpect(content().string(containsString("PropTech")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/dashboard", "/patrimoine/biens", "/patrimoine/biens/nouveau",
        "/patrimoine/biens/10/equipements", "/patrimoine/biens/10/documents"})
    void shouldHighlightCurrentSectionAndRenderOnlyOneLogoutInSidebar(String path) throws Exception {
        String section = path.startsWith("/patrimoine/") ? "/patrimoine/biens" : "/dashboard";
        String html = mvc.perform(get(path).with(user("manager@example.com").roles("GESTIONNAIRE")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(java.util.regex.Pattern.compile("<a[^>]*href=\"" + section
            + "\"[^>]*aria-current=\"page\"").matcher(html).find());
        assertEquals(1L, java.util.regex.Pattern.compile("action=\"/logout\"").matcher(html).results().count());
        assertTrue(html.indexOf("class=\"profil\"") < html.indexOf("action=\"/logout\""));
        assertTrue(html.indexOf("action=\"/logout\"") < html.indexOf("</nav>"));
    }

    @ParameterizedTest
    @CsvSource({
        "GESTIONNAIRE, /dashboard, true, true, true, true, true",
        "PROPRIETAIRE, /dashboard, true, true, false, false, true",
        "LOCATAIRE, /dashboard, false, true, true, false, false",
        "PRESTATAIRE, /dashboard, false, false, false, true, false",
        "CANDIDAT, /dashboard, false, false, false, false, false",
        "AGENT, /patrimoine/biens, true, false, false, false, false"
    })
    void shouldKeepSharedNavigationRoleAware(String role, String path, boolean patrimoine,
            boolean contrats, boolean incidents, boolean interventions, boolean reporting) throws Exception {
        when(profil.courant()).thenReturn(new UtilisateurResponse(1L,"member@example.com",true,role));
        String html = mvc.perform(get(path).with(user("member@example.com").roles(role)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String navigation = html.substring(html.indexOf("<nav"), html.indexOf("</nav>") + 6);
        assertEquals(patrimoine, navigation.contains("href=\"/patrimoine/biens\""));
        assertEquals(contrats, navigation.contains("href=\"/contrats\""));
        assertEquals(incidents, navigation.contains("href=\"/incidents\""));
        assertEquals(interventions, navigation.contains("href=\"/interventions\""));
        assertEquals(reporting, navigation.contains("href=\"/reporting\""));
        assertTrue(navigation.contains("member@example.com"));
        assertTrue(navigation.contains("action=\"/logout\""));
    }

    @Test
    void shouldRenderAccessDeniedWithSharedThemeAndBranding() throws Exception {
        mvc.perform(get("/access-denied").with(user("manager@example.com").roles("GESTIONNAIRE")))
            .andExpect(status().isForbidden())
            .andExpect(content().string(containsString("href=\"/css/proptech-signature.css\"")))
            .andExpect(content().string(containsString("href=\"/images/branding/favicon.png\"")))
            .andExpect(content().string(containsString("src=\"/images/branding/proptech.png\"")));
    }

    @Test
    void shouldPaginateAndKeepArchiveFilter() throws Exception {
        when(lecture.lister(any(),any())).thenReturn(new PageImpl<>(List.of(new BienLigneResponse(bien,"owner@example.com")),
            PageRequest.of(1,20),50));
        mvc.perform(get("/patrimoine/biens").param("page","1").param("statut","ARCHIVES").with(user("manager@example.com")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("statut=ARCHIVES")));
        verify(lecture).lister(eq(PatrimoineLectureService.Statut.ARCHIVES),eq(PageRequest.of(1,20,Sort.by("id"))));
    }

    @Test
    void shouldCreateAndRedirectWithoutCallingRestController() throws Exception {
        mvc.perform(post("/patrimoine/biens").with(user("manager@example.com")).with(csrf())
            .param("reference","NEW-1").param("adresse","Rue 1").param("ville","El Jadida")
            .param("type","Maison").param("surface","80.50").param("proprietaireId","3"))
            .andExpect(redirectedUrl(BASE)).andExpect(flash().attributeExists("succes"));
        verify(biens).create(new BienCreateRequest("NEW-1","Rue 1","El Jadida","Maison",new BigDecimal("80.50"),3L));
    }

    @Test
    void shouldPreserveInvalidPropertyFields() throws Exception {
        mvc.perform(post("/patrimoine/biens").with(user("manager@example.com")).with(csrf())
            .param("reference","KEPT").param("surface","-1"))
            .andExpect(status().isBadRequest()).andExpect(model().attributeHasFieldErrors("form","surface"))
            .andExpect(content().string(containsString("KEPT")));
        verify(biens,never()).create(any());
    }

    @Test
    void shouldKeepValuesWhenNumericConversionFails() throws Exception {
        mvc.perform(post("/patrimoine/biens").with(user("manager@example.com")).with(csrf())
            .param("reference","KEEP-NUMBER").param("adresse","Rue 1").param("ville","Rabat")
            .param("type","Maison").param("surface","not-a-number").param("proprietaireId","3"))
            .andExpect(status().isBadRequest()).andExpect(view().name("patrimoine/biens/creation"))
            .andExpect(content().string(containsString("KEEP-NUMBER")));
    }

    @Test
    void shouldRetainFormOnDuplicateReference() throws Exception {
        when(biens.create(any())).thenThrow(new ReferenceBienAlreadyExistsException("Duplicate"));
        mvc.perform(post("/patrimoine/biens").with(user("manager@example.com")).with(csrf())
            .param("reference","EXISTS").param("adresse","Rue 1").param("ville","El Jadida")
            .param("type","Maison").param("surface","80").param("proprietaireId","3"))
            .andExpect(status().isConflict()).andExpect(model().attributeHasFieldErrors("form","reference"))
            .andExpect(content().string(containsString("EXISTS")));
    }

    @Test
    void shouldUpdateOnlyEditableFields() throws Exception {
        mvc.perform(post(BASE+"/modifier").with(user("manager@example.com")).with(csrf())
            .param("adresse","Rue 2").param("ville","Rabat").param("type","Maison").param("surface","120")
            .param("actif","false").param("proprietaireId","99"))
            .andExpect(redirectedUrl(BASE));
        verify(biens).update(10L,new BienUpdateRequest("Rue 2","Rabat","Maison",new BigDecimal("120")));
    }

    @Test
    void shouldUseBienIdFromPathForAffectation() throws Exception {
        mvc.perform(post(BASE+"/affectations").with(user("manager@example.com")).with(csrf())
            .param("agentId","4").param("bienId","99"))
            .andExpect(redirectedUrl(BASE+"/affectations"));
        verify(affectations).affecter(new AffectationAgentBienRequest(10L,4L));
    }

    @Test
    void shouldRenderInvalidAffectation() throws Exception {
        mvc.perform(post(BASE+"/affectations").with(user("manager@example.com")).with(csrf()).param("agentId","-1"))
            .andExpect(status().isBadRequest()).andExpect(model().attributeHasFieldErrors("form","agentId"));
        verify(affectations,never()).affecter(any());
    }

    @Test
    void shouldCreateAndUpdateEquipment() throws Exception {
        mvc.perform(post(BASE+"/equipements").with(user("manager@example.com")).with(csrf()).param("nom","Four").param("etat","Neuf"))
            .andExpect(redirectedUrl(BASE+"/equipements"));
        verify(equipements).create(10L,new EquipementCreateRequest("Four","Neuf"));
        mvc.perform(post(BASE+"/equipements/5/modifier").with(user("manager@example.com")).with(csrf()).param("nom","Four").param("etat","Bon"))
            .andExpect(redirectedUrl(BASE+"/equipements"));
        verify(equipements).update(10L,5L,new EquipementUpdateRequest("Four","Bon"));
    }

    @Test
    void shouldRenderEquipmentValidationErrors() throws Exception {
        mvc.perform(post(BASE+"/equipements").with(user("manager@example.com")).with(csrf()).param("nom",""))
            .andExpect(status().isBadRequest()).andExpect(model().attributeHasFieldErrors("form","nom","etat"));
    }

    @Test
    void shouldCreateAndUpdatePeriodsUsingIsoDates() throws Exception {
        mvc.perform(post(BASE+"/disponibilites").with(user("manager@example.com")).with(csrf())
            .param("debut","2026-12-01").param("motif","Travaux").param("bloquante","true"))
            .andExpect(redirectedUrl(BASE+"/disponibilites"));
        verify(disponibilites).create(10L,new DisponibiliteCreateRequest(LocalDate.of(2026,12,1),null,"Travaux",true));
        mvc.perform(post(BASE+"/disponibilites/6/modifier").with(user("manager@example.com")).with(csrf())
            .param("debut","2026-12-01").param("fin","2026-12-02").param("motif","Information").param("bloquante","false"))
            .andExpect(redirectedUrl(BASE+"/disponibilites"));
        verify(disponibilites).update(10L,6L,new DisponibiliteUpdateRequest(LocalDate.of(2026,12,1),LocalDate.of(2026,12,2),"Information",false));
    }

    @Test
    void shouldRejectReversedAndMalformedDates() throws Exception {
        mvc.perform(post(BASE+"/disponibilites").with(user("manager@example.com")).with(csrf())
            .param("debut","2026-12-02").param("fin","2026-12-01").param("motif","Travaux").param("bloquante","true"))
            .andExpect(status().isBadRequest()).andExpect(model().attributeHasFieldErrors("form","periodeValide"));
        mvc.perform(post(BASE+"/disponibilites").with(user("manager@example.com")).with(csrf())
            .param("debut","not-a-date").param("motif","Travaux").param("bloquante","true"))
            .andExpect(status().isBadRequest()).andExpect(view().name("patrimoine/disponibilites/form"))
            .andExpect(content().string(containsString("Travaux")));
        verify(disponibilites,never()).create(anyLong(),any());
    }

    @Test
    void shouldVerifyAvailabilityWithoutMutation() throws Exception {
        when(disponibilites.verifierDisponibilite(anyLong(),any(),any())).thenReturn(
            new VerificationDisponibiliteResponse(10L,LocalDate.of(2026,12,1),null,false));
        mvc.perform(get(BASE+"/disponibilites/verifier").with(user("manager@example.com")).param("debut","2026-12-01"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Le bien est indisponible")));
    }

    @Test
    void shouldUploadAndDownloadOnlyThroughSecureMvcRoute() throws Exception {
        var file = new MockMultipartFile("file","plan.pdf","application/pdf",new byte[]{1,2});
        mvc.perform(multipart(BASE+"/documents").file(file).with(user("manager@example.com")).with(csrf()))
            .andExpect(redirectedUrl(BASE+"/documents"));
        verify(documents).upload(10L,file);
        byte[] bytes = {1,2,3};
        when(documents.download(10L,7L)).thenReturn(new DocumentDownload(new ByteArrayResource(bytes),"plan été.pdf","application/pdf",3));
        mvc.perform(get(BASE+"/documents/7/telecharger").with(user("manager@example.com")))
            .andExpect(status().isOk()).andExpect(content().bytes(bytes))
            .andExpect(header().string("X-Content-Type-Options","nosniff"))
            .andExpect(header().string("Cache-Control","no-store"))
            .andExpect(header().string("Content-Disposition",startsWith("attachment;")));
    }

    @Test
    void shouldRenderUploadErrorsWithoutPrivatePaths() throws Exception {
        var file = new MockMultipartFile("file","invalid.exe","application/octet-stream",new byte[]{1});
        when(documents.upload(10L,file)).thenThrow(new InvalidFileException("Private path"));
        mvc.perform(multipart(BASE+"/documents").file(file).with(user("manager@example.com")).with(csrf()))
            .andExpect(status().isBadRequest()).andExpect(content().string(not(containsString("Private path"))));
        mvc.perform(multipart(BASE+"/documents").with(user("manager@example.com")).with(csrf()))
            .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRender413InsteadOfJsonForMvcUpload() throws Exception {
        var file = new MockMultipartFile("file",new byte[]{1});
        when(documents.upload(10L,file)).thenThrow(new org.springframework.web.multipart.MaxUploadSizeExceededException(10));
        mvc.perform(multipart(BASE+"/documents").file(file).with(user("manager@example.com")).with(csrf()))
            .andExpect(status().isPayloadTooLarge()).andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
    }

    @Test
    void shouldArchiveWhenServiceChecksSucceed() throws Exception {
        mvc.perform(post(BASE+"/archiver").with(user("manager@example.com")).with(csrf()).param("confirmation","true"))
            .andExpect(redirectedUrl(BASE)).andExpect(flash().attributeExists("succes"));
        verify(biens).archiver(10L);
    }

    @Test
    void shouldRequireExplicitArchiveConfirmation() throws Exception {
        mvc.perform(post(BASE+"/archiver").with(user("manager@example.com")).with(csrf()))
            .andExpect(status().isBadRequest());
        mvc.perform(post(BASE+"/archiver").with(user("manager@example.com")).with(csrf()).param("confirmation","false"))
            .andExpect(status().isBadRequest());
        verify(biens,never()).archiver(anyLong());
    }

    @Test
    void shouldRenderArchiveBlockingReasons() throws Exception {
        doThrow(new ArchivageBienException(List.of(MotifArchivage.bloquant(DependanceArchivage.ANNONCES))))
            .when(biens).archiver(10L);
        mvc.perform(post(BASE+"/archiver").with(user("manager@example.com")).with(csrf()).param("confirmation","true"))
            .andExpect(status().isConflict()).andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
            .andExpect(content().string(containsString("ANNONCES")));
    }

    @Test
    void shouldRenderArchiveUnavailableWithoutBypass() throws Exception {
        doThrow(new ArchivageBienException(List.of(MotifArchivage.indisponible(DependanceArchivage.CONTRATS))))
            .when(biens).archiver(10L);
        mvc.perform(post(BASE+"/archiver").with(user("manager@example.com")).with(csrf()).param("confirmation","true"))
            .andExpect(status().isServiceUnavailable()).andExpect(content().string(containsString("temporairement indisponible")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/patrimoine/biens","/patrimoine/biens/10/archiver","/patrimoine/biens/10/modifier",
        "/patrimoine/biens/10/equipements/5/supprimer","/patrimoine/biens/10/documents/7/supprimer",
        "/patrimoine/biens/10/affectations/4/retirer","/patrimoine/biens/10/disponibilites/6/supprimer"})
    void shouldRejectWritesWithoutCsrf(String path) throws Exception {
        mvc.perform(post(path).with(user("manager@example.com"))).andExpect(status().isForbidden());
        verifyNoInteractions(biens,equipements,disponibilites,documents,affectations);
    }

    @Test
    void shouldDeleteChildrenAndDeactivateAffectationWithPrg() throws Exception {
        mvc.perform(post(BASE+"/equipements/5/supprimer").with(user("manager@example.com")).with(csrf())).andExpect(redirectedUrl(BASE+"/equipements"));
        mvc.perform(post(BASE+"/disponibilites/6/supprimer").with(user("manager@example.com")).with(csrf())).andExpect(redirectedUrl(BASE+"/disponibilites"));
        mvc.perform(post(BASE+"/documents/7/supprimer").with(user("manager@example.com")).with(csrf())).andExpect(redirectedUrl(BASE+"/documents"));
        mvc.perform(post(BASE+"/affectations/4/retirer").with(user("manager@example.com")).with(csrf())).andExpect(redirectedUrl(BASE+"/affectations"));
        verify(equipements).delete(10L,5L); verify(disponibilites).delete(10L,6L);
        verify(documents).delete(10L,7L); verify(affectations).desaffecter(10L,4L);
    }

    @Test
    void shouldRejectArchivedEditAndHideWriteActions() throws Exception {
        var archived = new BienResponse(10L,"ARCHIVED","Rue 1","Rabat","Maison",BigDecimal.TEN,3L,false);
        when(biens.findById(10L)).thenReturn(archived);
        when(lecture.modifiable(10L)).thenThrow(new OperationMetierException("Bien archivé"));
        mvc.perform(get(BASE+"/modifier").with(user("manager@example.com"))).andExpect(status().isConflict());
        mvc.perform(get(BASE).with(user("manager@example.com"))).andExpect(status().isOk())
            .andExpect(content().string(not(containsString("/10/archiver"))))
            .andExpect(content().string(not(containsString("/supprimer"))))
            .andExpect(content().string(containsString("/documents/7/telecharger")));
    }

    @Test
    void shouldEscapeUserSuppliedHtml() throws Exception {
        var malicious = new BienResponse(10L,"<script>alert(1)</script>","Rue 1","Rabat","Maison",BigDecimal.TEN,3L,true);
        when(lecture.lister(any(),any())).thenReturn(new PageImpl<>(List.of(new BienLigneResponse(malicious,"owner@example.com"))));
        mvc.perform(get("/patrimoine/biens").with(user("manager@example.com"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("&lt;script&gt;")))
            .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
    }

    @Test
    void shouldHideUnexpectedErrorDetailsAndHandle404() throws Exception {
        when(biens.findById(10L)).thenThrow(new IllegalStateException("Private Oracle storage path"));
        mvc.perform(get(BASE).with(user("manager@example.com"))).andExpect(status().isInternalServerError())
            .andExpect(content().string(not(containsString("Private Oracle"))));
        doThrow(new ResourceNotFoundException("Private id")).when(biens).findById(10L);
        mvc.perform(get(BASE).with(user("manager@example.com"))).andExpect(status().isNotFound());
    }
}
