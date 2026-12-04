package ma.ensaj.proptech.entites;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "annonces")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Annonce {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String titre;

    @Lob
    private String conditions;

    @Column(precision = 12, scale = 2)
    private BigDecimal loyer;

    @Column(precision = 12, scale = 2)
    private BigDecimal charges;

    private LocalDate dateDisponibilite;

    @Column(nullable = false)
    private String statut = "BROUILLON";

    @ManyToOne(optional = false)
    @JoinColumn(name = "bien_id", nullable = false)
    private Bien bien;

    @ManyToOne(optional = false)
    @JoinColumn(name = "agent_id", nullable = false)
    private Utilisateur agent;
}
