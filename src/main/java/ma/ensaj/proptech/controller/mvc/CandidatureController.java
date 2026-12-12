package ma.ensaj.proptech.controller.mvc;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.entity.StatutCandidature;
import ma.ensaj.proptech.service.*;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller @RequestMapping("/candidatures") @RequiredArgsConstructor
public class CandidatureController {
    private final CandidatureService dossiers;
    private final PieceCandidatureService pieces;
    @GetMapping
    public String liste(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int taille,Model model){
        var pagination = dossiers.consulter(page,taille);
        model.addAttribute("pagination", pagination);
        model.addAttribute("colonnes", pagination.getContent().stream()
                .collect(java.util.stream.Collectors.groupingBy(ma.ensaj.proptech.dto.response.DossierResponse::statut)));
        model.addAttribute("etats",StatutCandidature.values()); return "candidatures/pipeline";
    }
    @GetMapping("/{id}") public String detail(@PathVariable Long id,Model model){
        model.addAttribute("dossier",dossiers.detail(id)); model.addAttribute("pieces",pieces.liste(id)); return "candidatures/detail";
    }
    @PostMapping public String deposer(@Valid @ModelAttribute DepotCandidature f,RedirectAttributes flash){
        var c=dossiers.deposer(f); flash.addFlashAttribute("succes","Votre dossier a été déposé.");return "redirect:/candidatures/"+c.id();
    }
    @PostMapping("/{id}/decision") public String decider(@PathVariable Long id,@Valid @ModelAttribute DecisionCandidature f,RedirectAttributes flash){
        dossiers.decider(id,f);flash.addFlashAttribute("succes","Décision enregistrée.");return "redirect:/candidatures/"+id;
    }
    @PostMapping("/{id}/pieces") public String joindre(@PathVariable Long id,@RequestParam MultipartFile fichier,RedirectAttributes flash){
        pieces.ajouter(id,fichier);flash.addFlashAttribute("succes","Justificatif ajouté.");return "redirect:/candidatures/"+id;
    }
    @GetMapping("/{id}/pieces/{piece}") public ResponseEntity<byte[]> telecharger(@PathVariable Long id,@PathVariable Long piece){
        return pieces.telecharger(id,piece);
    }
}
