package ma.ensaj.proptech.controller;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.InterventionService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;

@Controller
@RequestMapping("/interventions")
@RequiredArgsConstructor
public class InterventionController {

    private final InterventionService interventionService;


    // Liste : prestataire = ses interventions, gestionnaire = toutes
    @GetMapping
    @PreAuthorize("hasAnyRole('PRESTATAIRE','GESTIONNAIRE')")
    public String liste(Principal principal, Authentication auth, Model model) {

        boolean gestionnaire = estGestionnaire(auth);

        model.addAttribute("interventions", gestionnaire
                ? interventionService.toutes(principal.getName())
                : interventionService.mesInterventions(principal.getName()));
        model.addAttribute("gestionnaire", gestionnaire);

        return "interventions/liste";
    }


    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PRESTATAIRE','GESTIONNAIRE')")
    public String detail(@PathVariable Long id,
            Principal principal, Authentication auth, Model model) {

        boolean gestionnaire = estGestionnaire(auth);

        model.addAttribute("intervention",
                interventionService.detail(id, principal.getName()));
        model.addAttribute("historiqueRapports",
                interventionService.historiqueRapports(id, principal.getName()));
        model.addAttribute("gestionnaire", gestionnaire);

        if (gestionnaire) {
            model.addAttribute("corrections",
                    interventionService.corrections(id, principal.getName()));
        }

        return "interventions/detail";
    }


    @PostMapping("/{id}/avancer")
    @PreAuthorize("hasRole('PRESTATAIRE')")
    public String avancer(@PathVariable Long id,
            @RequestParam(required = false)
                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateDebut,
            @RequestParam(required = false)
                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin,
            @RequestParam(required = false) String rapport,
            @RequestParam(required = false) String checklist,
            @RequestParam(required = false) String referencesPieces,
            @RequestParam(required = false) BigDecimal cout,
            Principal principal,
            RedirectAttributes redirect) {

        return executer(id, redirect, () ->
            interventionService.avancer(
                id, principal.getName(), dateDebut, dateFin,
                rapport, cout, checklist, referencesPieces, null),
            "Intervention mise a jour");
    }


    @PostMapping("/{id}/cloturer")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String cloturer(@PathVariable Long id,
            Principal principal, RedirectAttributes redirect) {

        return executer(id, redirect, () ->
            interventionService.cloturer(id, principal.getName()),
            "Intervention cloturee");
    }


    @PostMapping("/{id}/corriger")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String corriger(@PathVariable Long id,
            @RequestParam String motif,
            @RequestParam(required = false)
                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateDebut,
            @RequestParam(required = false)
                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin,
            @RequestParam(required = false) String rapport,
            @RequestParam(required = false) String checklist,
            @RequestParam(required = false) String referencesPieces,
            @RequestParam(required = false) BigDecimal cout,
            Principal principal,
            RedirectAttributes redirect) {

        return executer(id, redirect, () ->
            interventionService.corriger(
                id, principal.getName(), motif, dateDebut, dateFin,
                rapport, cout, checklist, referencesPieces, null),
            "Correction enregistree");
    }


    @PostMapping("/{id}/relancer-rapport")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String relancerRapport(@PathVariable Long id,
            Principal principal, RedirectAttributes redirect) {

        return executer(id, redirect, () ->
            interventionService.relancerSynchronisationRapport(id, principal.getName()),
            "Synchronisation du rapport relancee");
    }


    private boolean estGestionnaire(Authentication auth) {

        return auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_GESTIONNAIRE"));
    }

    private String executer(Long id, RedirectAttributes redirect,
            Runnable action, String messageSucces) {

        try {
            action.run();
            redirect.addFlashAttribute("succes", messageSucces);

        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("erreur", e.getMessage());
        }

        return "redirect:/interventions/" + id;
    }
}
