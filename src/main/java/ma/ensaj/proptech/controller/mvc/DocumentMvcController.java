package ma.ensaj.proptech.controller.mvc;

import java.nio.charset.StandardCharsets;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.*;
import ma.ensaj.proptech.config.FileStorageProperties;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@RequestMapping("/patrimoine/biens/{id}/documents")
public class DocumentMvcController {
    private final DocumentService service;
    private final BienService biens;
    private final FileStorageProperties stockage;

    @GetMapping
    public String liste(@PathVariable @Min(1) Long id, @RequestParam(defaultValue = "0") @Min(0) int page, Model model) {
        model.addAttribute("bien", biens.findById(id));
        model.addAttribute("documents", service.findByBien(id, PageRequest.of(page, 20, Sort.by(Sort.Direction.DESC, "creeLe", "id"))));
        model.addAttribute("maxFileSize", stockage.getMaxFileSize());
        model.addAttribute("allowedTypes", String.join(",", stockage.getAllowedContentTypes()));
        return "patrimoine/documents/liste";
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String upload(@PathVariable @Min(1) Long id, @RequestParam("file") MultipartFile file, RedirectAttributes flash) {
        service.upload(id, file);
        flash.addFlashAttribute("succes", "Le document a été ajouté.");
        return "redirect:/patrimoine/biens/" + id + "/documents";
    }

    @GetMapping("/{documentId}/telecharger")
    public ResponseEntity<Resource> telecharger(@PathVariable @Min(1) Long id, @PathVariable @Min(1) Long documentId) {
        var fichier = service.download(id, documentId);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(fichier.typeContenu()))
            .contentLength(fichier.tailleOctets())
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename(fichier.nomOriginal(), StandardCharsets.UTF_8).build().toString())
            .header("X-Content-Type-Options", "nosniff")
            .cacheControl(CacheControl.noStore()).body(fichier.resource());
    }

    @PostMapping("/{documentId}/supprimer")
    public String supprimer(@PathVariable @Min(1) Long id, @PathVariable @Min(1) Long documentId, RedirectAttributes flash) {
        service.delete(id, documentId);
        flash.addFlashAttribute("succes", "Le document a été supprimé.");
        return "redirect:/patrimoine/biens/" + id + "/documents";
    }
}
