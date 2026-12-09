package ma.ensaj.proptech.controller.api;

import java.time.LocalDate;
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
import ma.ensaj.proptech.dto.response.DisponibiliteResponse;
import ma.ensaj.proptech.dto.response.VerificationDisponibiliteResponse;
import ma.ensaj.proptech.service.DisponibiliteService;
import ma.ensaj.proptech.exception.BienApiExceptionHandler;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.exception.OperationMetierException;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class DisponibiliteApiControllerTest {
    @Mock private DisponibiliteService service;
    private MockMvc mockMvc;
    private DisponibiliteResponse response;
    private LocalDate debut;
    private LocalDate fin;
    private static final String BASE_URL = "/api/biens/10/disponibilites";
    private static final String VALID_JSON = """
        {"debut":"2026-12-10","fin":"2026-12-20","motif":"Travaux","bloquante":true}
        """;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new DisponibiliteApiController(service))
            .setControllerAdvice(new BienApiExceptionHandler()).build();
        debut = LocalDate.of(2026, 12, 10);
        fin = LocalDate.of(2026, 12, 20);
        response = new DisponibiliteResponse(5L, 10L, debut, fin, "Travaux", true);
    }

    @Test
    void shouldReturn201WhenCreating() throws Exception {
        when(service.create(eq(10L), any())).thenReturn(response);
        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_JSON))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", BASE_URL + "/5"))
            .andExpect(jsonPath("$.id").value(5))
            .andExpect(jsonPath("$.bienId").value(10))
            .andExpect(jsonPath("$.motif").value("Travaux"))
            .andExpect(jsonPath("$.bloquante").value(true));
    }

    @Test
    void shouldReturn400WhenRequestInvalid() throws Exception {
        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"\"}"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn400WhenDatesInvalid() throws Exception {
        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content("""
            {"debut":"2026-12-20","fin":"2026-12-10","motif":"Travaux","bloquante":true}
            """))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void shouldAcceptOpenEndedPeriod() throws Exception {
        when(service.create(eq(10L), any()))
            .thenReturn(new DisponibiliteResponse(5L, 10L, debut, null, "Travaux", true));
        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content("""
            {"debut":"2026-12-10","fin":null,"motif":"Travaux","bloquante":true}
            """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(5))
            .andExpect(jsonPath("$.fin").doesNotExist());
    }

    @Test
    void shouldReturn404WhenBienNotFound() throws Exception {
        when(service.create(eq(10L), any())).thenThrow(new ResourceNotFoundException("Bien introuvable"));
        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_JSON))
            .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturn409WhenBienArchived() throws Exception {
        when(service.create(eq(10L), any())).thenThrow(new OperationMetierException("Bien archivé"));
        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_JSON))
            .andExpect(status().isConflict());
    }

    @Test
    void shouldReturn200WhenFinding() throws Exception {
        when(service.findById(10L, 5L)).thenReturn(response);
        mockMvc.perform(get(BASE_URL + "/5"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(5))
            .andExpect(jsonPath("$.bienId").value(10));
    }

    @Test
    void shouldReturn404WhenDisponibiliteNotFound() throws Exception {
        when(service.findById(10L, 5L)).thenThrow(new ResourceNotFoundException("Période introuvable"));
        mockMvc.perform(get(BASE_URL + "/5")).andExpect(status().isNotFound());
    }

    @Test
    void shouldReturnPaginatedDisponibilites() throws Exception {
        PageRequest pageable = PageRequest.of(0, 20, Sort.by("debut", "id").ascending());
        when(service.findByBien(10L, pageable))
            .thenReturn(new PageImpl<>(List.of(response), pageable, 1));
        mockMvc.perform(get(BASE_URL).param("page", "0").param("taille", "20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(5))
            .andExpect(jsonPath("$.totalElements").value(1));
        verify(service).findByBien(10L, pageable);
    }

    @Test
    void shouldReturn200WhenUpdating() throws Exception {
        when(service.update(eq(10L), eq(5L), any()))
            .thenReturn(new DisponibiliteResponse(5L, 10L, debut, fin, "Maintenance", false));
        mockMvc.perform(put(BASE_URL + "/5").contentType(MediaType.APPLICATION_JSON).content("""
            {"debut":"2026-12-10","fin":"2026-12-20","motif":"Maintenance","bloquante":false}
            """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.motif").value("Maintenance"))
            .andExpect(jsonPath("$.bloquante").value(false));
    }

    @Test
    void shouldReturn204WhenDeleting() throws Exception {
        mockMvc.perform(delete(BASE_URL + "/5")).andExpect(status().isNoContent());
        verify(service).delete(10L, 5L);
    }

    @Test
    void shouldReturnDisponibiliteVerification() throws Exception {
        when(service.verifierDisponibilite(10L, debut, fin))
            .thenReturn(new VerificationDisponibiliteResponse(10L, debut, fin, false));
        mockMvc.perform(get(BASE_URL + "/verification")
                .param("debut", "2026-12-10").param("fin", "2026-12-20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.bienId").value(10))
            .andExpect(jsonPath("$.disponible").value(false));
        verify(service).verifierDisponibilite(10L, debut, fin);
    }
}
