package ma.ensaj.proptech.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.PositiveOrZero;

public record InterventionAvancerRequest(
    LocalDate dateDebut,
    LocalDate dateFin,
    String rapport,
    String checklist,
    String referencesPieces,
    @PositiveOrZero BigDecimal cout
) {}
