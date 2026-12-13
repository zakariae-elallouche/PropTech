package ma.ensaj.proptech.controller.mvc;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(assignableTypes = {
        AnnonceController.class,
        CreneauAgentController.class,
        VisiteController.class,
        CandidatureController.class,
        EspaceAgentController.class
})
@RequiredArgsConstructor
public class NavigationF2F3 {
    private final ObjectProvider<UtilisateurCourant> courantProvider;

    @ModelAttribute("roleEspace")
    public String role(Model model, HttpServletRequest request) {
        UtilisateurCourant courant = courantProvider.getObject();
        var utilisateur = courant.exigerParticipantVisites();
        model.addAttribute("profilEmail", utilisateur.getEmail());
        Object forwardUri = request.getAttribute(RequestDispatcher.FORWARD_REQUEST_URI);
        String uri = forwardUri instanceof String s ? s : request.getRequestURI();
        model.addAttribute("chemin", uri.substring(request.getContextPath().length()));
        return utilisateur.getRole().getNom();
    }
}
