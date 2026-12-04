package ma.ensaj.proptech.vues;

import ma.ensaj.proptech.entites.Annonce;
import ma.ensaj.proptech.entites.Bien;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import ma.ensaj.proptech.dto.AnnonceFormulaire;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import java.nio.charset.StandardCharsets;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AnnonceVuesTest {
    private String rendre(String vue, Map<String, Object> modele) throws Exception {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/annonces/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        var moteur = new SpringTemplateEngine();
        moteur.setTemplateResolver(resolver);

        var servlet = new MockServletContext();
        var requete = new MockHttpServletRequest(servlet);
        requete.getSession().setAttribute("csrfToken", "jeton-de-test");
        try (var contexte = new StaticWebApplicationContext()) {
            contexte.setServletContext(servlet);
            contexte.refresh();
            requete.setAttribute(DispatcherServlet.WEB_APPLICATION_CONTEXT_ATTRIBUTE, contexte);
            var vues = new ThymeleafViewResolver();
            vues.setApplicationContext(contexte);
            vues.setTemplateEngine(moteur);
            vues.setCharacterEncoding("UTF-8");
            var reponse = new MockHttpServletResponse();
            vues.resolveViewName(vue, Locale.FRANCE).render(modele, requete, reponse);
            return reponse.getContentAsString(StandardCharsets.UTF_8);
        }
    }

    private Bien bienDeTest() {
        Bien bien = new Bien();
        bien.setId(17L);
        bien.setReference("TEST-17");
        bien.setTitre("Studio de test");
        bien.setVille("El Jadida");
        return bien;
    }

    @Test
    void formulaireDeModificationAvecAnnulationEtJeton() throws Exception {
        String html = rendre("formulaire", Map.of("annonceId", 42L, "biens", List.of(bienDeTest()),
                "formulaire", new AnnonceFormulaire()));
        assertTrue(html.contains("action=\"/annonces/42/modifier\""));
        assertTrue(html.contains("href=\"/annonces/42\">Annuler"));
        assertTrue(html.contains("name=\"_csrf\" value=\"jeton-de-test\""));
        assertTrue(html.contains("Enregistrer les modifications"));
    }

    @Test
    void formulaireSansBien() throws Exception {
        String html = rendre("formulaire", Map.of("biens", List.of(), "formulaire", new AnnonceFormulaire()));
        assertTrue(html.contains("Aucun bien autorisé"));
        assertTrue(html.contains("disabled="));
        assertTrue(html.contains("action=\"/annonces\""));
        assertTrue(html.contains("name=\"_csrf\" value=\"jeton-de-test\""));
    }

    @Test
    void formulaireApresErreur() throws Exception {
        var saisie = new AnnonceFormulaire();
        saisie.setBienId(17L);
        saisie.setTitre("Studio <A>");
        saisie.setConditions("Meublé");
        saisie.setCharges(BigDecimal.ZERO);
        var erreurs = new BeanPropertyBindingResult(saisie, "formulaire");
        erreurs.addError(new FieldError("formulaire", "loyer", "abc", true, null, null, "Montant invalide"));
        erreurs.addError(new FieldError("formulaire", "dateDisponibilite", "date invalide", true, null, null, "Date invalide"));
        String html = rendre("formulaire", Map.of("biens", List.of(bienDeTest()), "formulaire", saisie,
                BindingResult.MODEL_KEY_PREFIX + "formulaire", erreurs));
        for (String attendu : List.of("selected=", "TEST-17", "Studio &lt;A&gt;",
                "value=\"abc\"", "value=\"0\"", "value=\"date invalide\"", ">Montant invalide<", ">Date invalide<")) {
            assertTrue(html.contains(attendu), attendu);
        }
        String contenu = html.substring(html.indexOf("<textarea"), html.indexOf("</textarea>"));
        assertEquals("Meublé", org.springframework.web.util.HtmlUtils.htmlUnescape(
                contenu.substring(contenu.indexOf('>') + 1)).strip());
        assertFalse(html.contains("disabled="));
    }

    @Test
    void listeVidePuisListeAvecLienVersLeBrouillon() throws Exception {
        String vide = rendre("mes-brouillons", Map.of("brouillons", List.of()));
        assertTrue(vide.contains("Vous n’avez aucun brouillon."));
        Annonce annonce = new Annonce();
        annonce.setId(42L);
        annonce.setBien(bienDeTest());
        annonce.setTitre("Studio de test");
        String html = rendre("mes-brouillons", Map.of("brouillons", List.of(annonce)));
        assertTrue(html.contains("href=\"/annonces/42\""));
        assertFalse(html.contains("Vous n’avez aucun brouillon."));
    }

    @Test
    void ficheMinimalePuisComplete() throws Exception {
        Annonce annonce = new Annonce();
        annonce.setBien(bienDeTest());
        annonce.setTitre("Studio");
        String minimale = rendre("details", Map.of("annonce", annonce, "score", 2));
        assertEquals(4, minimale.split("À renseigner", -1).length - 1);
        assertTrue(minimale.contains("2 sur 6"));

        annonce.setConditions("Meublé");
        annonce.setLoyer(new BigDecimal("950.50"));
        annonce.setCharges(BigDecimal.ZERO);
        annonce.setDateDisponibilite(LocalDate.of(2027, 3, 1));
        String complete = rendre("details", Map.of("annonce", annonce, "score", 6));
        for (String attendu : List.of("BROUILLON", "6 sur 6", "950,50 DH", "0,00 DH", "01/03/2027")) {
            assertTrue(complete.contains(attendu), attendu);
        }
    }
}
