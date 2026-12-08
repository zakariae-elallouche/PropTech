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
