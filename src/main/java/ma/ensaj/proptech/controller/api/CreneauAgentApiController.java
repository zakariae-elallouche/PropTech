package ma.ensaj.proptech.controller.api;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.CreneauAgentFormulaire;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.service.CreneauAgentService;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/creneaux-agents") @RequiredArgsConstructor
public class CreneauAgentApiController {
    private final CreneauAgentService creneaux;

    @GetMapping
    public PageResponse<CreneauAgentResponse> consulter(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille) {
        return PageResponse.from(creneaux.consulter(page, taille));
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public CreneauAgentResponse creer(@Valid @RequestBody CreneauAgentFormulaire formulaire) {
        return creneaux.creer(formulaire);
    }
}
