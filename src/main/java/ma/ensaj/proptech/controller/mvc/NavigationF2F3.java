package ma.ensaj.proptech.controller.mvc;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.springframework.web.bind.annotation.*;

@ControllerAdvice(assignableTypes={AnnonceController.class,CreneauAgentController.class,VisiteController.class,
        CandidatureController.class,EspaceAgentController.class}) @RequiredArgsConstructor
public class NavigationF2F3 {
    private final UtilisateurCourant courant;
    @ModelAttribute("roleEspace") public String role(org.springframework.ui.Model model, jakarta.servlet.http.HttpServletRequest request) {
        var utilisateur = courant.exigerParticipantVisites();
        model.addAttribute("profilEmail", utilisateur.getEmail());
        model.addAttribute("chemin", request.getRequestURI().substring(request.getContextPath().length()));
        return utilisateur.getRole().getNom();
    }
}
