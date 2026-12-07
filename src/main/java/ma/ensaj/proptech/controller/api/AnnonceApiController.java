package ma.ensaj.proptech.controller.api;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.service.AnnonceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController @RequestMapping("/api/annonces") @RequiredArgsConstructor
public class AnnonceApiController {
    private final AnnonceService annonces;

    @GetMapping
    public PageResponse<AnnonceResponse> lister(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int taille) {
        return PageResponse.from(annonces.listerMesBrouillons(page, taille));
    }

    @GetMapping("/{id}")
    public AnnonceResponse consulter(@PathVariable Long id) {
        return annonces.consulterMonBrouillon(id);
    }

    @PostMapping
    public ResponseEntity<AnnonceResponse> creer(@Valid @RequestBody AnnonceFormulaire formulaire) {
        var annonce = annonces.creerBrouillon(formulaire);
        return ResponseEntity.created(URI.create("/api/annonces/" + annonce.id())).body(annonce);
    }

    @PutMapping("/{id}")
    public AnnonceResponse modifier(@PathVariable Long id, @Valid @RequestBody AnnonceFormulaire formulaire) {
        return annonces.modifierBrouillon(id, formulaire);
    }
}
