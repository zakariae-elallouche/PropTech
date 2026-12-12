package ma.ensaj.proptech.controller.api;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ma.ensaj.proptech.controller.api.BienApiController;
import ma.ensaj.proptech.dto.response.BienResponse;
import ma.ensaj.proptech.exception.*;
import ma.ensaj.proptech.service.BienService;

import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import static org.springframework.test.web.servlet.request
    .MockMvcRequestBuilders.*;

import static org.springframework.test.web.servlet.result
    .MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class BienApiControllerTest {

    @Mock
    private BienService bienService;

    private MockMvc mockMvc;

    private BienResponse response;

    @BeforeEach
    void setUp() {

        mockMvc = MockMvcBuilders
            .standaloneSetup(
                new BienApiController(bienService)
            )
            .setControllerAdvice(
                new BienApiExceptionHandler()
            )
            .build();

        response = new BienResponse(
            1L,
            "BIEN-001",
            "Avenue Mohammed VI",
            "El Jadida",
            "APPARTEMENT",
            new BigDecimal("95.50"),
            3L,
            true
        );
    }

    // POST : Création valide
    @Test
    void shouldReturn204ForArchiveAndRepeatedArchive() throws Exception {
        mockMvc.perform(delete("/api/biens/1")).andExpect(status().isNoContent())
            .andExpect(content().string(""));
        mockMvc.perform(delete("/api/biens/1")).andExpect(status().isNoContent());
        verify(bienService, times(2)).archiver(1L);
    }

    @Test
    void shouldReturn404ForUnknownArchive() throws Exception {
        doThrow(new ResourceNotFoundException("Bien introuvable")).when(bienService).archiver(99L);
        mockMvc.perform(delete("/api/biens/99")).andExpect(status().isNotFound());
    }

    @Test
    void shouldReturn403ForForbiddenArchive() throws Exception {
        doThrow(new org.springframework.security.access.AccessDeniedException("Private data"))
            .when(bienService).archiver(1L);
        mockMvc.perform(delete("/api/biens/1")).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.detail").value("Vous ne disposez pas des autorisations nécessaires"));
    }

    @Test
    void shouldReturn409WithStructuredBlockingReasons() throws Exception {
        var motifs = java.util.List.of(
            ma.ensaj.proptech.service.archivage.MotifArchivage.bloquant(
                ma.ensaj.proptech.service.archivage.DependanceArchivage.CONTRATS),
            ma.ensaj.proptech.service.archivage.MotifArchivage.bloquant(
                ma.ensaj.proptech.service.archivage.DependanceArchivage.ANNONCES));
        doThrow(new ArchivageBienException(motifs)).when(bienService).archiver(1L);
        mockMvc.perform(delete("/api/biens/1")).andExpect(status().isConflict())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.motifs.length()").value(2))
            .andExpect(jsonPath("$.motifs[0].dependance").value("CONTRATS"))
            .andExpect(jsonPath("$.motifs[0].code").value("DEPENDANCE_BLOQUANTE"))
            .andExpect(jsonPath("$.motifs[1].dependance").value("ANNONCES"));
    }

    @Test
    void shouldReturn503WhenMandatoryCheckUnavailable() throws Exception {
        var motif = ma.ensaj.proptech.service.archivage.MotifArchivage.indisponible(
            ma.ensaj.proptech.service.archivage.DependanceArchivage.INTERVENTIONS);
        doThrow(new ArchivageBienException(java.util.List.of(motif))).when(bienService).archiver(1L);
        mockMvc.perform(delete("/api/biens/1")).andExpect(status().isServiceUnavailable())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(503))
            .andExpect(jsonPath("$.motifs[0].code").value("CONTROLE_INDISPONIBLE"));
    }

    @Test
    void shouldRejectInvalidArchiveId() throws Exception {
        mockMvc.perform(delete("/api/biens/0")).andExpect(status().isBadRequest());
        verifyNoInteractions(bienService);
    }

    @Test
    void shouldReturn201WhenCreatingBien() throws Exception {

        when(bienService.create(any()))
            .thenReturn(response);

        mockMvc.perform(
            post("/api/biens")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "reference": "BIEN-001",
                        "adresse": "Avenue Mohammed VI",
                        "ville": "El Jadida",
                        "type": "APPARTEMENT",
                        "surface": 95.50,
                        "proprietaireId": 3
                    }
                    """)
        )
        .andExpect(status().isCreated())
        .andExpect(header().string(
            "Location", "/api/biens/1"
        ))
        .andExpect(jsonPath("$.id").value(1))
        .andExpect(jsonPath("$.reference").value("BIEN-001"));
    }

    // GET : Consultation valide
    @Test
    void shouldReturn200WhenBienExists() throws Exception {

        when(bienService.findById(1L))
            .thenReturn(response);

        mockMvc.perform(get("/api/biens/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(1))
            .andExpect(jsonPath("$.actif").value(true));
    }

    // GET : Bien inexistant
    @Test
    void shouldReturn404WhenBienNotFound() throws Exception {

        when(bienService.findById(99L))
            .thenThrow(
                new ResourceNotFoundException(
                    "Bien introuvable"
                )
            );

        mockMvc.perform(get("/api/biens/99"))
            .andExpect(status().isNotFound());
    }

    // POST : DTO invalide
    @Test
    void shouldReturn400WhenRequestIsInvalid() throws Exception {

        mockMvc.perform(
            post("/api/biens")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "reference": "",
                        "adresse": "",
                        "ville": "El Jadida",
                        "type": "APPARTEMENT",
                        "surface": -10,
                        "proprietaireId": 3
                    }
                    """)
        )
        .andExpect(status().isBadRequest());

        verifyNoInteractions(bienService);
    }

    // POST : Référence dupliquée
    @Test
    void shouldReturn409WhenReferenceExists() throws Exception {

        when(bienService.create(any()))
            .thenThrow(
                new ReferenceBienAlreadyExistsException(
                    "Référence existante"
                )
            );

        mockMvc.perform(
            post("/api/biens")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "reference": "BIEN-001",
                        "adresse": "Avenue Mohammed VI",
                        "ville": "El Jadida",
                        "type": "APPARTEMENT",
                        "surface": 95.50,
                        "proprietaireId": 3
                    }
                    """)
        )
        .andExpect(status().isConflict());
    }

    // PUT : Modification valide
    @Test
    void shouldReturn200WhenUpdatingBien() throws Exception {

        when(bienService.update(eq(1L), any()))
            .thenReturn(response);

        mockMvc.perform(
            put("/api/biens/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "adresse": "Nouvelle adresse",
                        "ville": "El Jadida",
                        "type": "APPARTEMENT",
                        "surface": 110.00
                    }
                    """)
        )
        .andExpect(status().isOk());

        verify(bienService).update(eq(1L), any());
    }
}
