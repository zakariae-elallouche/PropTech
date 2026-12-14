package ma.ensaj.proptech.controller.api;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ma.ensaj.proptech.dto.response.DocumentResponse;
import ma.ensaj.proptech.service.DocumentService;
import ma.ensaj.proptech.service.storage.DocumentDownload;
import ma.ensaj.proptech.exception.*;
import jakarta.validation.ConstraintViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import java.util.Set;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class DocumentApiControllerTest {
    @Mock private DocumentService service;
    private MockMvc mockMvc;
    private DocumentResponse response;
    private static final String BASE_URL = "/api/biens/10/documents";

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new DocumentApiController(service))
            .setControllerAdvice(new BienApiExceptionHandler(), new MultipartExceptionHandler()).build();
        response = new DocumentResponse(5L, 10L, 1L, "a@example.com", "plan.pdf",
            "application/pdf", 12L, LocalDateTime.of(2026, 12, 10, 12, 0), BASE_URL + "/5/download");
    }

    @Test
    void shouldUploadAndReturnLocationWithoutStorageKey() throws Exception {
        var file = new MockMultipartFile("file", "plan.pdf", "application/pdf", new byte[]{1});
        when(service.upload(10L, file)).thenReturn(response);
        mockMvc.perform(multipart(BASE_URL).file(file))
            .andExpect(status().isCreated())
            .andExpect(header().string(HttpHeaders.LOCATION, BASE_URL + "/5"))
            .andExpect(jsonPath("$.id").value(5))
            .andExpect(jsonPath("$.bienId").value(10))
            .andExpect(jsonPath("$.downloadUrl").value(BASE_URL + "/5/download"))
            .andExpect(jsonPath("$.cleStockage").doesNotExist());
        verify(service).upload(10L, file);
    }

    @Test
    void shouldRejectMissingFile() throws Exception {
        mockMvc.perform(multipart(BASE_URL))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Fichier manquant"))
            .andExpect(jsonPath("$.detail").value("Le fichier à envoyer est obligatoire"));
        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectNonMultipartUpload() throws Exception {
        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnsupportedMediaType());
        verifyNoInteractions(service);
    }

    @Test
    void shouldListWithDefaultPaginationAndStableDescendingSort() throws Exception {
        var pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "creeLe", "id"));
        when(service.findByBien(10L, pageable)).thenReturn(new PageImpl<>(List.of(response), pageable, 1));
        mockMvc.perform(get(BASE_URL))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(5))
            .andExpect(jsonPath("$.totalElements").value(1));
        verify(service).findByBien(10L, pageable);
    }

    @Test
    void shouldForwardCustomPagination() throws Exception {
        var pageable = PageRequest.of(2, 5, Sort.by(Sort.Direction.DESC, "creeLe", "id"));
        when(service.findByBien(10L, pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));
        mockMvc.perform(get(BASE_URL).param("page", "2").param("taille", "5"))
            .andExpect(status().isOk());
        verify(service).findByBien(10L, pageable);
    }

    @Test
    void shouldFindDocument() throws Exception {
        when(service.findById(10L, 5L)).thenReturn(response);
        mockMvc.perform(get(BASE_URL + "/5"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nomOriginal").value("plan.pdf"))
            .andExpect(jsonPath("$.tailleOctets").value(12));
        verify(service).findById(10L, 5L);
    }

    @Test
    void shouldDownloadAttachmentWithUtf8FilenameAndSecurityHeaders() throws Exception {
        byte[] bytes = "%PDF-example".getBytes(StandardCharsets.US_ASCII);
        String filename = "plan été.pdf";
        when(service.download(10L, 5L)).thenReturn(new DocumentDownload(
            new ByteArrayResource(bytes), filename, "application/pdf", bytes.length));
        mockMvc.perform(get(BASE_URL + "/5/download"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_PDF))
            .andExpect(content().bytes(bytes))
            .andExpect(header().longValue(HttpHeaders.CONTENT_LENGTH, bytes.length))
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString()))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
        verify(service).download(10L, 5L);
    }

    @Test
    void shouldDeleteAndReturnNoContent() throws Exception {
        mockMvc.perform(delete(BASE_URL + "/5"))
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));
        verify(service).delete(10L, 5L);
    }

    @Test
    void shouldRejectMalformedId() throws Exception {
        mockMvc.perform(get(BASE_URL + "/invalid")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn400ForInvalidFile() throws Exception {
        var file = new MockMultipartFile("file", new byte[]{1});
        when(service.upload(10L, file)).thenThrow(new InvalidFileException("Format interdit"));
        mockMvc.perform(multipart(BASE_URL).file(file))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.title").value("Fichier invalide"))
            .andExpect(jsonPath("$.detail").value("Format interdit"));
    }

    @Test
    void shouldHideStorageErrorDetails() throws Exception {
        when(service.download(10L, 5L)).thenThrow(new FileStorageException("Private storage path"));
        mockMvc.perform(get(BASE_URL + "/5/download"))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Erreur de stockage"))
            .andExpect(jsonPath("$.detail").value("Une erreur est survenue lors du traitement du fichier"));
    }

    @Test
    void shouldReturn403ForAccessDenied() throws Exception {
        when(service.findById(10L, 5L)).thenThrow(new AccessDeniedException("Private detail"));
        mockMvc.perform(get(BASE_URL + "/5"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.title").value("Accès interdit"))
            .andExpect(jsonPath("$.detail").value("Vous ne disposez pas des autorisations nécessaires"));
    }

    @Test
    void shouldReturn403ForUnauthorizedDownload() throws Exception {
        when(service.download(10L, 5L)).thenThrow(new AccessDeniedException("Interdit"));
        mockMvc.perform(get(BASE_URL + "/5/download"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.title").value("Accès interdit"));
    }

    @Test
    void shouldReturn400ForConstraintViolation() throws Exception {
        when(service.findById(10L, 5L)).thenThrow(new ConstraintViolationException(Set.of()));
        mockMvc.perform(get(BASE_URL + "/5"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.title").value("Erreur de validation"))
            .andExpect(jsonPath("$.detail").value("Un ou plusieurs paramètres sont invalides"));
    }

    @Test
    void shouldReturn413ForOversizedUpload() throws Exception {
        var file = new MockMultipartFile("file", new byte[]{1});
        when(service.upload(10L, file)).thenThrow(new MaxUploadSizeExceededException(10));
        mockMvc.perform(multipart(BASE_URL).file(file))
            .andExpect(status().isPayloadTooLarge())
            .andExpect(jsonPath("$.title").value("Fichier trop volumineux"))
            .andExpect(jsonPath("$.detail").value("Le fichier dépasse la taille maximale autorisée"));
    }

    @Test
    void shouldUseExistingNotFoundHandlerForDocuments() throws Exception {
        when(service.findById(10L, 5L)).thenThrow(new ResourceNotFoundException("Document introuvable"));
        mockMvc.perform(get(BASE_URL + "/5"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Document introuvable"));
    }

    @Test
    void shouldUseExistingConflictHandlerForDocuments() throws Exception {
        doThrow(new OperationMetierException("Bien archivé")).when(service).delete(10L, 5L);
        mockMvc.perform(delete(BASE_URL + "/5"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value("Bien archivé"));
    }
}
