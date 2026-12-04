package ma.ensaj.proptech.service;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.entites.Annonce;
import ma.ensaj.proptech.entites.Bien;
import ma.ensaj.proptech.entites.Utilisateur;
import ma.ensaj.proptech.repository.AnnonceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class AnnonceService {

    private static final String BROUILLON = "BROUILLON";
    private final BienService bienService;
    private final UtilisateurService utilisateurService;
    private final AnnonceRepository annonceRepository;

    /** Prépare un objet en mémoire, sans persistance. */
    public Annonce preparerBrouillon(Long bienId, Long createurId, String titre, String conditions,
                                    BigDecimal loyer, BigDecimal charges, LocalDate dateDisponibilite) {
        if (createurId == null) {
            throw new IllegalArgumentException("Le créateur est obligatoire.");
        }
        Annonce annonce = new Annonce();
        appliquerChamps(annonce, bienId, titre, conditions, loyer, charges, dateDisponibilite);
        Utilisateur createur = utilisateurService.findById(createurId);
        if (!createur.isActif()) {
            throw new IllegalArgumentException("Le compte du créateur est inactif.");
        }
        annonce.setAgent(createur);
        annonce.setStatut(BROUILLON);
        return annonce;
    }

    private void appliquerChamps(Annonce annonce, Long bienId, String titre, String conditions,
                                 BigDecimal loyer, BigDecimal charges, LocalDate dateDisponibilite) {
        if (titre == null || titre.isBlank()) {
            throw new IllegalArgumentException("Le titre est obligatoire.");
        }
        if (bienId == null) {
            throw new IllegalArgumentException("Le bien est obligatoire.");
        }
        if (loyer != null && loyer.signum() <= 0) {
            throw new IllegalArgumentException("Le loyer doit être strictement positif.");
        }
        if (charges != null && charges.signum() < 0) {
            throw new IllegalArgumentException("Les charges ne peuvent pas être négatives.");
        }

        Bien bien = bienService.findById(bienId);
        if (!bien.isActif()) {
            throw new IllegalArgumentException("Le bien est archivé.");
        }
        annonce.setBien(bien);
        annonce.setTitre(titre.strip());
        annonce.setConditions(conditions);
        annonce.setLoyer(loyer);
        annonce.setCharges(charges);
        annonce.setDateDisponibilite(dateDisponibilite);
    }

    private Utilisateur agentConnecte(HttpSession session) {
        if (session == null || !(session.getAttribute("utilisateurId") instanceof Long id)) {
            throw new SecurityException("Connexion requise.");
        }
        Utilisateur utilisateur = utilisateurService.findById(id);
        if (!utilisateur.isActif() || utilisateur.getRole() == null
                || !"AGENT".equals(utilisateur.getRole().getNom())) {
            throw new SecurityException("Un compte agent actif est nécessaire.");
        }
        return utilisateur;
    }

    @Transactional(readOnly = true)
    public List<Bien> listerBiensActifs(HttpSession session) {
        agentConnecte(session);
        return bienService.findAll().stream().filter(Bien::isActif).toList();
    }

    @Transactional
    public Annonce creerBrouillon(HttpSession session, Long bienId, String titre, String conditions,
                                 BigDecimal loyer, BigDecimal charges, LocalDate dateDisponibilite) {
        Utilisateur agent = agentConnecte(session);
        Annonce annonce = preparerBrouillon(bienId, agent.getId(), titre, conditions, loyer, charges, dateDisponibilite);
        return annonceRepository.save(annonce);
    }

    @Transactional(readOnly = true)
    public List<Annonce> listerMesBrouillons(HttpSession session) {
        Utilisateur agent = agentConnecte(session);
        return annonceRepository.findByAgent_IdAndStatutOrderByIdDesc(agent.getId(), BROUILLON);
    }

    @Transactional
    public Annonce modifierBrouillon(HttpSession session, Long annonceId, Long bienId, String titre,
                                     String conditions, BigDecimal loyer, BigDecimal charges, LocalDate dateDisponibilite) {
        Utilisateur agent = agentConnecte(session);
        Annonce annonce = annonceRepository.findPourModificationByIdAndAgent_IdAndStatut(annonceId, agent.getId(), BROUILLON)
                .orElseThrow(() -> new NoSuchElementException("Brouillon introuvable."));
        appliquerChamps(annonce, bienId, titre, conditions, loyer, charges, dateDisponibilite);
        // JPA suit cette entité existante et écrit ses changements à la fin de la transaction.
        return annonce;
    }

    @Transactional(readOnly = true)
    public Annonce consulterMonBrouillon(HttpSession session, Long annonceId) {
        Utilisateur agent = agentConnecte(session);
        return annonceRepository.findByIdAndAgent_IdAndStatut(annonceId, agent.getId(), BROUILLON)
                .orElseThrow(() -> new NoSuchElementException("Brouillon introuvable."));
    }

    public int calculerCompletude(Annonce annonce) {
        if (annonce == null) {
            throw new IllegalArgumentException("Une annonce est nécessaire pour calculer la complétude.");
        }
        int score = 0;
        if (annonce.getBien() != null) {
            score++;
        }
        if (annonce.getTitre() != null && !annonce.getTitre().isBlank()) {
            score++;
        }
        if (annonce.getConditions() != null && !annonce.getConditions().isBlank()) {
            score++;
        }
        if (annonce.getLoyer() != null && annonce.getLoyer().signum() > 0) {
            score++;
        }
        if (annonce.getCharges() != null && annonce.getCharges().signum() >= 0) {
            score++;
        }
        if (annonce.getDateDisponibilite() != null) {
            score++;
        }
        return score;
    }
}
