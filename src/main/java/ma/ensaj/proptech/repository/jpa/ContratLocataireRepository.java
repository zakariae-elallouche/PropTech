package ma.ensaj.proptech.repository.jpa;

import java.util.List;

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.StatutContrat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Requetes de lecture sur les contrats, utilisees par la maintenance (F6).
 * Repository dedie pour ne pas entrer en conflit avec ContratRepository
 * du Membre 3.
 */
public interface ContratLocataireRepository extends JpaRepository<Contrat, Long> {

    boolean existsByLocataire_IdAndBien_IdAndStatut(
        Long locataireId, Long bienId, StatutContrat statut);

    @Query("select distinct c.bien from Contrat c "
         + "where c.locataire.id = :locataireId and c.statut = :statut "
         + "and c.bien.actif = true")
    List<Bien> biensDuLocataire(@Param("locataireId") Long locataireId,
                                @Param("statut") StatutContrat statut);
}
