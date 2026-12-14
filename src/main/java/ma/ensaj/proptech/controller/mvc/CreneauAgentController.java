package ma.ensaj.proptech.controller.mvc;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import ma.ensaj.proptech.dto.response.CreneauAgentResponse;
import org.springframework.format.annotation.DateTimeFormat;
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
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm");
    private final CreneauAgentService creneaux;

    @InitBinder("formulaire")
    void champsAutorises(WebDataBinder binder) { binder.setAllowedFields("debut", "fin"); }

    @GetMapping
    public String consulter(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate semaine,
            Model model) {
        model.addAttribute("formulaire", new CreneauAgentFormulaire());
        return afficherPage(page, taille, semaine, model);
    }

    @PostMapping
    public String creer(@Valid @ModelAttribute("formulaire") CreneauAgentFormulaire formulaire,
            BindingResult resultat, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate semaine,
            Model model) {
        if (!resultat.hasErrors()) {
            try {
                creneaux.creer(formulaire);
                return semaine == null ? "redirect:/creneaux-agents"
                        : "redirect:/creneaux-agents?semaine=" + lundiDe(formulaire.getDebut().toLocalDate());
            } catch (ConflitMetierException e) {
                resultat.reject("creneau.conflit", e.getMessage());
            }
        }
        return afficherPage(page, taille, semaine, model);
    }

    private String afficherPage(int page, int taille, LocalDate semaine, Model model) {
        var lundi = lundiDe(semaine == null ? LocalDate.now() : semaine);
        model.addAttribute("pagination", creneaux.consulter(page, taille));
        model.addAttribute("taille", taille);
        model.addAttribute("lundi", lundi);
        var disponibilites = creneaux.consulterPeriode(lundi.atStartOfDay(), lundi.plusWeeks(1).atStartOfDay());
        model.addAttribute("jours", repartirParJour(lundi, disponibilites));
        return "creneaux/liste";
    }
    private LocalDate lundiDe(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private Map<LocalDate, List<String>> repartirParJour(LocalDate lundi, List<CreneauAgentResponse> disponibilites) {
        Map<LocalDate, List<String>> jours = new LinkedHashMap<>();
        for (int i = 0; i < 7; i++) {
            LocalDate jour = lundi.plusDays(i);
            var debutJour = jour.atStartOfDay();
            var finJour = jour.plusDays(1).atStartOfDay();
            List<String> horaires = new ArrayList<>();
            for (CreneauAgentResponse c : disponibilites) {
                if (c.debut().isBefore(finJour) && c.fin().isAfter(debutJour)) {
                    String debut = c.debut().isBefore(debutJour) ? "00:00" : HEURE.format(c.debut());
                    String fin = c.fin().isBefore(finJour) ? HEURE.format(c.fin()) : "24:00";
                    horaires.add(debut + " – " + fin);
                }
            }
            jours.put(jour, horaires);
        }
        return jours;
    }
}
