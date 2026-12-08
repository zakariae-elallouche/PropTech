package ma.ensaj.proptech.controller.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import ma.ensaj.proptech.dto.request.AffectationAgentBienRequest;
import ma.ensaj.proptech.dto.response.AffectationAgentBienResponse;
import ma.ensaj.proptech.service.AffectationAgentBienService;

@RestController
@RequestMapping("/api/affectations")
@RequiredArgsConstructor
public class AffectationAgentBienApiController {

    private final AffectationAgentBienService
        affectationAgentBienService;


    // 1. Créer ou réactiver une affectation
    @PostMapping
    public ResponseEntity<AffectationAgentBienResponse> affecter(
            @Valid @RequestBody
            AffectationAgentBienRequest request) {

        return ResponseEntity.ok(
            affectationAgentBienService.affecter(request)
        );
    }


    // 2. Désactiver une affectation
    @DeleteMapping("/{bienId}/{agentId}")
    public ResponseEntity<Void> desaffecter(

            @PathVariable @Min(1) Long bienId,

            @PathVariable @Min(1) Long agentId) {

        affectationAgentBienService.desaffecter(
            bienId,
            agentId
        );

        return ResponseEntity.noContent().build();
    }


    // 3. Lister les affectations actives d'un bien
    @GetMapping("/bien/{bienId}")
    public ResponseEntity<Page<AffectationAgentBienResponse>>
            findByBien(

            @PathVariable @Min(1) Long bienId,

            @RequestParam(defaultValue = "0")
            @Min(0) int page,

            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int taille) {

        return ResponseEntity.ok(
            affectationAgentBienService.findByBien(
                bienId,
                createPageRequest(page, taille)
            )
        );
    }


    // 4. Lister les affectations actives d'un agent
    @GetMapping("/agent/{agentId}")
    public ResponseEntity<Page<AffectationAgentBienResponse>>
            findByAgent(

            @PathVariable @Min(1) Long agentId,

            @RequestParam(defaultValue = "0")
            @Min(0) int page,

            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int taille) {

        return ResponseEntity.ok(
            affectationAgentBienService.findByAgent(
                agentId,
                createPageRequest(page, taille)
            )
        );
    }


    // 5. Consulter l'historique des affectations
    @GetMapping("/bien/{bienId}/historique")
    public ResponseEntity<Page<AffectationAgentBienResponse>>
            findHistoriqueByBien(

            @PathVariable @Min(1) Long bienId,

            @RequestParam(defaultValue = "0")
            @Min(0) int page,

            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int taille) {

        return ResponseEntity.ok(
            affectationAgentBienService.findHistoriqueByBien(
                bienId,
                createPageRequest(page, taille)
            )
        );
    }


    // Construction de la pagination
    private PageRequest createPageRequest(
            int page,
            int taille) {

        return PageRequest.of(
            page,
            taille,
            Sort.by("id").ascending()
        );
    }
}