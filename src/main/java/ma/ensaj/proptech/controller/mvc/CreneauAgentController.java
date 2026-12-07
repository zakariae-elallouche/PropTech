package ma.ensaj.proptech.controller.mvc;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.CreneauAgentFormulaire;
import ma.ensaj.proptech.exception.ConflitMetierException;
import ma.ensaj.proptech.service.CreneauAgentService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;

@Controller @RequestMapping("/creneaux-agents") @RequiredArgsConstructor
public class CreneauAgentController {
    private final CreneauAgentService creneaux;

    @InitBinder("formulaire")
    void champsAutorises(WebDataBinder binder) { binder.setAllowedFields("debut", "fin"); }

    @GetMapping
    public String consulter(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille, Model model) {
        model.addAttribute("formulaire", new CreneauAgentFormulaire());
        model.addAttribute("pagination", creneaux.consulter(page, taille));
        return "creneaux/liste";
    }

    @PostMapping
    public String creer(@Valid @ModelAttribute("formulaire") CreneauAgentFormulaire formulaire,
            BindingResult resultat, Model model) {
        // Read also checks the current account when validation fails.
        model.addAttribute("pagination", creneaux.consulter(0, 20));
        if (!resultat.hasErrors()) {
            try {
                creneaux.creer(formulaire);
                return "redirect:/creneaux-agents";
            } catch (ConflitMetierException e) {
                resultat.reject("creneau.conflit", e.getMessage());
            }
        }
        return "creneaux/liste";
    }
}
