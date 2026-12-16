package ma.ensaj.proptech.controller.mvc;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.ProfilService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(basePackages = "ma.ensaj.proptech.controller.mvc")
@RequiredArgsConstructor
public class MvcModelAdvice {
    private final ObjectProvider<ProfilService> profilProvider;

    @ModelAttribute
    public void utilisateur(Authentication authentication, Model model, HttpServletRequest request) {
        String chemin = request.getRequestURI().substring(request.getContextPath().length());
        model.addAttribute("navigationCourante", chemin.startsWith("/patrimoine/") ? "patrimoine" : "dashboard");
        ProfilService profil = profilProvider.getIfAvailable();
        if (profil != null && authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            var u = profil.courant();
            model.addAttribute("utilisateur", u);
            model.addAttribute("gestionnaire", "GESTIONNAIRE".equals(u.role()));
            model.addAttribute("accesPatrimoine", java.util.List.of("GESTIONNAIRE", "PROPRIETAIRE", "AGENT").contains(u.role()));
        } else {
            model.addAttribute("gestionnaire", false);
            model.addAttribute("accesPatrimoine", false);
        }
    }
}
