package ma.ensaj.proptech.controller;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.IncidentResponse;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.service.IncidentService;
import ma.ensaj.proptech.service.InterventionService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

@Controller
@RequestMapping("/incidents")
@RequiredArgsConstructor
public class IncidentController {

    private final IncidentService incidentService;
    private final InterventionService interventionService;


    // Liste : locataire = ses demandes, gestionnaire = tout
    @GetMapping
    @PreAuthorize("hasAnyRole('LOCATAIRE','GESTIONNAIRE')")
    public String liste(Principal principal, Authentication auth, Model model) {

        boolean gestionnaire = estGestionnaire(auth);

        model.addAttribute("incidents", gestionnaire
                ? incidentService.tous(principal.getName())
                : incidentService.mesIncidents(principal.getName()));
        model.addAttribute("gestionnaire", gestionnaire);

        return "incidents/liste";
    }


    @GetMapping("/nouveau")
    @PreAuthorize("hasRole('LOCATAIRE')")
    public String formulaire(Principal principal, Model model) {

        model.addAttribute("biens",
                incidentService.biensSignalables(principal.getName()));
        model.addAttribute("categories", Incident.CATEGORIES.stream().sorted().toList());
        model.addAttribute("priorites", Incident.PRIORITES.stream().sorted().toList());

        return "incidents/nouveau";
    }


    @PostMapping
    @PreAuthorize("hasRole('LOCATAIRE')")
    public String signaler(@RequestParam Long bienId,
            @RequestParam String description,
            @RequestParam String categorie,
            @RequestParam String priorite,
            Principal principal,
            RedirectAttributes redirect) {

        try {
            IncidentResponse incident = incidentService.signaler(
                principal.getName(), bienId, description, categorie, priorite);

            redirect.addFlashAttribute("succes", "Incident signale");
            return "redirect:/incidents/" + incident.id();

        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("erreur", e.getMessage());
            return "redirect:/incidents/nouveau";
        }
    }


    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('LOCATAIRE','GESTIONNAIRE','PRESTATAIRE')")
    public String detail(@PathVariable Long id,
            Principal principal, Authentication auth, Model model) {

        boolean gestionnaire = estGestionnaire(auth);

        model.addAttribute("incident",
                incidentService.detail(id, principal.getName()));
        model.addAttribute("gestionnaire", gestionnaire);

        if (gestionnaire) {
            model.addAttribute("interventions",
                    interventionService.parIncident(id, principal.getName()));
            model.addAttribute("prestataires",
                    interventionService.prestataires(principal.getName()));
            model.addAttribute("categories", Incident.CATEGORIES.stream().sorted().toList());
            model.addAttribute("priorites", Incident.PRIORITES.stream().sorted().toList());
        }

        return "incidents/detail";
    }


    @PostMapping("/{id}/classer")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String classer(@PathVariable Long id,
            @RequestParam String categorie,
            @RequestParam String priorite,
            Principal principal,
            RedirectAttributes redirect) {

        return executer(id, redirect, () ->
            incidentService.classer(id, principal.getName(), categorie, priorite),
            "Incident classe");
    }


    @PostMapping("/{id}/affecter")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String affecter(@PathVariable Long id,
            @RequestParam Long prestataireId,
            @RequestParam(required = false) String description,
            Principal principal,
            RedirectAttributes redirect) {

        return executer(id, redirect, () ->
            interventionService.affecter(
                id, prestataireId, description, principal.getName()),
            "Prestataire affecte");
    }


    @PostMapping("/{id}/cloturer")
    @PreAuthorize("hasRole('GESTIONNAIRE')")
    public String cloturer(@PathVariable Long id,
            Principal principal, RedirectAttributes redirect) {

        return executer(id, redirect, () ->
            incidentService.cloturer(id, principal.getName()),
            "Incident cloture");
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

        return "redirect:/incidents/" + id;
    }
}