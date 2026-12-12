package ma.ensaj.proptech;

import ma.ensaj.proptech.controller.ReportingController;
import ma.ensaj.proptech.dto.response.IndicateursResponse;
import ma.ensaj.proptech.service.ReportingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class ReportingControllerTest {

    private ReportingService reportingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reportingService = mock(ReportingService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ReportingController(reportingService))
                .build();
    }

    private IndicateursResponse sampleResponse() {
        return new IndicateursResponse(
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 12, 31),
                LocalDate.of(2026, 12, 12),
                new BigDecimal("12000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("2000.00"),
                1L,
                new BigDecimal("9500.00"),
                2, 1, 1, 50, 50,
                3L, 2L,
                new BigDecimal("500.00"),
                List.of(),
                List.of());
    }

    @Test
    void afficheTableauDeBordPourPeriodeDemandee() throws Exception {
        when(reportingService.indicateurs(
                "prop@test.ma", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30)))
                .thenReturn(sampleResponse());

        mockMvc.perform(get("/reporting")
                        .param("debut", "2026-01-01")
                        .param("fin", "2026-06-30")
                        .principal(() -> "prop@test.ma"))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/dashboard"))
                .andExpect(model().attributeExists("ind"));

        verify(reportingService).indicateurs(
                eq("prop@test.ma"),
                eq(LocalDate.of(2026, 1, 1)),
                eq(LocalDate.of(2026, 6, 30)));
    }

    @Test
    void periodeInverseeSignaleErreurEtRetombeSurAnneeCourante() throws Exception {
        when(reportingService.indicateurs("gest@test.ma", null, null))
                .thenReturn(sampleResponse());

        mockMvc.perform(get("/reporting")
                        .param("debut", "2026-12-31")
                        .param("fin", "2026-01-01")
                        .principal(() -> "gest@test.ma"))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/dashboard"))
                .andExpect(model().attributeExists("erreur", "ind"));

        verify(reportingService).indicateurs(eq("gest@test.ma"), isNull(), isNull());
    }
}
