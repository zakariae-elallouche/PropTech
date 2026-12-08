package ma.ensaj.proptech.controller.mvc;

import jakarta.validation.Valid;
import ma.ensaj.proptech.dto.request.FiltreCatalogue;
import ma.ensaj.proptech.entity.StatutAnnonce;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.mapper.AnnonceMapper;
import ma.ensaj.proptech.exception.ConflitMetierException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ma.ensaj.proptech.service.AnnonceService;
import org.springframework.beans.PropertyAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.*;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import java.beans.PropertyEditorSupport;
import java.math.BigDecimal;

/** Existing draft journey from 6863423, adapted to official security and DTOs. */
@Controller @RequestMapping("/annonces") @RequiredArgsConstructor
public class AnnonceController {
    private final AnnonceService annonces;
    private final AnnonceMapper mapper;
    private final ma.ensaj.proptech.security.UtilisateurCourant courant;

    @InitBinder("formulaire")
    public void configurerSaisie(WebDataBinder binder) {
        binder.setAllowedFields("bienId", "titre", "conditions", "loyer", "charges", "dateDisponibilite");
        binder.setBindingErrorProcessor(new DefaultBindingErrorProcessor() {
            @Override
            public void processPropertyAccessException(PropertyAccessException erreur, BindingResult resultat) {
                String champ = erreur.getPropertyName();
                String message = switch (champ) {
                    case "bienId" -> "Sélectionnez un bien actif.";
                    case "dateDisponibilite" -> "Saisissez une date au format AAAA-MM-JJ.";
                    case "loyer", "charges" -> "Saisissez un montant avec au plus 10 chiffres entiers et 2 décimales.";
                    default -> "La valeur saisie est invalide.";
                };
                resultat.addError(new FieldError(resultat.getObjectName(), champ, erreur.getValue(), true,
                        resultat.resolveMessageCodes(erreur.getErrorCode(), champ), null, message));
            }
        });
        binder.registerCustomEditor(BigDecimal.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String texte) {
                String valeur = texte.strip().replace(',', '.');
                if (valeur.isEmpty()) { setValue(null); return; }
                if (!valeur.matches("-?[0-9]{1,10}(\\.[0-9]+)?")) {
                    throw new IllegalArgumentException("Montant invalide.");
                }
                setValue(new BigDecimal(valeur));
            }
        });
    }

    @GetMapping({"", "/mes-brouillons"})
    public String mesBrouillons(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille, Model model) {
        return mesAnnonces(StatutAnnonce.BROUILLON, page, taille, model);
    }

    @GetMapping("/mes-annonces")
    public String mesAnnonces(@RequestParam(defaultValue="BROUILLON") StatutAnnonce statut,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int taille, Model model) {
        var resultats = annonces.listerMesAnnonces(statut, page, taille);
        model.addAttribute("statut", statut);
        model.addAttribute("etats", StatutAnnonce.values());
        model.addAttribute("pagination", resultats);
        return "annonces/mes-brouillons";
    }

    @GetMapping("/catalogue")
    public String catalogue(@Valid @ModelAttribute("filtre") FiltreCatalogue filtre, BindingResult erreurs,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int taille, Model model,
            jakarta.servlet.http.HttpServletResponse reponse) {
        if (erreurs.hasErrors()) {
            courant.exigerLecteurCatalogue();
            reponse.setStatus(400);
        } else {
            model.addAttribute("pagination", annonces.catalogue(filtre, page, taille));
        }
        return "annonces/catalogue";
    }

    @GetMapping("/nouveau")
    public String nouveau(@RequestParam(defaultValue = "0") int biensPage, Model model) {
        model.addAttribute("formulaire", new AnnonceFormulaire());
        chargerBiens(model, biensPage);
        return "annonces/formulaire";
    }

    @GetMapping("/{id}/modifier")
    public String formulaireModification(@PathVariable Long id,
            @RequestParam(defaultValue = "0") int biensPage, Model model) {
        var annonce = annonces.consulterMonBrouillon(id);
        model.addAttribute("annonceId", id);
        model.addAttribute("formulaire", mapper.toFormulaire(annonce));
        model.addAttribute("bienSelectionne", annonce.bien());
        chargerBiens(model, biensPage);
        return "annonces/formulaire";
    }

    @PostMapping({"", "/{annonceId}/modifier"})
    public String enregistrer(@PathVariable(required = false) Long annonceId,
            @Valid @ModelAttribute("formulaire") AnnonceFormulaire formulaire, BindingResult resultat,
            @RequestParam(defaultValue = "0") int biensPage, Model model) {
        // Also authorize invalid submissions: no view of another agent's draft on error.
        if (annonceId != null) {
            var existante = annonces.consulterMonBrouillon(annonceId);
            model.addAttribute("annonceId", annonceId);
            model.addAttribute("bienSelectionne", existante.bien());
        }
        chargerBiens(model, biensPage);
        if (!resultat.hasErrors()) {
            try {
                var annonce = annonceId == null ? annonces.creerBrouillon(formulaire)
                        : annonces.modifierBrouillon(annonceId, formulaire);
                return "redirect:/annonces/" + annonce.id();
            } catch (IllegalArgumentException e) {
                resultat.reject("annonce.invalide", e.getMessage());
            }
        }
        return "annonces/formulaire";
    }

    @PostMapping("/{id}/publier")
    public String publier(@PathVariable Long id, RedirectAttributes flash) {
        try {
            annonces.publier(id);
            flash.addFlashAttribute("succes", "Votre annonce a été publiée.");
        } catch (ConflitMetierException e) {
            flash.addFlashAttribute("refus", e.getMessage());
        }
        return "redirect:/annonces/" + id;
    }

    @PostMapping("/{id}/desactiver")
    public String desactiver(@PathVariable Long id, RedirectAttributes flash) {
        try {
            annonces.desactiver(id);
            flash.addFlashAttribute("succes", "Annonce désactivée. Elle a été retirée du catalogue.");
        } catch (ConflitMetierException e) {
            flash.addFlashAttribute("refus", e.getMessage());
        }
        return "redirect:/annonces/" + id;
    }

    @GetMapping("/{id}")
    public String details(@PathVariable Long id, Model model) {
        var annonce = annonces.consulterMonAnnonce(id);
        model.addAttribute("annonce", annonce);
        model.addAttribute("score", annonce.completude());
        return "annonces/details";
    }

    private void chargerBiens(Model model, int page) {
        var resultats = annonces.listerBiensActifs(page, 100);
        model.addAttribute("biens", resultats.getContent());
        model.addAttribute("biensPagination", resultats);
        model.addAttribute("biensPage", page);
    }
}
