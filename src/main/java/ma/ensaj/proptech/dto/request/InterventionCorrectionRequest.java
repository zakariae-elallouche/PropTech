package ma.ensaj.proptech.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record InterventionCorrectionRequest(
    @NotBlank @Size(max = 500) String motif,
    LocalDate dateDebut,
    LocalDate dateFin,
    String rapport,
    String checklist,
    String referencesPieces,
    @PositiveOrZero BigDecimal cout
) {}
