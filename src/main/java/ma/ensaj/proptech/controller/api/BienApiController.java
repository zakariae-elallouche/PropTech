package ma.ensaj.proptech.controller.api;

import java.net.URI;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import ma.ensaj.proptech.dto.request.BienCreateRequest;
import ma.ensaj.proptech.dto.request.BienUpdateRequest;
import ma.ensaj.proptech.dto.response.BienResponse;
import ma.ensaj.proptech.service.BienService;

@RestController
@RequestMapping("/api/biens")
@RequiredArgsConstructor
public class BienApiController {

    private final BienService bienService;

    // DELETE archive uniquement : aucune suppression physique du bien.
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> archiver(@PathVariable @Min(1) Long id) {
        bienService.archiver(id);
        return ResponseEntity.noContent().build();
    }


    // Création
    @PostMapping
    public ResponseEntity<BienResponse> create(
            @Valid @RequestBody BienCreateRequest request) {

        BienResponse response = bienService.create(request);

        URI location = URI.create(
            "/api/biens/" + response.id()
        );

        return ResponseEntity
            .created(location)
            .body(response);
    }


    // Consultation par ID
    @GetMapping("/{id}")
    public ResponseEntity<BienResponse> findById(
            @PathVariable @Min(1) Long id) {

        return ResponseEntity.ok(
            bienService.findById(id)
        );
    }


    // Liste paginée
    @GetMapping
    public ResponseEntity<Page<BienResponse>> findAll(

            @RequestParam(defaultValue = "0")
            @Min(0) int page,

            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int taille) {

        PageRequest pageable = PageRequest.of(
            page,
            taille,
            Sort.by("id").ascending()
        );

        return ResponseEntity.ok(
            bienService.findAll(pageable)
        );
    }


    // Biens d'un propriétaire
    @GetMapping("/proprietaire/{id}")
    public ResponseEntity<Page<BienResponse>> findByProprietaire(

            @PathVariable @Min(1) Long id,

            @RequestParam(defaultValue = "0")
            @Min(0) int page,

            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int taille) {

        PageRequest pageable = PageRequest.of(
            page,
            taille,
            Sort.by("id").ascending()
        );

        return ResponseEntity.ok(
            bienService.findByProprietaire(id, pageable)
        );
    }


    // Modification
    @PutMapping("/{id}")
    public ResponseEntity<BienResponse> update(

            @PathVariable @Min(1) Long id,

            @Valid @RequestBody BienUpdateRequest request) {

        return ResponseEntity.ok(
            bienService.update(id, request)
        );
    }
}
