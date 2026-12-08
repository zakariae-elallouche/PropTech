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

import ma.ensaj.proptech.service.EquipementService;

import ma.ensaj.proptech.dto.request.EquipementCreateRequest;
import ma.ensaj.proptech.dto.request.EquipementUpdateRequest;
import ma.ensaj.proptech.dto.response.EquipementResponse;

@RestController
@RequestMapping("/api/biens/{bienId}/equipements")
@RequiredArgsConstructor
public class EquipementApiController {

    private final EquipementService equipementService;


    // 1. Ajouter un équipement
    @PostMapping
    public ResponseEntity<EquipementResponse> create(

            @PathVariable @Min(1) Long bienId,

            @Valid @RequestBody
            EquipementCreateRequest request) {

        EquipementResponse response =
            equipementService.create(bienId, request);

        URI location = URI.create(
            "/api/biens/" + bienId
            + "/equipements/" + response.id()
        );

        return ResponseEntity
            .created(location)
            .body(response);
    }


    // 2. Consulter un équipement
    @GetMapping("/{id}")
    public ResponseEntity<EquipementResponse> findById(

            @PathVariable @Min(1) Long bienId,

            @PathVariable @Min(1) Long id) {

        return ResponseEntity.ok(
            equipementService.findById(bienId, id)
        );
    }


    // 3. Lister les équipements d'un bien
    @GetMapping
    public ResponseEntity<Page<EquipementResponse>> findByBien(

            @PathVariable @Min(1) Long bienId,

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
            equipementService.findByBien(
                bienId,
                pageable
            )
        );
    }


    // 4. Modifier un équipement
    @PutMapping("/{id}")
    public ResponseEntity<EquipementResponse> update(

            @PathVariable @Min(1) Long bienId,

            @PathVariable @Min(1) Long id,

            @Valid @RequestBody
            EquipementUpdateRequest request) {

        return ResponseEntity.ok(
            equipementService.update(
                bienId,
                id,
                request
            )
        );
    }


    // 5. Supprimer un équipement
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(

            @PathVariable @Min(1) Long bienId,

            @PathVariable @Min(1) Long id) {

        equipementService.delete(bienId, id);

        return ResponseEntity.noContent().build();
    }
}