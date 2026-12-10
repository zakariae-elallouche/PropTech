package ma.ensaj.proptech.controller.mvc;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.service.*;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@RequestMapping("/patrimoine/biens/{id}/affectations")
public class AffectationMvcController {
    private final AffectationAgentBienService service;
    private final BienService biens;
    private final BienAccessService acces;
    private final PatrimoineLectureService lecture;

    @GetMapping
    public String liste(@PathVariable @Min(1) Long id,
            @RequestParam(defaultValue = "0") @Min(0) int page, Model model) {
        acces.verifierGestionnaire();
        model.addAttribute("bien", biens.findById(id));
        model.addAttribute("affectations", service.findHistoriqueByBien(id, PageRequest.of(page, 20, Sort.by("id"))));
        model.addAttribute("form", new AffectationForm(null));
        model.addAttribute("agents", lecture.eligibles("AGENT"));
        return "patrimoine/affectations/liste";
    }

    @PostMapping
    public String affecter(@PathVariable @Min(1) Long id, @Valid @ModelAttribute("form") AffectationForm form,
            BindingResult errors, Model model, HttpServletResponse response, RedirectAttributes flash) {
        lecture.modifiable(id);
        if (errors.hasErrors()) {
            model.addAttribute("bien", biens.findById(id));
            model.addAttribute("affectations", service.findHistoriqueByBien(id, PageRequest.of(0, 20, Sort.by("id"))));
            model.addAttribute("agents", lecture.eligibles("AGENT"));
            response.setStatus(400);
            return "patrimoine/affectations/liste";
        }
        service.affecter(new AffectationAgentBienRequest(id, form.agentId()));
        flash.addFlashAttribute("succes", "L'agent est affecté au bien.");
        return "redirect:/patrimoine/biens/" + id + "/affectations";
    }

    @PostMapping("/{agentId}/retirer")
    public String retirer(@PathVariable @Min(1) Long id, @PathVariable @Min(1) Long agentId, RedirectAttributes flash) {
        service.desaffecter(id, agentId);
        flash.addFlashAttribute("succes", "L'affectation est désactivée. Son historique est conservé.");
        return "redirect:/patrimoine/biens/" + id + "/affectations";
    }
}
