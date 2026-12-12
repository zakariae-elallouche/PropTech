package ma.ensaj.proptech.controller.api;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.MediaType;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ma.ensaj.proptech.dto.response.EquipementResponse;

import ma.ensaj.proptech.service.EquipementService;

import ma.ensaj.proptech.exception.BienApiExceptionHandler;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.exception.OperationMetierException;

import static org.mockito.Mockito.*;

import static org.springframework.test.web.servlet.request
    .MockMvcRequestBuilders.*;

import static org.springframework.test.web.servlet.result
    .MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class EquipementApiControllerTest {

    @Mock
    private EquipementService service;

    private MockMvc mockMvc;

    private EquipementResponse response;

    private static final String BASE_URL =
        "/api/biens/10/equipements";

    private static final String VALID_JSON = """
        {
            "nom": "Climatisation",
            "etat": "BON"
        }
        """;


    @BeforeEach
    void setUp() {

        mockMvc = MockMvcBuilders
            .standaloneSetup(
                new EquipementApiController(service)
            )
            .setControllerAdvice(
                new BienApiExceptionHandler()
            )
            .build();

        response = new EquipementResponse(
            3L,
            "Climatisation",
            "BON",
            10L
        );
    }


    // Test 1 : Création réussie
    @Test
    void shouldReturn201WhenCreatingEquipement()
            throws Exception {

        when(service.create(eq(10L), any()))
            .thenReturn(response);

        mockMvc.perform(
            post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON)
        )
        .andExpect(status().isCreated())
        .andExpect(header().string(
            "Location",
            BASE_URL + "/3"
        ))
        .andExpect(jsonPath("$.id").value(3))
        .andExpect(jsonPath("$.nom").value("Climatisation"))
        .andExpect(jsonPath("$.etat").value("BON"))
        .andExpect(jsonPath("$.bienId").value(10));
    }


    // Test 2 : DTO invalide
    @Test
    void shouldReturn400WhenRequestIsInvalid()
            throws Exception {

        mockMvc.perform(
            post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "nom": "",
                        "etat": ""
                    }
                    """)
        )
        .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }


    // Test 3 : Bien inexistant
    @Test
    void shouldReturn404WhenBienNotFound()
            throws Exception {

        when(service.create(eq(10L), any()))
            .thenThrow(
                new ResourceNotFoundException(
                    "Bien introuvable"
                )
            );

        mockMvc.perform(
            post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON)
        )
        .andExpect(status().isNotFound());
    }


    // Test 4 : Bien archivé
    @Test
    void shouldReturn409WhenBienArchived()
            throws Exception {

        when(service.create(eq(10L), any()))
            .thenThrow(
                new OperationMetierException(
                    "Bien archivé"
                )
            );

        mockMvc.perform(
            post(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON)
        )
        .andExpect(status().isConflict());
    }


    // Test 5 : Consultation réussie
    @Test
    void shouldReturn200WhenFindingEquipement()
            throws Exception {

        when(service.findById(10L, 3L))
            .thenReturn(response);

        mockMvc.perform(
            get(BASE_URL + "/3")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(3))
        .andExpect(jsonPath("$.bienId").value(10))
        .andExpect(jsonPath("$.nom").value("Climatisation"));
    }


    // Test 6 : Equipement inexistant
    @Test
    void shouldReturn404WhenEquipementNotFound()
            throws Exception {

        when(service.findById(10L, 3L))
            .thenThrow(
                new ResourceNotFoundException(
                    "Equipement introuvable"
                )
            );

        mockMvc.perform(
            get(BASE_URL + "/3")
        )
        .andExpect(status().isNotFound());
    }


    // Test 7 : Consultation paginée
    @Test
    void shouldReturnEquipementsByBien()
            throws Exception {

        PageRequest pageable = PageRequest.of(
            0,
            20,
            Sort.by("id").ascending()
        );

        when(service.findByBien(10L, pageable))
            .thenReturn(new PageImpl<>(
                List.of(response),
                pageable,
                1
            ));

        mockMvc.perform(
            get(BASE_URL)
                .param("page", "0")
                .param("taille", "20")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(3))
        .andExpect(jsonPath("$.content[0].bienId").value(10))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.totalPages").value(1));

        verify(service).findByBien(10L, pageable);
    }


    // Test 8 : Modification réussie
    @Test
    void shouldReturn200WhenUpdatingEquipement()
            throws Exception {

        EquipementResponse updatedResponse =
            new EquipementResponse(
                3L,
                "Climatisation",
                "EN_PANNE",
                10L
            );

        when(service.update(eq(10L), eq(3L), any()))
            .thenReturn(updatedResponse);

        mockMvc.perform(
            put(BASE_URL + "/3")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "nom": "Climatisation",
                        "etat": "EN_PANNE"
                    }
                    """)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(3))
        .andExpect(jsonPath("$.etat").value("EN_PANNE"));
    }


    // Test 9 : Suppression réussie
    @Test
    void shouldReturn204WhenDeletingEquipement()
            throws Exception {

        mockMvc.perform(
            delete(BASE_URL + "/3")
        )
        .andExpect(status().isNoContent());

        verify(service).delete(10L, 3L);
    }
}