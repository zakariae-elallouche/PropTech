package ma.ensaj.proptech.entites;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "candidatures")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Candidature {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "date_depot", nullable = false)
    private LocalDateTime dateDepot;

    @Column(nullable = false)
    private String statut = "SOUMISE";

    @Lob
    private String commentaire;

    @ManyToOne(optional = false)
    @JoinColumn(name = "annonce_id", nullable = false)
    private Annonce annonce;

    @ManyToOne(optional = false)
    @JoinColumn(name = "candidat_id", nullable = false)
    private Utilisateur candidat;
}
