package ma.ensaj.proptech.entites;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "visites", check = @CheckConstraint(name = "ck_visites_periode", constraint = "debut < fin"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Visite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDateTime debut;

    @Column(nullable = false)
    private LocalDateTime fin;

    @Column(nullable = false)
    private String statut = "DEMANDEE";

    @Lob
    private String resultat;

    @ManyToOne(optional = false)
    @JoinColumn(name = "annonce_id", nullable = false)
    private Annonce annonce;

    @ManyToOne(optional = false)
    @JoinColumn(name = "candidat_id", nullable = false)
    private Utilisateur candidat;

    @ManyToOne(optional = false)
    @JoinColumn(name = "agent_id", nullable = false)
    private Utilisateur agent;
}
