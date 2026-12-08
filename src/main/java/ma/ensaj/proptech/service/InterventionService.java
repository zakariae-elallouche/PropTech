package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.CorrectionResponse;
import ma.ensaj.proptech.dto.response.InterventionResponse;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.entity.CorrectionIntervention;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.mapper.MaintenanceMapper;
import ma.ensaj.proptech.mapper.UtilisateurMapper;
import ma.ensaj.proptech.repository.jpa.CorrectionInterventionRepository;
import ma.ensaj.proptech.repository.jpa.IncidentRepository;
import ma.ensaj.proptech.repository.jpa.InterventionRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static ma.ensaj.proptech.service.MaintenanceAcces.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InterventionService {

    private final InterventionRepository interventionRepository;
    private final IncidentRepository incidentRepository;
    private final CorrectionInterventionRepository correctionRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final MaintenanceAcces acces;
    private final MaintenanceMapper mapper;
    private final UtilisateurMapper utilisateurMapper;


    // Liste des prestataires proposes au gestionnaire
    public List<UtilisateurResponse> prestataires(String email) {

        acces.exigerRole(email, GESTIONNAIRE);

        return utilisateurRepository.findAll().stream()
                .filter(u -> u.isActif() && PRESTATAIRE.equals(u.getRole().getNom()))
                .map(utilisateurMapper::toResponse)
                .toList();
    }


    // Le gestionnaire affecte un prestataire a un incident
    @Transactional
    public InterventionResponse affecter(Long incidentId, Long prestataireId,
            String description, String email) {

        acces.exigerRole(email, GESTIONNAIRE);

        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() ->
                    new ResourceNotFoundException("Incident introuvable"));

        if (Incident.CLOTURE.equals(incident.getStatut())) {
            throw new IllegalStateException("Incident deja cloture");
        }

        Utilisateur prestataire = utilisateurRepository.findById(prestataireId)
                .filter(u -> u.isActif() && PRESTATAIRE.equals(u.getRole().getNom()))
                .orElseThrow(() ->
                    new IllegalArgumentException("Prestataire invalide"));

        Intervention intervention = new Intervention();
        intervention.setIncident(incident);
        intervention.setPrestataire(prestataire);
        intervention.setDescription(
            description == null || description.isBlank()
                ? null : description.trim());
        intervention.setStatut(Intervention.AFFECTEE);

        // Un incident resolu qui recoit une nouvelle intervention est reouvert
        incident.setStatut(Incident.EN_COURS);

        return mapper.toResponse(interventionRepository.save(intervention));
    }


    // Interventions du prestataire connecte
    public List<InterventionResponse> mesInterventions(String email) {

        Utilisateur prestataire = acces.exigerRole(email, PRESTATAIRE);

        return interventionRepository
                .findByPrestataireIdOrderByIdDesc(prestataire.getId())
                .stream()
                .map(mapper::toResponse)
                .toList();
    }


    // Toutes les interventions (gestionnaire)
    public List<InterventionResponse> toutes(String email) {

        acces.exigerRole(email, GESTIONNAIRE);

        return interventionRepository.findAllByOrderByIdDesc()
                .stream()
                .map(mapper::toResponse)
                .toList();
    }


    // Interventions d'un incident (gestionnaire)
    public List<InterventionResponse> parIncident(Long incidentId, String email) {

        acces.exigerRole(email, GESTIONNAIRE);

        return interventionRepository
                .findByIncidentIdOrderByIdDesc(incidentId)
                .stream()
                .map(mapper::toResponse)
                .toList();
    }


    // Detail : gestionnaire, ou prestataire affecte
    public InterventionResponse detail(Long id, String email) {

        Utilisateur utilisateur = acces.utilisateur(email);
        Intervention intervention = trouver(id);

        verifierLecture(intervention, utilisateur);

        return mapper.toResponse(intervention);
    }


    // Historique des corrections (gestionnaire uniquement)
    public List<CorrectionResponse> corrections(Long id, String email) {

        acces.exigerRole(email, GESTIONNAIRE);
        trouver(id);

        return correctionRepository
                .findByInterventionIdOrderByDateCorrectionDesc(id)
                .stream()
                .map(mapper::toResponse)
                .toList();
    }


    // Le prestataire fait avancer son intervention :
    // AFFECTEE -> EN_COURS, puis EN_COURS -> TERMINEE
    @Transactional
    public InterventionResponse avancer(Long id, String email,
            LocalDate dateDebut, LocalDate dateFin,
            String rapport, BigDecimal cout) {

        Utilisateur prestataire = acces.exigerRole(email, PRESTATAIRE);
        Intervention intervention = trouver(id);

        if (!intervention.getPrestataire().getId().equals(prestataire.getId())) {
            throw new AccessDeniedException("Acces refuse");
        }

        // RG03 : aucune modification directe apres cloture
        if (Intervention.CLOTUREE.equals(intervention.getStatut())) {
            throw new IllegalStateException(
                "Intervention cloturee : modification directe interdite");
        }

        switch (intervention.getStatut()) {

            case Intervention.AFFECTEE -> {
                intervention.setDateDebut(
                    dateDebut != null ? dateDebut : LocalDate.now());
                intervention.setStatut(Intervention.EN_COURS);
            }

            case Intervention.EN_COURS -> {
                if (rapport == null || rapport.isBlank()) {
                    throw new IllegalArgumentException("Rapport obligatoire");
                }
                if (dateFin == null) {
                    throw new IllegalArgumentException("Date de fin obligatoire");
                }
                if (intervention.getDateDebut() != null
                        && dateFin.isBefore(intervention.getDateDebut())) {
                    throw new IllegalArgumentException(
                        "La date de fin precede la date de debut");
                }
                verifierCout(cout);

                intervention.setRapport(rapport.trim());
                intervention.setDateFin(dateFin);
                intervention.setCout(cout);
                intervention.setStatut(Intervention.TERMINEE);
            }

            default -> throw new IllegalStateException(
                "Intervention deja terminee, en attente de cloture");
        }

        return mapper.toResponse(intervention);
    }


    // Le gestionnaire valide le cout et cloture : TERMINEE -> CLOTUREE
    @Transactional
    public InterventionResponse cloturer(Long id, String email) {

        acces.exigerRole(email, GESTIONNAIRE);

        Intervention intervention = trouver(id);

        if (!Intervention.TERMINEE.equals(intervention.getStatut())) {
            throw new IllegalStateException(
                "Seule une intervention terminee peut etre cloturee");
        }

        verifierCout(intervention.getCout());

        intervention.setStatut(Intervention.CLOTUREE);

        // Si plus aucune intervention n'est ouverte, l'incident est resolu
        Incident incident = intervention.getIncident();
        long restantes = interventionRepository.countByIncidentIdAndStatutNot(
                incident.getId(), Intervention.CLOTUREE);

        if (restantes == 0 && Incident.EN_COURS.equals(incident.getStatut())) {
            incident.setStatut(Incident.RESOLU);
        }

        return mapper.toResponse(intervention);
    }


    // RG03 : correction tracee d'une intervention cloturee
    @Transactional
    public InterventionResponse corriger(Long id, String email, String motif,
            LocalDate dateDebut, LocalDate dateFin,
            String rapport, BigDecimal cout) {

        Utilisateur auteur = acces.exigerRole(email, GESTIONNAIRE);
        Intervention intervention = trouver(id);

        if (!Intervention.CLOTUREE.equals(intervention.getStatut())) {
            throw new IllegalStateException(
                "Seule une intervention cloturee se corrige par ce biais");
        }

        if (motif == null || motif.isBlank() || motif.length() > 500) {
            throw new IllegalArgumentException(
                "Motif obligatoire (500 caracteres maximum)");
        }

        if (dateDebut == null && dateFin == null
                && (rapport == null || rapport.isBlank()) && cout == null) {
            throw new IllegalArgumentException("Aucune valeur a corriger");
        }

        if (cout != null) {
            verifierCout(cout);
        }

        String anciennes = formater(intervention);

        if (dateDebut != null) intervention.setDateDebut(dateDebut);
        if (dateFin != null) intervention.setDateFin(dateFin);
        if (rapport != null && !rapport.isBlank()) {
            intervention.setRapport(rapport.trim());
        }
        if (cout != null) intervention.setCout(cout);

        if (intervention.getDateDebut() != null && intervention.getDateFin() != null
                && intervention.getDateFin().isBefore(intervention.getDateDebut())) {
            throw new IllegalArgumentException(
                "La date de fin precede la date de debut");
        }

        CorrectionIntervention correction = new CorrectionIntervention();
        correction.setIntervention(intervention);
        correction.setAuteur(auteur);
        correction.setMotif(motif.trim());
        correction.setAnciennesValeurs(anciennes);
        correction.setNouvellesValeurs(formater(intervention));
        correction.setDateCorrection(LocalDateTime.now());
        correctionRepository.save(correction);

        return mapper.toResponse(intervention);
    }


    private Intervention trouver(Long id) {

        return interventionRepository.findById(id)
                .orElseThrow(() ->
                    new ResourceNotFoundException("Intervention introuvable"));
    }

    private void verifierLecture(Intervention intervention, Utilisateur utilisateur) {

        boolean autorise =
            acces.aRole(utilisateur, GESTIONNAIRE)
            || (acces.aRole(utilisateur, PRESTATAIRE)
                && intervention.getPrestataire().getId().equals(utilisateur.getId()));

        if (!autorise) {
            throw new AccessDeniedException("Acces refuse");
        }
    }

    private void verifierCout(BigDecimal cout) {

        if (cout == null || cout.signum() < 0) {
            throw new IllegalArgumentException(
                "Cout obligatoire et positif ou nul");
        }
    }

    private String formater(Intervention i) {

        return "dateDebut=" + i.getDateDebut()
             + "; dateFin=" + i.getDateFin()
             + "; cout=" + i.getCout()
             + "; rapport=" + i.getRapport();
    }
}