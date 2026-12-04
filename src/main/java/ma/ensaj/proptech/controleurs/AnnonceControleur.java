package ma.ensaj.proptech.controleurs;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import ma.ensaj.proptech.dto.AnnonceFormulaire;
import org.springframework.beans.PropertyAccessException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.DefaultBindingErrorProcessor;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.WebDataBinder;
import java.beans.PropertyEditorSupport;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.entites.Annonce;
import ma.ensaj.proptech.entites.Bien;
import ma.ensaj.proptech.service.AnnonceService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;

@Controller
@RequestMapping("/annonces")
@RequiredArgsConstructor
public class AnnonceControleur {
    private final AnnonceService annonceService;

    @InitBinder("formulaire")
    public void configurerSaisie(WebDataBinder binder) {
        binder.setAllowedFields("bienId", "titre", "conditions", "loyer", "charges", "dateDisponibilite");
        // Conserver la saisie rejetée et afficher un message français en cas de conversion impossible.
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
                if (valeur.isEmpty()) {
                    setValue(null);
                    return;
                }
                if (!valeur.matches("-?[0-9]{1,10}(\\.[0-9]+)?")) {
                    throw new IllegalArgumentException("Montant invalide.");
                }
                setValue(new BigDecimal(valeur));
            }
        });
    }

    @GetMapping("/nouveau")
    public String nouveau(HttpSession session, Model model) {
        model.addAttribute("formulaire", new AnnonceFormulaire());
        model.addAttribute("biens", annonceService.listerBiensActifs(session));
        return "annonces/formulaire";
    }

    @GetMapping("/{id}/modifier")
    public String formulaireModification(@PathVariable Long id, HttpSession session, Model model) {
        Annonce annonce = annonceService.consulterMonBrouillon(session, id);
        model.addAttribute("annonceId", id);
        AnnonceFormulaire formulaire = new AnnonceFormulaire();
        formulaire.setBienId(annonce.getBien().getId());
        formulaire.setTitre(annonce.getTitre());
        formulaire.setConditions(annonce.getConditions());
        formulaire.setLoyer(annonce.getLoyer());
        formulaire.setCharges(annonce.getCharges());
        formulaire.setDateDisponibilite(annonce.getDateDisponibilite());
        model.addAttribute("formulaire", formulaire);
        model.addAttribute("biens", annonceService.listerBiensActifs(session));
        return "annonces/formulaire";
    }

    @PostMapping({"", "/{annonceId}/modifier"})
    public String enregistrer(@PathVariable(required = false) Long annonceId, HttpSession session, Model model,
                              @Valid @ModelAttribute("formulaire") AnnonceFormulaire formulaire, BindingResult resultat) {
        List<Bien> biens = annonceService.listerBiensActifs(session);
        Long bienId = formulaire.getBienId();
        if (!resultat.hasFieldErrors("bienId") && biens.stream().noneMatch(bien -> bien.getId().equals(bienId))) {
            resultat.rejectValue("bienId", "bien.inactif", "Sélectionnez un bien actif.");
        }
        if (!resultat.hasErrors()) {
            try {
                Annonce annonce = annonceId == null
                        ? annonceService.creerBrouillon(session, bienId, formulaire.getTitre(), formulaire.getConditions(),
                                formulaire.getLoyer(), formulaire.getCharges(), formulaire.getDateDisponibilite())
                        : annonceService.modifierBrouillon(session, annonceId, bienId, formulaire.getTitre(), formulaire.getConditions(),
                                formulaire.getLoyer(), formulaire.getCharges(), formulaire.getDateDisponibilite());
                return "redirect:/annonces/" + annonce.getId();
            } catch (IllegalArgumentException e) {
                resultat.reject("annonce.invalide", e.getMessage());
                biens = annonceService.listerBiensActifs(session);
            }
        }
        if (annonceId != null) {
            annonceService.consulterMonBrouillon(session, annonceId);
            model.addAttribute("annonceId", annonceId);
        }
        model.addAttribute("biens", biens);
        return "annonces/formulaire";
    }

    @GetMapping("/{id}")
    public String details(@PathVariable Long id, HttpSession session, Model model) {
        Annonce annonce = annonceService.consulterMonBrouillon(session, id);
        model.addAttribute("annonce", annonce);
        model.addAttribute("score", annonceService.calculerCompletude(annonce));
        return "annonces/details";
    }

    @GetMapping("/mes-brouillons")
    public String mesBrouillons(HttpSession session, Model model) {
        model.addAttribute("brouillons", annonceService.listerMesBrouillons(session));
        return "annonces/mes-brouillons";
    }

    @ExceptionHandler(SecurityException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ResponseBody
    public String accesRefuse() {
        return "Accès réservé aux agents actifs.";
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ResponseBody
    public String introuvable() {
        return "Brouillon introuvable.";
    }
}
