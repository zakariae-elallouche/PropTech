package ma.ensaj.proptech.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

@Getter
@Setter
public class CreneauAgentFormulaire {
    @NotNull(message = "Le début est obligatoire.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime debut;

    @NotNull(message = "La fin est obligatoire.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime fin;

    @AssertTrue(message = "Le début doit précéder la fin.")
    public boolean isPeriodeOrdonnee() {
        return debut == null || fin == null || debut.isBefore(fin);
    }
}
