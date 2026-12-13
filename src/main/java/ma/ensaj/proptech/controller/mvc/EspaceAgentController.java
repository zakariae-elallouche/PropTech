package ma.ensaj.proptech.controller.mvc;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.entity.StatutAnnonce;
import ma.ensaj.proptech.service.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller @RequiredArgsConstructor
public class EspaceAgentController {
    private final AnnonceService annonces;
    private final VisiteService visites;
    private final CandidatureService dossiers;

    @GetMapping("/espace-agent/dashboard")
    public String dashboard(Model model){
        model.addAttribute("publiees",annonces.listerMesAnnonces(StatutAnnonce.PUBLIEE,0,1).getTotalElements());
        model.addAttribute("brouillons",annonces.listerMesBrouillons(0,1).getTotalElements());
        var rendezVous = visites.consulter(0, 4);
        var derniersDossiers = dossiers.consulter(0, 4);
        model.addAttribute("totalVisites", rendezVous.getTotalElements());
        model.addAttribute("totalDossiers", derniersDossiers.getTotalElements());
        model.addAttribute("derniersDossiers", derniersDossiers.getContent());
        model.addAttribute("visitesSemaine", visites.calendrier(java.time.LocalDate.now().atStartOfDay(),
                java.time.LocalDate.now().plusDays(7).atStartOfDay()));
        return "espace/dashboard";
    }
}
