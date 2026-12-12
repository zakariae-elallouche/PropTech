package ma.ensaj.proptech.controller.mvc;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AccueilSignatureController {
    @GetMapping("/")
    public String accueil() { return "accueil-signature"; }

    @GetMapping("/login")
    public String login() { return "auth/login"; }
}
