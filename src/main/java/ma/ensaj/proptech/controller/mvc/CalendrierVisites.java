package ma.ensaj.proptech.controller.mvc;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.VisiteResponse;
import ma.ensaj.proptech.service.VisiteService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;

@ControllerAdvice(assignableTypes = CreneauAgentController.class)
@RequiredArgsConstructor
public class CalendrierVisites {
    private final ObjectProvider<VisiteService> visitesProvider;

    @ModelAttribute("visitesConfirmees")
    public List<VisiteResponse> semaine(@RequestParam(required = false) LocalDate semaine) {
        VisiteService visites = visitesProvider.getIfAvailable();
        if (visites == null) {
            return List.of();
        }
        var lundi = (semaine == null ? LocalDate.now() : semaine)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return visites.calendrier(lundi.atStartOfDay(), lundi.plusWeeks(1).atStartOfDay());
    }
}
