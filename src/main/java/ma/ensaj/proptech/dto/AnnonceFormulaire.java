package ma.ensaj.proptech.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class AnnonceFormulaire {
    @NotNull(message = "Sélectionnez un bien actif.")
    @Positive(message = "Sélectionnez un bien actif.")
    private Long bienId;

    @NotBlank(message = "Saisissez un titre.")
    @Size(max = 255, message = "Le titre est limité à 255 caractères.")
    private String titre;

    private String conditions;

    @Positive(message = "Le loyer doit être strictement positif.")
    @Digits(integer = 10, fraction = 2, message = "Le loyer accepte au plus 10 chiffres entiers et 2 décimales.")
    private BigDecimal loyer;

    @PositiveOrZero(message = "Les charges doivent être positives ou nulles.")
    @Digits(integer = 10, fraction = 2, message = "Les charges acceptent au plus 10 chiffres entiers et 2 décimales.")
    private BigDecimal charges;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dateDisponibilite;

    public void setTitre(String titre) {
        this.titre = titre == null || titre.isBlank() ? titre : titre.strip();
    }
}
