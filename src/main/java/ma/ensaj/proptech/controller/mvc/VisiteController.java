package ma.ensaj.proptech.controller.mvc;

import java.time.LocalDate;
import java.util.List;
import jakarta.validation.Valid;
import ma.ensaj.proptech.entity.StatutVisite;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.dto.response.PlageVisite;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.VisiteService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller @RequestMapping("/visites") @RequiredArgsConstructor
public class VisiteController {
    private final VisiteService visites;
    private final ma.ensaj.proptech.security.UtilisateurCourant courant;

    @GetMapping
    public String consulter(@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int taille, Model model) {
        model.addAttribute("pagination", visites.consulter(page, taille));
        model.addAttribute("agent", courant.exigerParticipantVisites().getRole().getNom().equals("AGENT"));
        model.addAttribute("maintenant", java.time.LocalDateTime.now());
        return "visites/liste";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id,Model model) {
        model.addAttribute("visite",visites.detail(id));
        return "visites/detail";
    }

    @GetMapping("/demander")
    public String choisir(@RequestParam Long annonceId,@RequestParam(required=false) LocalDate jour,Model model) {
        if(jour==null) jour=LocalDate.now();
        model.addAttribute("annonceId",annonceId); model.addAttribute("jour",jour);
        model.addAttribute("plages",visites.disponibilites(annonceId,jour));
        return "visites/demander";
    }
    @PostMapping
    public String demander(@Valid @ModelAttribute DemandeVisite demande,RedirectAttributes flash) {
        visites.demander(demande);
        flash.addFlashAttribute("succes","Votre demande est enregistrée.");
        return "redirect:/visites";
    }
    @PostMapping("/{id}/confirmer")
    public String confirmer(@PathVariable Long id,RedirectAttributes flash) {
        visites.traiter(id,StatutVisite.CONFIRMEE,null);
        flash.addFlashAttribute("succes","Visite mise à jour.");
        return "redirect:/visites";
    }
    @PostMapping("/{id}/refuser")
    public String refuser(@PathVariable Long id,RedirectAttributes flash) {
        visites.traiter(id,StatutVisite.REFUSEE,null);
        flash.addFlashAttribute("succes","Visite mise à jour.");
        return "redirect:/visites";
    }
    @PostMapping("/{id}/annuler")
    public String annuler(@PathVariable Long id,RedirectAttributes flash) {
        visites.traiter(id,StatutVisite.ANNULEE,null);
        flash.addFlashAttribute("succes","Visite mise à jour.");
        return "redirect:/visites";
    }
    @PostMapping("/{id}/resultat")
    public String resultat(@PathVariable Long id, @RequestParam String resultat,RedirectAttributes flash) {
        visites.traiter(id,StatutVisite.REALISEE,resultat);
        flash.addFlashAttribute("succes","Visite mise à jour.");
        return "redirect:/visites";
    }
}
