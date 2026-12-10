package ma.ensaj.proptech.controller.mvc;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.PatrimoineLectureService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class DashboardMvcController {
    private final PatrimoineLectureService lecture;

    @GetMapping("/")
    public String accueil() { return "redirect:/dashboard"; }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("statistiques", lecture.statistiques());
        return "dashboard/index";
    }
}
