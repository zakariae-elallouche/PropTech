package ma.ensaj.proptech.controller.mvc;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.VisiteResponse;
import ma.ensaj.proptech.service.VisiteService;
import org.springframework.web.bind.annotation.*;

@ControllerAdvice(assignableTypes=CreneauAgentController.class) @RequiredArgsConstructor
public class CalendrierVisites {
    private final VisiteService visites;
    @ModelAttribute("visitesConfirmees")
    public List<VisiteResponse> semaine(@RequestParam(required=false) LocalDate semaine) {
        var lundi=(semaine==null ? LocalDate.now() : semaine).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return visites.calendrier(lundi.atStartOfDay(),lundi.plusWeeks(1).atStartOfDay());
    }
}
