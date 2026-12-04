package ma.ensaj.proptech.entites;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "creneaux_agents", check = @CheckConstraint(name = "ck_creneaux_agents_periode", constraint = "debut < fin"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreneauAgent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDateTime debut;

    @Column(nullable = false)
    private LocalDateTime fin;

    @ManyToOne(optional = false)
    @JoinColumn(name = "agent_id", nullable = false)
    private Utilisateur agent;
}
