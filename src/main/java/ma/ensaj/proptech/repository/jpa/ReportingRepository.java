package ma.ensaj.proptech.repository.jpa;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import org.springframework.stereotype.Repository;

/**
 * Lectures pour le reporting (F7).
 *
 * Chaque methode recoit proprietaireId : renseigne, il limite le resultat
 * aux biens de ce proprietaire (isolation des donnees) ; null = vue
 * consolidee du gestionnaire.
 */
@Repository
public class ReportingRepository {

    // Contrats qui generent un loyer reel
    private static final List<StatutContrat> STATUTS_LOYER = List.of(
        StatutContrat.ACTIF, StatutContrat.TERMINE, StatutContrat.RESILIE);

    @PersistenceContext
    private EntityManager em;


    public List<Bien> biens(Long proprietaireId) {

        TypedQuery<Bien> q = em.createQuery(
            "select b from Bien b where b.actif = true"
            + filtre(proprietaireId) + " order by b.reference", Bien.class);

        lier(q, proprietaireId);
        return q.getResultList();
    }


    public List<Echeance> echeances(
            Long proprietaireId, LocalDate debut, LocalDate fin) {

        TypedQuery<Echeance> q = em.createQuery(
            "select e from Echeance e "
            + "join fetch e.contrat c join fetch c.bien b "
            + "where e.dateLimite between :debut and :fin "
            + "and c.statut in :statuts and b.actif = true"
            + filtre(proprietaireId) + " order by e.dateLimite",
            Echeance.class);

        q.setParameter("debut", debut);
        q.setParameter("fin", fin);
        q.setParameter("statuts", STATUTS_LOYER);
        lier(q, proprietaireId);
        return q.getResultList();
    }


    public List<Paiement> paiements(
            Long proprietaireId, LocalDate debut, LocalDate fin) {

        TypedQuery<Paiement> q = em.createQuery(
            "select p from Paiement p "
            + "join fetch p.echeance e "
            + "join fetch e.contrat c join fetch c.bien b "
            + "where e.dateLimite between :debut and :fin "
            + "and c.statut in :statuts and b.actif = true"
            + filtre(proprietaireId),
            Paiement.class);

        q.setParameter("debut", debut);
        q.setParameter("fin", fin);
        q.setParameter("statuts", STATUTS_LOYER);
        lier(q, proprietaireId);
        return q.getResultList();
    }


    /** Cash income is attributed to the date the payment was confirmed. */
    public List<Paiement> paiementsConfirmes(
            Long proprietaireId, LocalDate debut, LocalDate fin) {

        TypedQuery<Paiement> q = em.createQuery(
            "select p from Paiement p "
            + "join fetch p.echeance e "
            + "join fetch e.contrat c join fetch c.bien b "
            + "where p.statut = :confirme "
            + "and p.dateConfirmation >= :debut and p.dateConfirmation < :finExclusive "
            + "and c.statut in :statuts and b.actif = true"
            + filtre(proprietaireId),
            Paiement.class);

        q.setParameter("confirme", StatutPaiement.CONFIRME);
        q.setParameter("debut", debut.atStartOfDay());
        q.setParameter("finExclusive", fin.plusDays(1).atStartOfDay());
        q.setParameter("statuts", STATUTS_LOYER);
        lier(q, proprietaireId);
        return q.getResultList();
    }


    // Identifiants des biens occupes sur la periode [debut, fin] selon la version validee du contrat
    public Set<Long> biensOccupes(
            Long proprietaireId, LocalDate debut, LocalDate fin) {

        TypedQuery<Long> q = em.createQuery(
            "select distinct b.id from VersionContrat v "
            + "join v.contrat c join c.bien b "
            + "where c.statut in :statuts "
            + "and v.statut = :versionStatut "
            + "and v.dateDebut <= :fin and v.dateFin >= :debut "
            + "and b.actif = true"
            + filtre(proprietaireId), Long.class);

        q.setParameter("statuts", STATUTS_LOYER);
        q.setParameter("versionStatut", StatutVersionContrat.VALIDEE);
        q.setParameter("debut", debut);
        q.setParameter("fin", fin);
        lier(q, proprietaireId);
        return new HashSet<>(q.getResultList());
    }


    public List<Intervention> interventions(Long proprietaireId) {

        TypedQuery<Intervention> q = em.createQuery(
            "select i from Intervention i "
            + "join fetch i.incident inc join fetch inc.bien b "
            + "where b.actif = true" + filtre(proprietaireId),
            Intervention.class);

        lier(q, proprietaireId);
        return q.getResultList();
    }


    private String filtre(Long proprietaireId) {
        return proprietaireId == null ? "" : " and b.proprietaire.id = :pid";
    }

    private void lier(TypedQuery<?> q, Long proprietaireId) {
        if (proprietaireId != null) {
            q.setParameter("pid", proprietaireId);
        }
    }
}
