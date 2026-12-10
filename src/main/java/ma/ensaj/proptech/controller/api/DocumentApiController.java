package ma.ensaj.proptech.controller.api;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import lombok.RequiredArgsConstructor;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ContentDisposition;
import org.springframework.http.CacheControl;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import ma.ensaj.proptech.service.DocumentService;
import ma.ensaj.proptech.service.storage.DocumentDownload;
import ma.ensaj.proptech.dto.response.DocumentResponse;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/biens/{bienId}/documents")
public class DocumentApiController {
    private final DocumentService documentService;

    // 1. Upload
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentResponse> upload(
            @PathVariable @Positive Long bienId,
            @RequestParam("file") MultipartFile file) {
        DocumentResponse response = documentService.upload(bienId, file);
        URI location = URI.create("/api/biens/" + bienId + "/documents/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    // 2. Lister les documents
    @GetMapping
    public ResponseEntity<Page<DocumentResponse>> findAll(
            @PathVariable @Positive Long bienId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        Pageable pageable = PageRequest.of(page, taille, Sort.by(Sort.Direction.DESC, "creeLe", "id"));
        return ResponseEntity.ok(documentService.findByBien(bienId, pageable));
    }

    // 3. Consulter un document
    @GetMapping("/{id}")
    public ResponseEntity<DocumentResponse> findById(
            @PathVariable @Positive Long bienId,
            @PathVariable @Positive Long id) {
        return ResponseEntity.ok(documentService.findById(bienId, id));
    }

    // 4. Télécharger un document
    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(
            @PathVariable @Positive Long bienId,
            @PathVariable @Positive Long id) {
        DocumentDownload document = documentService.download(bienId, id);
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename(document.nomOriginal(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(document.typeContenu()))
            .contentLength(document.tailleOctets())
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .header("X-Content-Type-Options", "nosniff")
            .cacheControl(CacheControl.noStore())
            .body(document.resource());
    }

    // 5. Supprimer un document
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable @Positive Long bienId,
            @PathVariable @Positive Long id) {
        documentService.delete(bienId, id);
        return ResponseEntity.noContent().build();
    }
}
