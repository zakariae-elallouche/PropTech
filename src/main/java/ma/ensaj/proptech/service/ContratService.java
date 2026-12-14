package ma.ensaj.proptech.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.ContratAvenantRequest;
import ma.ensaj.proptech.dto.request.ContratCreateRequest;
import ma.ensaj.proptech.dto.request.OtpVerificationRequest;
import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.dto.response.JournalAuditResponse;
import ma.ensaj.proptech.dto.response.OtpResponse;
import ma.ensaj.proptech.dto.response.VersionContratResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.JournalAudit;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.VersionContrat;
import ma.ensaj.proptech.exception.ConflitContratException;
import ma.ensaj.proptech.exception.OtpException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.exception.TransitionStatutInvalideException;
import ma.ensaj.proptech.mapper.ContratMapper;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.EcheanceRepository;
import ma.ensaj.proptech.repository.jpa.JournalAuditRepository;
import ma.ensaj.proptech.repository.jpa.PaiementRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.VersionContratRepository;
import ma.ensaj.proptech.security.OtpVerificationResult;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.service.ContratChevauchementValidator.PeriodeExistante;
import ma.ensaj.proptech.service.EcheanceGenerator.EcheanceCalculee;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ContratService {

    private static final String ROLE_GESTIONNAIRE = "GESTIONNAIRE";
    private static final String ROLE_PROPRIETAIRE = "PROPRIETAIRE";
    private static final String ROLE_LOCATAIRE = "LOCATAIRE";

    private static final List<StatutContrat> STATUTS_BLOQUANTS = List.of(
        StatutContrat.SIGNE,
        StatutContrat.ACTIF
    );

    private static final List<StatutPaiement> STATUTS_PAIEMENT_BLOQUANTS = List.of(
        StatutPaiement.DECLARE,
        StatutPaiement.CONFIRME
    );

    private final ContratRepository contratRepository;
    private final VersionContratRepository versionContratRepository;
    private final EcheanceRepository echeanceRepository;
    private final PaiementRepository paiementRepository;
    private final JournalAuditRepository journalAuditRepository;
    private final BienRepository bienRepository;
    private final UtilisateurRepository utilisateurRepository;

    private final ContratTransitionValidator transitionValidator;
    private final ContratChevauchementValidator chevauchementValidator;
    private final EcheanceGenerator echeanceGenerator;
    private final OtpService otpService;
    private final ContratMapper contratMapper;
    private final UtilisateurCourant utilisateurCourant;
    private final OutboxEventPublisher outboxEventPublisher;

    public record BienOption(Long id, String reference, String ville, String adresse) {}

    public record LocataireOption(Long id, String email) {}

    public List<BienOption> listerBiensActifs() {
        exigerGestionnaire();
        return bienRepository
            .findByActifTrue(PageRequest.of(0, 200, Sort.by("reference").ascending()))
            .map(b -> new BienOption(b.getId(), b.getReference(), b.getVille(), b.getAdresse()))
            .getContent();
    }

    public List<LocataireOption> listerLocatairesActifs() {
        exigerGestionnaire();
        return utilisateurRepository
            .findByRole_NomAndActifTrueOrderByEmailAsc(ROLE_LOCATAIRE).stream()
            .map(u -> new LocataireOption(u.getId(), u.getEmail()))
            .toList();
    }

    public Page<ContratResponse> lister(StatutContrat statut, Long bienId, Pageable pageable) {
        Utilisateur courant = utilisateurCourant.get();
        String role = courant.getRole().getNom();

        Long locataireId = null;
        Long proprietaireId = null;

        if (ROLE_LOCATAIRE.equals(role)) {
            locataireId = courant.getId();
        } else if (ROLE_PROPRIETAIRE.equals(role)) {
            proprietaireId = courant.getId();
        } else if (!ROLE_GESTIONNAIRE.equals(role)) {
            throw new AccessDeniedException("Accès aux contrats non autorisé pour ce rôle.");
        }

        return contratRepository
            .findPourConsultation(statut, bienId, locataireId, proprietaireId, pageable)
            .map(this::toContratResponse);
    }

    public ContratResponse trouverParId(Long contratId) {
        Utilisateur courant = utilisateurCourant.get();
        Contrat contrat = chargerContrat(contratId);
        verifierDroitLecture(contrat, courant);
        return toContratResponse(contrat);
    }

    public List<VersionContratResponse> listerVersions(Long contratId) {
        Utilisateur courant = utilisateurCourant.get();
        Contrat contrat = chargerContrat(contratId);
        verifierDroitLecture(contrat, courant);

        return versionContratRepository.findByContrat_IdOrderByNumeroAsc(contratId).stream()
            .map(contratMapper::toVersionResponse)
            .toList();
    }

    public List<JournalAuditResponse> listerAudit(Long contratId) {
        Utilisateur courant = utilisateurCourant.get();
        Contrat contrat = chargerContrat(contratId);
        verifierDroitLecture(contrat, courant);

        return journalAuditRepository.findByContrat_IdOrderByDateActionDesc(contratId).stream()
            .map(contratMapper::toAuditResponse)
            .toList();
    }

    @Transactional
    public ContratResponse creer(ContratCreateRequest request) {
        Utilisateur gestionnaire = exigerGestionnaire();

        String reference = request.reference().trim();
        if (contratRepository.existsByReference(reference)) {
            throw new ConflitContratException("Un contrat avec la référence '" + reference + "' existe déjà.");
        }
        if (request.candidatureId() != null && contratRepository.existsByCandidatureId(request.candidatureId())) {
            throw new ConflitContratException("Cette candidature est déjà associée à un contrat.");
        }

        echeanceGenerator.validerParametres(
            request.dateDebut(),
            request.dateFin(),
            request.loyer(),
            request.charges(),
            request.jourEcheance()
        );

        Bien bien = bienRepository.findById(request.bienId())
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + request.bienId()));
        if (!bien.isActif()) {
            throw new ConflitContratException("Impossible de créer un contrat sur un bien archivé.");
        }

        Utilisateur locataire = utilisateurRepository.findById(request.locataireId())
            .orElseThrow(() -> new ResourceNotFoundException("Locataire introuvable : " + request.locataireId()));
        if (!locataire.isActif() || !ROLE_LOCATAIRE.equals(locataire.getRole().getNom())) {
            throw new IllegalArgumentException("L'utilisateur sélectionné doit être un locataire actif.");
        }

        Contrat contrat = new Contrat();
        contrat.setReference(reference);
        contrat.setBien(bien);
        contrat.setLocataire(locataire);
        contrat.setGestionnaire(gestionnaire);
        contrat.setCandidatureId(request.candidatureId());
        contrat.setStatut(StatutContrat.BROUILLON);
        contrat = contratRepository.save(contrat);

        VersionContrat version = new VersionContrat();
        version.setContrat(contrat);
        version.setNumero(1);
        version.setDateDebut(request.dateDebut());
        version.setDateFin(request.dateFin());
        version.setLoyer(request.loyer().setScale(2, RoundingMode.HALF_UP));
        version.setCharges(request.charges().setScale(2, RoundingMode.HALF_UP));
        version.setJourEcheance(request.jourEcheance());
        version.setStatut(StatutVersionContrat.VALIDEE);
        version.setDateEffet(request.dateDebut());
        version.setAuteur(gestionnaire);
        version.setMotif(
            (request.motif() == null || request.motif().isBlank())
                ? "Création initiale du contrat"
                : request.motif().trim()
        );
        version = versionContratRepository.save(version);

        enregistrerAudit(
            contrat,
            gestionnaire,
            "CREATION_CONTRAT",
            "Contrat créé en brouillon (version 1 : " + version.getDateDebut() + " au " + version.getDateFin() + ")."
        );
        publierEvenement("CONTRAT_CREE", contrat, version);

        return contratMapper.toResponse(contrat, version);
    }

    @Transactional
    public ContratResponse valider(Long contratId) {
        Utilisateur gestionnaire = exigerGestionnaire();
        Contrat contrat = chargerContratPourModification(contratId);

        transitionValidator.validerTransition(contrat.getStatut(), StatutContrat.VALIDE);
        contrat.setStatut(StatutContrat.VALIDE);
        contrat = contratRepository.save(contrat);

        VersionContrat versionCourante = chargerVersionCourante(contratId);
        enregistrerAudit(contrat, gestionnaire, "VALIDATION_CONTRAT", "Contrat validé par le gestionnaire.");
        publierEvenement("CONTRAT_VALIDE", contrat, versionCourante);

        return contratMapper.toResponse(contrat, versionCourante);
    }

    @Transactional
    public ContratResponse signer(Long contratId) {
        Utilisateur gestionnaire = exigerGestionnaire();
        Contrat contratInitial = chargerContrat(contratId);

        // Règle C1 : verrouiller le Bien en premier (ordre global constant) pour éviter les deadlocks.
        Long bienId = contratInitial.getBien().getId();
        verrouillerBien(bienId);
        Contrat contrat = chargerContratPourModification(contratId);

        transitionValidator.validerTransition(contrat.getStatut(), StatutContrat.SIGNE);
        VersionContrat versionCourante = chargerVersionCourante(contratId);

        verifierAbsenceChevauchement(
            bienId,
            versionCourante.getDateDebut(),
            versionCourante.getDateFin(),
            contratId
        );

        contrat.setStatut(StatutContrat.SIGNE);
        contrat = contratRepository.save(contrat);

        enregistrerAudit(
            contrat,
            gestionnaire,
            "SIGNATURE_CONTRAT",
            "Contrat signé (période réservée du " + versionCourante.getDateDebut()
                + " au " + versionCourante.getDateFin() + ")."
        );
        publierEvenement("CONTRAT_SIGNE", contrat, versionCourante);

        return contratMapper.toResponse(contrat, versionCourante);
    }

    @Transactional
    public OtpResponse demanderOtpActivation(Long contratId) {
        Utilisateur gestionnaire = exigerGestionnaire();
        Contrat contrat = chargerContrat(contratId);

        transitionValidator.validerTransition(contrat.getStatut(), StatutContrat.ACTIF);
        VersionContrat versionCourante = chargerVersionCourante(contratId);

        return otpService.generateOtp(gestionnaire.getId(), versionCourante.getId());
    }

    @Transactional(noRollbackFor = OtpException.class)
    public ContratResponse activer(Long contratId, OtpVerificationRequest otpRequest) {
        Utilisateur gestionnaire = exigerGestionnaire();
        Contrat contratInitial = chargerContrat(contratId);

        // Règle C1 : verrouiller le Bien avant toute vérification de chevauchement ou mutation.
        Long bienId = contratInitial.getBien().getId();
        verrouillerBien(bienId);
        Contrat contrat = chargerContratPourModification(contratId);

        transitionValidator.validerTransition(contrat.getStatut(), StatutContrat.ACTIF);
        VersionContrat versionCourante = chargerVersionCourante(contratId);

        verifierAbsenceChevauchement(
            bienId,
            versionCourante.getDateDebut(),
            versionCourante.getDateFin(),
            contratId
        );

        // Consommation atomique du challenge OTP dans la même transaction.
        OtpVerificationResult otpResult = otpService.verifyAndConsume(
            gestionnaire.getId(),
            versionCourante.getId(),
            otpRequest.challengeId(),
            otpRequest.code()
        );
        if (otpResult != OtpVerificationResult.SUCCESS) {
            throw new OtpException(messageErreurOtp(otpResult));
        }

        contrat.setStatut(StatutContrat.ACTIF);
        contrat = contratRepository.save(contrat);

        int nbEcheancesCreees = genererEcheancesSiManquantes(contrat, versionCourante);

        enregistrerAudit(
            contrat,
            gestionnaire,
            "ACTIVATION_CONTRAT",
            "Contrat activé après validation OTP (version " + versionCourante.getNumero()
                + ", " + nbEcheancesCreees + " échéance(s) générée(s))."
        );
        publierEvenement("CONTRAT_ACTIVE", contrat, versionCourante);

        return contratMapper.toResponse(contrat, versionCourante);
    }

    @Transactional
    public ContratResponse creerAvenant(Long contratId, ContratAvenantRequest request) {
        Utilisateur gestionnaire = exigerGestionnaire();
        Contrat contratInitial = chargerContrat(contratId);

        Long bienId = contratInitial.getBien().getId();
        boolean statutBloquant = chevauchementValidator.isStatutBloquant(contratInitial.getStatut());
        if (statutBloquant) {
            verrouillerBien(bienId);
        }

        Contrat contrat = chargerContratPourModification(contratId);
        if (contrat.getStatut() == StatutContrat.TERMINE
                || contrat.getStatut() == StatutContrat.RESILIE
                || contrat.getStatut() == StatutContrat.ANNULE) {
            throw new TransitionStatutInvalideException(
                "Impossible de créer un avenant sur un contrat au statut " + contrat.getStatut() + "."
            );
        }

        echeanceGenerator.validerParametres(
            request.dateDebut(),
            request.dateFin(),
            request.loyer(),
            request.charges(),
            request.jourEcheance()
        );

        if (chevauchementValidator.isStatutBloquant(contrat.getStatut())) {
            verifierAbsenceChevauchement(bienId, request.dateDebut(), request.dateFin(), contratId);
        }

        VersionContrat versionActuelle = chargerVersionCourante(contratId);
        int prochainNumero = versionContratRepository
            .findTopByContrat_IdOrderByNumeroDesc(contratId)
            .map(v -> v.getNumero() + 1)
            .orElse(1);

        versionActuelle.setStatut(StatutVersionContrat.REMPLACEE);
        versionContratRepository.saveAndFlush(versionActuelle);

        VersionContrat nouvelleVersion = new VersionContrat();
        nouvelleVersion.setContrat(contrat);
        nouvelleVersion.setNumero(prochainNumero);
        nouvelleVersion.setDateDebut(request.dateDebut());
        nouvelleVersion.setDateFin(request.dateFin());
        nouvelleVersion.setLoyer(request.loyer().setScale(2, RoundingMode.HALF_UP));
        nouvelleVersion.setCharges(request.charges().setScale(2, RoundingMode.HALF_UP));
        nouvelleVersion.setJourEcheance(request.jourEcheance());
        nouvelleVersion.setStatut(StatutVersionContrat.VALIDEE);
        nouvelleVersion.setDateEffet(request.dateEffet());
        nouvelleVersion.setAuteur(gestionnaire);
        nouvelleVersion.setMotif(request.motif().trim());
        nouvelleVersion = versionContratRepository.save(nouvelleVersion);

        if (contrat.getStatut() == StatutContrat.ACTIF) {
            ajusterEcheancesFuturesNonReglees(contrat, nouvelleVersion);
            genererEcheancesSiManquantes(contrat, nouvelleVersion);
        }

        enregistrerAudit(
            contrat,
            gestionnaire,
            "AVENANT_CONTRAT",
            "Version " + nouvelleVersion.getNumero() + " créée (effet le " + nouvelleVersion.getDateEffet()
                + ") — motif : " + nouvelleVersion.getMotif()
        );
        publierEvenement("CONTRAT_AVENANT", contrat, nouvelleVersion);

        return contratMapper.toResponse(contrat, nouvelleVersion);
    }

    @Transactional
    public ContratResponse annuler(Long contratId, String motif) {
        return changerStatutTerminal(contratId, StatutContrat.ANNULE, "ANNULATION_CONTRAT", motif);
    }

    @Transactional
    public ContratResponse terminer(Long contratId, String motif) {
        return changerStatutTerminal(contratId, StatutContrat.TERMINE, "TERMINAISON_CONTRAT", motif);
    }

    @Transactional
    public ContratResponse resilier(Long contratId, String motif) {
        return changerStatutTerminal(contratId, StatutContrat.RESILIE, "RESILIATION_CONTRAT", motif);
    }

    private ContratResponse changerStatutTerminal(
            Long contratId,
            StatutContrat cible,
            String actionAudit,
            String motif) {

        Utilisateur gestionnaire = exigerGestionnaire();
        Contrat contrat = chargerContratPourModification(contratId);

        transitionValidator.validerTransition(contrat.getStatut(), cible);
        contrat.setStatut(cible);
        contrat = contratRepository.save(contrat);

        VersionContrat versionCourante = chargerVersionCourante(contratId);
        String details = (motif == null || motif.isBlank())
            ? "Statut passé à " + cible + "."
            : "Statut passé à " + cible + " — motif : " + motif.trim();

        enregistrerAudit(contrat, gestionnaire, actionAudit, details);
        publierEvenement("CONTRAT_" + cible.name(), contrat, versionCourante);

        return contratMapper.toResponse(contrat, versionCourante);
    }

    private int genererEcheancesSiManquantes(Contrat contrat, VersionContrat version) {
        Set<String> periodesExistantes = echeanceRepository.findPeriodesByContratId(contrat.getId());
        List<EcheanceCalculee> aCreer = echeanceGenerator.genererEcheances(
            version.getDateDebut(),
            version.getDateFin(),
            version.getLoyer(),
            version.getCharges(),
            version.getJourEcheance(),
            periodesExistantes
        );

        List<Echeance> nouvelles = new ArrayList<>();
        for (EcheanceCalculee calculee : aCreer) {
            Echeance echeance = new Echeance();
            echeance.setContrat(contrat);
            echeance.setPeriode(calculee.periode());
            echeance.setDateLimite(calculee.dateLimite());
            echeance.setMontant(calculee.montant());
            nouvelles.add(echeance);
        }

        if (!nouvelles.isEmpty()) {
            echeanceRepository.saveAll(nouvelles);
        }
        return nouvelles.size();
    }

    private void ajusterEcheancesFuturesNonReglees(Contrat contrat, VersionContrat nouvelleVersion) {
        BigDecimal nouveauMontant = nouvelleVersion.getLoyer()
            .add(nouvelleVersion.getCharges())
            .setScale(2, RoundingMode.HALF_UP);

        List<Echeance> existantes = echeanceRepository.findByContrat_IdOrderByPeriodeAsc(contrat.getId());
        for (Echeance echeance : existantes) {
            boolean aDesPaiements = paiementRepository.existsByEcheance_IdAndStatutIn(
                echeance.getId(),
                STATUTS_PAIEMENT_BLOQUANTS
            );
            if (echeanceGenerator.estModifiableParAvenant(
                    echeance.getPeriode(),
                    nouvelleVersion.getDateEffet(),
                    aDesPaiements)) {
                YearMonth mois = YearMonth.parse(echeance.getPeriode());
                echeance.setMontant(nouveauMontant);
                echeance.setDateLimite(mois.atDay(nouvelleVersion.getJourEcheance()));
                echeanceRepository.save(echeance);
            }
        }
    }

    private void verifierAbsenceChevauchement(
            Long bienId,
            LocalDate dateDebut,
            LocalDate dateFin,
            Long contratExcluId) {

        List<VersionContrat> actives = versionContratRepository.findVersionsActivesPourBien(
            bienId,
            STATUTS_BLOQUANTS,
            StatutVersionContrat.VALIDEE
        );

        List<PeriodeExistante> periodes = actives.stream()
            .map(v -> new PeriodeExistante(
                v.getContrat().getId(),
                v.getContrat().getStatut(),
                v.getDateDebut(),
                v.getDateFin()
            ))
            .toList();

        chevauchementValidator.verifierAbsenceConflit(dateDebut, dateFin, contratExcluId, periodes);
    }

    private void verrouillerBien(Long bienId) {
        bienRepository.findByIdForUpdate(bienId)
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + bienId));
    }

    private Contrat chargerContrat(Long contratId) {
        return contratRepository.findById(contratId)
            .orElseThrow(() -> new ResourceNotFoundException("Contrat introuvable : " + contratId));
    }

    private Contrat chargerContratPourModification(Long contratId) {
        return contratRepository.findByIdForUpdate(contratId)
            .orElseThrow(() -> new ResourceNotFoundException("Contrat introuvable : " + contratId));
    }

    private VersionContrat chargerVersionCourante(Long contratId) {
        return versionContratRepository
            .findByContrat_IdAndStatut(contratId, StatutVersionContrat.VALIDEE)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Aucune version validée trouvée pour le contrat : " + contratId
            ));
    }

    private Utilisateur exigerGestionnaire() {
        Utilisateur courant = utilisateurCourant.get();
        if (!ROLE_GESTIONNAIRE.equals(courant.getRole().getNom())) {
            throw new AccessDeniedException("Cette opération est réservée aux gestionnaires.");
        }
        return courant;
    }

    private void verifierDroitLecture(Contrat contrat, Utilisateur courant) {
        String role = courant.getRole().getNom();
        if (ROLE_GESTIONNAIRE.equals(role)) {
            return;
        }
        if (ROLE_LOCATAIRE.equals(role) && contrat.getLocataire().getId().equals(courant.getId())) {
            return;
        }
        if (ROLE_PROPRIETAIRE.equals(role) && contrat.getBien().getProprietaire().getId().equals(courant.getId())) {
            return;
        }
        throw new AccessDeniedException("Vous n'êtes pas autorisé à consulter ce contrat.");
    }

    private ContratResponse toContratResponse(Contrat contrat) {
        VersionContrat versionCourante = versionContratRepository
            .findByContrat_IdAndStatut(contrat.getId(), StatutVersionContrat.VALIDEE)
            .orElse(null);
        return contratMapper.toResponse(contrat, versionCourante);
    }

    private void enregistrerAudit(Contrat contrat, Utilisateur auteur, String action, String details) {
        JournalAudit audit = new JournalAudit();
        audit.setContrat(contrat);
        audit.setAuteur(auteur);
        audit.setAction(action);
        audit.setDetails(details);
        journalAuditRepository.save(audit);
    }

    private void publierEvenement(String eventType, Contrat contrat, VersionContrat version) {
        outboxEventPublisher.publier(
            eventType,
            "CONTRAT",
            contrat.getId(),
            Map.of(
                "contratId", contrat.getId(),
                "reference", contrat.getReference(),
                "statut", contrat.getStatut().name(),
                "versionNumero", version.getNumero()
            )
        );
    }

    private String messageErreurOtp(OtpVerificationResult result) {
        return switch (result) {
            case EXPIRED -> "Le code OTP a expiré. Veuillez demander un nouveau code.";
            case ALREADY_USED -> "Ce code OTP a déjà été utilisé.";
            case MAX_ATTEMPTS_REACHED -> "Nombre maximal de tentatives OTP atteint.";
            case INVALID_CODE -> "Code OTP invalide.";
            case INVALID_CONTEXT -> "Challenge OTP invalide pour ce contrat ou cet utilisateur.";
            case SUCCESS -> "OTP valide.";
        };
    }
}