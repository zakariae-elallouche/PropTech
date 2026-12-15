package ma.ensaj.proptech.controller.api;

import java.security.Principal;
import java.util.List;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.InterventionAvancerRequest;
import ma.ensaj.proptech.dto.request.InterventionCorrectionRequest;
import ma.ensaj.proptech.dto.response.CorrectionResponse;
import ma.ensaj.proptech.dto.response.InterventionResponse;
import ma.ensaj.proptech.dto.response.RapportTechniqueResponse;
import ma.ensaj.proptech.service.InterventionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/interventions")
@RequiredArgsConstructor
public class InterventionApiController {

    private final InterventionService interventionService;

    @GetMapping
    public ResponseEntity<List<InterventionResponse>> lister(
            Principal principal, Authentication authentication) {

        boolean gestionnaire = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_GESTIONNAIRE".equals(authority.getAuthority()));
        List<InterventionResponse> interventions = gestionnaire
                ? interventionService.toutes(principal.getName())
                : interventionService.mesInterventions(principal.getName());
        return ResponseEntity.ok(interventions);
    }

    @GetMapping("/{id}")
    public ResponseEntity<InterventionResponse> detail(
            @PathVariable @Min(1) Long id, Principal principal) {

        return ResponseEntity.ok(interventionService.detail(id, principal.getName()));
    }

    @GetMapping("/{id}/rapports")
    public ResponseEntity<List<RapportTechniqueResponse>> historiqueRapports(
            @PathVariable @Min(1) Long id, Principal principal) {

        return ResponseEntity.ok(
                interventionService.historiqueRapports(id, principal.getName()));
    }

    @GetMapping("/{id}/corrections")
    public ResponseEntity<List<CorrectionResponse>> corrections(
            @PathVariable @Min(1) Long id, Principal principal) {

        return ResponseEntity.ok(interventionService.corrections(id, principal.getName()));
    }

    @PostMapping("/{id}/avancer")
    public ResponseEntity<InterventionResponse> avancer(
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody(required = false) InterventionAvancerRequest request,
            Principal principal) {

        InterventionAvancerRequest donnees = request == null
                ? new InterventionAvancerRequest(null, null, null, null, null, null)
                : request;
        return ResponseEntity.ok(interventionService.avancer(
                id, principal.getName(), donnees.dateDebut(), donnees.dateFin(),
                donnees.rapport(), donnees.cout(), donnees.checklist(),
                donnees.referencesPieces(), null));
    }

    @PostMapping("/{id}/cloturer")
    public ResponseEntity<InterventionResponse> cloturer(
            @PathVariable @Min(1) Long id, Principal principal) {

        return ResponseEntity.ok(interventionService.cloturer(id, principal.getName()));
    }

    @PostMapping("/{id}/corriger")
    public ResponseEntity<InterventionResponse> corriger(
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody InterventionCorrectionRequest request,
            Principal principal) {

        return ResponseEntity.ok(interventionService.corriger(
                id, principal.getName(), request.motif(), request.dateDebut(),
                request.dateFin(), request.rapport(), request.cout(),
                request.checklist(), request.referencesPieces(), null));
    }

    @PostMapping("/{id}/relancer-rapport")
    public ResponseEntity<Void> relancerRapport(
            @PathVariable @Min(1) Long id, Principal principal) {

        interventionService.relancerSynchronisationRapport(id, principal.getName());
        return ResponseEntity.noContent().build();
    }
}
