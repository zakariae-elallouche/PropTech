package ma.ensaj.proptech.controller.mvc;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.PatrimoineLectureService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class DashboardMvcController {
    private final PatrimoineLectureService lecture;

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        if (authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_AGENT".equals(a.getAuthority()))) {
            return "forward:/espace-agent/dashboard";
        }
        model.addAttribute("statistiques", lecture.statistiques());
        return "dashboard/index";
    }
}
