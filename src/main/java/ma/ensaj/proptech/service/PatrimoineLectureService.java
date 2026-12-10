package ma.ensaj.proptech.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.*;
import ma.ensaj.proptech.exception.OperationMetierException;
import ma.ensaj.proptech.mapper.BienMapper;
import ma.ensaj.proptech.mapper.UtilisateurMapper;
import ma.ensaj.proptech.repository.jpa.*;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lectures MVC autorisées et DTO uniquement ; aucune entité ne sort vers les vues. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PatrimoineLectureService {
    public enum Statut { ACTIFS, ARCHIVES, TOUS }

    private final ProfilService profil;
    private final BienAccessService acces;
    private final BienService biens;
    private final BienRepository bienRepository;
    private final UtilisateurRepository utilisateurs;
    private final AffectationAgentBienRepository affectations;
    private final EquipementRepository equipements;
    private final DocumentRepository documents;
    private final BienMapper bienMapper;
    private final UtilisateurMapper utilisateurMapper;

    public Page<BienLigneResponse> lister(Statut statut, Pageable page) {
        var u = profil.courant();
        Boolean actif = switch (statut) { case ACTIFS -> true; case ARCHIVES -> false; case TOUS -> null; };
        Long proprietaire = null;
        Long agent = null;
        switch (u.role()) {
            case "GESTIONNAIRE" -> { }
            case "PROPRIETAIRE" -> proprietaire = u.id();
            case "AGENT" -> agent = u.id();
            default -> throw new AccessDeniedException("Accès au patrimoine interdit");
        }
        return bienRepository.findPourConsultation(actif, proprietaire, agent, page)
            .map(b -> new BienLigneResponse(bienMapper.toResponse(b), b.getProprietaire().getEmail()));
    }

    public BienResponse modifiable(Long id) {
        acces.verifierGestionnaire();
        var bien = biens.findById(id);
        if (!bien.actif()) throw new OperationMetierException("Ce bien est archivé et ne peut plus être modifié");
        return bien;
    }

    public String proprietaire(Long bienId) {
        var bien = biens.findById(bienId); // Autorisation par ressource avant lecture d'identité.
        return utilisateurs.findById(bien.proprietaireId()).orElseThrow().getEmail();
    }

    public List<UtilisateurResponse> eligibles(String role) {
        acces.verifierGestionnaire();
        if (!List.of("PROPRIETAIRE", "AGENT").contains(role)) throw new IllegalArgumentException("Rôle invalide");
        return utilisateurs.findByRole_NomAndActifTrueOrderByEmailAsc(role)
            .stream().map(utilisateurMapper::toResponse).toList();
    }

    public Map<String, Long> statistiques() {
        var u = profil.courant();
        Map<String, Long> result = new LinkedHashMap<>();
        if ("GESTIONNAIRE".equals(u.role())) {
            acces.verifierGestionnaire();
            result.put("Biens actifs", bienRepository.countByActif(true));
            result.put("Biens archivés", bienRepository.countByActif(false));
            result.put("Propriétaires", utilisateurs.countByRole_Nom("PROPRIETAIRE"));
            result.put("Agents", utilisateurs.countByRole_Nom("AGENT"));
            result.put("Affectations actives", affectations.countByActifTrue());
            result.put("Équipements", equipements.count());
            result.put("Documents", documents.countByContexte(ma.ensaj.proptech.entity.ContexteDocument.BIEN));
        } else if (List.of("PROPRIETAIRE", "AGENT").contains(u.role())) {
            result.put("Mes biens actifs", lister(Statut.ACTIFS, PageRequest.of(0, 1)).getTotalElements());
            result.put("Mes biens archivés", lister(Statut.ARCHIVES, PageRequest.of(0, 1)).getTotalElements());
        }
        return result;
    }
}
