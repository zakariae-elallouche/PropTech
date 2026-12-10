package ma.ensaj.proptech.controller.mvc;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.RegisterRequest;
import ma.ensaj.proptech.exception.EmailAlreadyExistsException;
import ma.ensaj.proptech.service.UtilisateurService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import jakarta.servlet.http.HttpServletResponse;

@Controller
@RequiredArgsConstructor
public class AuthMvcController {
    private final UtilisateurService utilisateurs;

    @GetMapping("/login")
    public String login() { return "auth/login"; }

    @GetMapping("/register")
    public String register(Model model) {
        model.addAttribute("form", new RegisterRequest("", ""));
        return "auth/register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterRequest form, BindingResult errors,
            HttpServletResponse response, RedirectAttributes flash) {
        if (!errors.hasErrors()) {
            try {
                utilisateurs.register(form);
                flash.addFlashAttribute("succes", "Compte créé. Vous pouvez maintenant vous connecter.");
                return "redirect:/login";
            } catch (EmailAlreadyExistsException ex) {
                errors.rejectValue("email", "duplicate", "Cette adresse email est déjà utilisée");
            } catch (IllegalArgumentException ex) {
                errors.rejectValue("password", "password", "Mot de passe trop long : maximum 72 octets UTF-8");
            }
        }
        response.setStatus(400);
        return "auth/register";
    }

    @GetMapping("/access-denied")
    public String interdit(HttpServletResponse response, Model model) {
        response.setStatus(403);
        model.addAttribute("code", 403);
        model.addAttribute("message", "Vous ne disposez pas des autorisations nécessaires.");
        return "error/status";
    }
}
