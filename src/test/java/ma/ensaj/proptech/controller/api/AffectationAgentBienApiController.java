package ma.ensaj.proptech.controller.api;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.MediaType;
import org.springframework.data.domain.PageImpl;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ma.ensaj.proptech.controller.api.AffectationAgentBienApiController;
import ma.ensaj.proptech.dto.response.AffectationAgentBienResponse;
import ma.ensaj.proptech.service.AffectationAgentBienService;
import ma.ensaj.proptech.exception.*;

import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import static org.springframework.test.web.servlet.request
    .MockMvcRequestBuilders.*;

import static org.springframework.test.web.servlet.result
    .MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class AffectationAgentBienApiControllerTest {

    @Mock
    private AffectationAgentBienService service;

    private MockMvc mockMvc;

    private AffectationAgentBienResponse response;

    private static final String VALID_JSON = """
        {
            "bienId": 10,
            "agentId": 4
        }
        """;

    @BeforeEach
    void setUp() {

        mockMvc = MockMvcBuilders
            .standaloneSetup(
                new AffectationAgentBienApiController(service)
            )
            .setControllerAdvice(
                new BienApiExceptionHandler()
            )
            .build();

        response = new AffectationAgentBienResponse(
            7L,
            10L,
            "BIEN-010",
            4L,
            "agent@example.com",
            true
        );
    }


    // Test 1 : Création ou réactivation
    @Test
    void shouldReturn200WhenAffectingAgent() throws Exception {

        when(service.affecter(any()))
            .thenReturn(response);

        mockMvc.perform(
            post("/api/affectations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(7))
        .andExpect(jsonPath("$.bienId").value(10))
        .andExpect(jsonPath("$.agentId").value(4))
        .andExpect(jsonPath("$.actif").value(true));
    }


    // Test 2 : DTO invalide
    @Test
    void shouldReturn400WhenRequestIsInvalid() throws Exception {

        mockMvc.perform(
            post("/api/affectations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "bienId": -1,
                        "agentId": 0
                    }
                    """)
        )
        .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }


    // Test 3 : Bien ou agent inexistant
    @Test
    void shouldReturn404WhenEntityNotFound() throws Exception {

        when(service.affecter(any()))
            .thenThrow(
                new ResourceNotFoundException(
                    "Agent introuvable"
                )
            );

        mockMvc.perform(
            post("/api/affectations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON)
        )
        .andExpect(status().isNotFound());
    }


    // Test 4 : Règle métier non respectée
    @Test
    void shouldReturn409WhenOperationIsInvalid() throws Exception {

        when(service.affecter(any()))
            .thenThrow(
                new OperationMetierException(
                    "Bien archivé"
                )
            );

        mockMvc.perform(
            post("/api/affectations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON)
        )
        .andExpect(status().isConflict());
    }


    // Test 5 : Désaffectation
    @Test
    void shouldReturn204WhenDeactivating() throws Exception {

        mockMvc.perform(
            delete("/api/affectations/10/4")
        )
        .andExpect(status().isNoContent());

        verify(service).desaffecter(10L, 4L);
    }


    // Test 6 : Liste par bien
    @Test
    void shouldReturnAffectationsByBien() throws Exception {

        when(service.findByBien(eq(10L), any()))
            .thenReturn(new PageImpl<>(
                List.of(response),
                PageRequest.of(0, 20, Sort.by("id")),
                1
            ));

        mockMvc.perform(
            get("/api/affectations/bien/10")
                .param("page", "0")
                .param("taille", "20")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].bienId").value(10))
        .andExpect(jsonPath("$.content[0].agentId").value(4));
    }


    // Test 7 : Liste par agent
    @Test
    void shouldReturnAffectationsByAgent() throws Exception {

        when(service.findByAgent(eq(4L), any()))
            .thenReturn(new PageImpl<>(
                List.of(response),
                PageRequest.of(0, 20, Sort.by("id")),
                1
            ));

        mockMvc.perform(
            get("/api/affectations/agent/4")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].agentId").value(4));
    }


    // Test 8 : Historique
    @Test
    void shouldReturnHistoriqueByBien() throws Exception {

        AffectationAgentBienResponse inactiveResponse =
            new AffectationAgentBienResponse(
                7L, 10L, "BIEN-010",
                4L, "agent@example.com", false
            );

        when(service.findHistoriqueByBien(eq(10L), any()))
            .thenReturn(new PageImpl<>(
                List.of(inactiveResponse),
                PageRequest.of(0, 20, Sort.by("id")),
                1
            ));

        mockMvc.perform(
            get("/api/affectations/bien/10/historique")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].actif").value(false));
    }
}