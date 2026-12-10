package ma.ensaj.proptech.controller.mvc;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.exception.ReferenceBienAlreadyExistsException;
import ma.ensaj.proptech.service.*;
import ma.ensaj.proptech.service.PatrimoineLectureService.Statut;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@RequestMapping("/patrimoine/biens")
public class BienMvcController {
    private final BienService biens;
    private final PatrimoineLectureService lecture;
    private final BienAccessService acces;
    private final ProfilService profil;
    private final EquipementService equipements;
    private final DisponibiliteService disponibilites;
    private final DocumentService documents;
    private final AffectationAgentBienService affectations;

    @GetMapping
    public String liste(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "ACTIFS") Statut statut, Model model) {
        model.addAttribute("biens", lecture.lister(statut, PageRequest.of(page, 20, Sort.by("id"))));
        model.addAttribute("statut", statut);
        return "patrimoine/biens/liste";
    }

    @GetMapping("/nouveau")
    public String nouveau(Model model) {
        acces.verifierGestionnaire();
        model.addAttribute("form", new BienCreateRequest("", "", "", "", null, null));
        return creation(model);
    }

    private String creation(Model model) {
        model.addAttribute("proprietaires", lecture.eligibles("PROPRIETAIRE"));
        return "patrimoine/biens/creation";
    }

    @PostMapping
    public String creer(@Valid @ModelAttribute("form") BienCreateRequest form, BindingResult errors,
            Model model, HttpServletResponse response, RedirectAttributes flash) {
        acces.verifierGestionnaire();
        if (!errors.hasErrors()) {
            try {
                var bien = biens.create(form);
                flash.addFlashAttribute("succes", "Le bien a été créé.");
                return "redirect:/patrimoine/biens/" + bien.id();
            } catch (ReferenceBienAlreadyExistsException ex) {
                errors.rejectValue("reference", "duplicate", "Cette référence est déjà utilisée");
                response.setStatus(409);
                return creation(model);
            }
        }
        response.setStatus(400);
        return creation(model);
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable @Min(1) Long id, Model model) {
        model.addAttribute("bien", biens.findById(id));
        model.addAttribute("proprietaireEmail", lecture.proprietaire(id));
        var page = PageRequest.of(0, 5, Sort.by("id"));
        model.addAttribute("equipements", equipements.findByBien(id, page));
        model.addAttribute("disponibilites", disponibilites.findByBien(id, page));
        model.addAttribute("documents", documents.findByBien(id, page));
        if ("GESTIONNAIRE".equals(profil.courant().role())) {
            model.addAttribute("affectations", affectations.findHistoriqueByBien(id, page));
        }
        return "patrimoine/biens/detail";
    }

    @GetMapping("/{id}/modifier")
    public String modifier(@PathVariable @Min(1) Long id, Model model) {
        var bien = lecture.modifiable(id);
        model.addAttribute("bien", bien);
        model.addAttribute("form", new BienUpdateRequest(bien.adresse(), bien.ville(), bien.type(), bien.surface()));
        return "patrimoine/biens/modification";
    }

    @PostMapping("/{id}/modifier")
    public String modifier(@PathVariable @Min(1) Long id, @Valid @ModelAttribute("form") BienUpdateRequest form,
            BindingResult errors, Model model, HttpServletResponse response, RedirectAttributes flash) {
        model.addAttribute("bien", lecture.modifiable(id));
        if (errors.hasErrors()) {
            response.setStatus(400);
            return "patrimoine/biens/modification";
        }
        biens.update(id, form);
        flash.addFlashAttribute("succes", "Les informations du bien ont été mises à jour.");
        return "redirect:/patrimoine/biens/" + id;
    }

    @PostMapping("/{id}/archiver")
    public String archiver(@PathVariable @Min(1) Long id,
            @RequestParam @jakarta.validation.constraints.AssertTrue Boolean confirmation, RedirectAttributes flash) {
        biens.archiver(id);
        flash.addFlashAttribute("succes", "Le bien est archivé. Son historique est conservé.");
        return "redirect:/patrimoine/biens/" + id;
    }
}
