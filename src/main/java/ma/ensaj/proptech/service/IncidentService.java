package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.IncidentResponse;
import ma.ensaj.proptech.dto.response.BienOptionResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.mapper.MaintenanceMapper;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.ContratLocataireRepository;
import ma.ensaj.proptech.repository.jpa.IncidentRepository;
import ma.ensaj.proptech.repository.jpa.InterventionRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static ma.ensaj.proptech.service.MaintenanceAcces.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IncidentService {

    private final IncidentRepository incidentRepository;
    private final BienRepository bienRepository;
    private final ContratLocataireRepository contratRepository;
    private final InterventionRepository interventionRepository;
    private final MaintenanceAcces acces;
    private final MaintenanceMapper mapper;


    // Le locataire signale un incident
    @Transactional
    public IncidentResponse signaler(String email, Long bienId,
            String description, String categorie, String priorite) {

        Utilisateur locataire = acces.exigerRole(email, LOCATAIRE);

        if (bienId == null) {
            throw new IllegalArgumentException("Le bien est obligatoire");
        }

        if (description == null || description.isBlank()
                || description.length() > 2000) {
            throw new IllegalArgumentException(
                "Description obligatoire (2000 caracteres maximum)");
        }

        Bien bien = bienRepository.findById(bienId)
                .filter(Bien::isActif)
                .orElseThrow(() -> new IllegalArgumentException(
                    "Bien introuvable ou archive"));

        verifierContratActif(locataire, bienId);

        Incident incident = new Incident();
        incident.setDescription(description.trim());
        incident.setCategorie(valeurAutorisee(
            categorie, Incident.CATEGORIES, "Categorie invalide"));
        incident.setPriorite(valeurAutorisee(
            priorite, Incident.PRIORITES, "Priorite invalide"));
        incident.setStatut(Incident.OUVERT);
        incident.setDateSignalement(LocalDateTime.now());
        incident.setBien(bien);
        incident.setLocataire(locataire);

        return mapper.toResponse(incidentRepository.save(incident));
    }


    // Biens proposes dans le formulaire : ceux ou le locataire a un contrat ACTIF
    public List<BienOptionResponse> biensSignalables(String email) {

        Utilisateur locataire = acces.exigerRole(email, LOCATAIRE);

        return contratRepository
                .biensDuLocataire(locataire.getId(), StatutContrat.ACTIF)
                .stream()
                .map(b -> new BienOptionResponse(
                    b.getId(), b.getReference(), b.getAdresse()))
                .toList();
    }


    // Incidents du locataire connecte
    public List<IncidentResponse> mesIncidents(String email) {

        Utilisateur locataire = acces.exigerRole(email, LOCATAIRE);

        return incidentRepository
                .findByLocataireIdOrderByDateSignalementDesc(locataire.getId())
                .stream()
                .map(mapper::toResponse)
                .toList();
    }


    // Tous les incidents (gestionnaire)
    public List<IncidentResponse> tous(String email) {

        acces.exigerRole(email, GESTIONNAIRE);

        return incidentRepository.findAllByOrderByDateSignalementDesc()
                .stream()
                .map(mapper::toResponse)
                .toList();
    }


    // Detail : locataire = le sien, prestataire = s'il y est affecte
    public IncidentResponse detail(Long id, String email) {

        Utilisateur utilisateur = acces.utilisateur(email);
        Incident incident = trouver(id);

        boolean autorise =
            acces.aRole(utilisateur, GESTIONNAIRE)
            || (acces.aRole(utilisateur, LOCATAIRE)
                && incident.getLocataire().getId().equals(utilisateur.getId()))
            || (acces.aRole(utilisateur, PRESTATAIRE)
                && interventionRepository.existsByIncidentIdAndPrestataireId(
                        id, utilisateur.getId()));

        if (!autorise) {
            throw new AccessDeniedException("Acces refuse");
        }

        return mapper.toResponse(incident);
    }


    // Le gestionnaire classe l'incident
    @Transactional
    public IncidentResponse classer(Long id, String email,
            String categorie, String priorite) {

        acces.exigerRole(email, GESTIONNAIRE);

        Incident incident = trouverPourMiseAJour(id);
        exigerNonCloture(incident);

        incident.setCategorie(valeurAutorisee(
            categorie, Incident.CATEGORIES, "Categorie invalide"));
        incident.setPriorite(valeurAutorisee(
            priorite, Incident.PRIORITES, "Priorite invalide"));

        return mapper.toResponse(incident);
    }


    // RESOLU -> CLOTURE
    @Transactional
    public IncidentResponse cloturer(Long id, String email) {

        acces.exigerRole(email, GESTIONNAIRE);

        Incident incident = trouverPourMiseAJour(id);

        if (!Incident.RESOLU.equals(incident.getStatut())) {
            throw new IllegalStateException(
                "Seul un incident resolu peut etre cloture");
        }

        incident.setStatut(Incident.CLOTURE);

        return mapper.toResponse(incident);
    }


    private Incident trouver(Long id) {

        return incidentRepository.findById(id)
                .orElseThrow(() ->
                    new ResourceNotFoundException("Incident introuvable"));
    }

    private Incident trouverPourMiseAJour(Long id) {
        return incidentRepository.findByIdForUpdate(id).orElseGet(() -> trouver(id));
    }

    private void exigerNonCloture(Incident incident) {

        if (Incident.CLOTURE.equals(incident.getStatut())) {
            throw new IllegalStateException("Incident deja cloture");
        }
    }

    private String valeurAutorisee(String valeur,
            Set<String> autorisees, String message) {

        String v = valeur == null ? "" : valeur.trim().toUpperCase(Locale.ROOT);

        if (!autorisees.contains(v)) {
            throw new IllegalArgumentException(message);
        }

        return v;
    }

    // Un locataire ne signale un incident que sur un bien dont il a un
    // contrat ACTIF.
    private void verifierContratActif(Utilisateur locataire, Long bienId) {

        boolean actif = contratRepository
                .existsByLocataire_IdAndBien_IdAndStatut(
                    locataire.getId(), bienId, StatutContrat.ACTIF);

        if (!actif) {
            throw new IllegalArgumentException(
                "Aucun contrat actif pour ce bien");
        }
    }
}
