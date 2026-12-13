package ma.ensaj.proptech.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.PaiementCreateRequest;
import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.EcheanceResponse;
import ma.ensaj.proptech.dto.response.PaiementResponse;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.JournalAudit;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.PaiementInvalideException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.mapper.PaiementMapper;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.EcheanceRepository;
import ma.ensaj.proptech.repository.jpa.JournalAuditRepository;
import ma.ensaj.proptech.repository.jpa.PaiementRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.service.PaiementSoldeCalculator.PaiementExistant;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaiementService implements PaiementCallbackHandler {

    private static final String ROLE_GESTIONNAIRE = "GESTIONNAIRE";
    private static final String ROLE_PROPRIETAIRE = "PROPRIETAIRE";
    private static final String ROLE_LOCATAIRE = "LOCATAIRE";

    private final EcheanceRepository echeanceRepository;
    private final PaiementRepository paiementRepository;
    private final ContratRepository contratRepository;
    private final JournalAuditRepository journalAuditRepository;
    private final PaiementSoldeCalculator soldeCalculator;
    private final PaiementMapper paiementMapper;
    private final UtilisateurCourant utilisateurCourant;
    private final OutboxEventPublisher outboxEventPublisher;

    public Page<EcheanceResponse> listerEcheances(Long contratId, Pageable pageable) {
        Utilisateur courant = utilisateurCourant.get();
        String role = courant.getRole().getNom();

        Long locataireId = null;
        Long proprietaireId = null;

        if (ROLE_LOCATAIRE.equals(role)) {
            locataireId = courant.getId();
        } else if (ROLE_PROPRIETAIRE.equals(role)) {
            proprietaireId = courant.getId();
        } else if (!ROLE_GESTIONNAIRE.equals(role)) {
            throw new AccessDeniedException("Accès aux échéances non autorisé pour ce rôle.");
        }

        LocalDate aujourdHui = LocalDate.now();
        return echeanceRepository
            .findPourConsultation(contratId, locataireId, proprietaireId, pageable)
            .map(e -> toEcheanceResponse(e, aujourdHui));
    }

    public List<EcheanceResponse> listerParContrat(Long contratId) {
        Utilisateur courant = utilisateurCourant.get();
        Contrat contrat = contratRepository.findById(contratId)
            .orElseThrow(() -> new ResourceNotFoundException("Contrat introuvable : " + contratId));
        verifierDroitLecture(contrat, courant);

        LocalDate aujourdHui = LocalDate.now();
        return echeanceRepository.findByContrat_IdOrderByPeriodeAsc(contratId).stream()
            .map(e -> toEcheanceResponse(e, aujourdHui))
            .toList();
    }

    public EcheanceResponse trouverEcheanceParId(Long echeanceId) {
        Utilisateur courant = utilisateurCourant.get();
        Echeance echeance = echeanceRepository.findById(echeanceId)
            .orElseThrow(() -> new ResourceNotFoundException("Échéance introuvable : " + echeanceId));
        verifierDroitLecture(echeance.getContrat(), courant);

        return toEcheanceResponse(echeance, LocalDate.now());
    }

    @Transactional
    public PaiementResponse declarerPaiement(Long echeanceId, PaiementCreateRequest request) {
        exigerGestionnaire();

        // Règle C3 : verrouiller l'échéance avant de contrôler le solde.
        Echeance echeance = verrouillerEcheance(echeanceId);

        String referenceExterne = normaliserTexteOptionnel(request.referenceExterne());
        if (referenceExterne != null && paiementRepository.existsByReferenceExterne(referenceExterne)) {
            throw new PaiementInvalideException(
                "Un paiement avec la référence externe '" + referenceExterne + "' existe déjà."
            );
        }

        BigDecimal montant = request.montant().setScale(2, RoundingMode.HALF_UP);
        BigDecimal soldeRestant = calculerSoldeRestant(echeance);
        soldeCalculator.validerMontantPaiement(montant, soldeRestant);

        Paiement paiement = new Paiement();
        paiement.setEcheance(echeance);
        paiement.setMontant(montant);
        paiement.setStatut(StatutPaiement.DECLARE);
        paiement.setReferenceExterne(referenceExterne);
        paiement.setModePaiement(normaliserTexteOptionnel(request.modePaiement()));
        paiement.setMotif(normaliserTexteOptionnel(request.motif()));
        paiement = paiementRepository.save(paiement);

        publierEvenement("PAIEMENT_DECLARE", paiement);
        return paiementMapper.toPaiementResponse(paiement);
    }

    @Transactional
    public PaiementResponse confirmerPaiement(Long paiementId) {
        Utilisateur gestionnaire = exigerGestionnaire();

        Paiement paiementInitial = paiementRepository.findById(paiementId)
            .orElseThrow(() -> new ResourceNotFoundException("Paiement introuvable : " + paiementId));

        // Ordre global constant (C3) : verrouiller l'échéance AVANT le paiement.
        Echeance echeance = verrouillerEcheance(paiementInitial.getEcheance().getId());
        Paiement paiement = paiementRepository.findByIdForUpdate(paiementId)
            .orElseThrow(() -> new ResourceNotFoundException("Paiement introuvable : " + paiementId));

        if (!soldeCalculator.doitConfirmer(paiement.getStatut())) {
            // Déjà CONFIRME : traitement idempotent.
            return paiementMapper.toPaiementResponse(paiement);
        }

        BigDecimal soldeRestant = calculerSoldeRestant(echeance);
        soldeCalculator.validerMontantPaiement(paiement.getMontant(), soldeRestant);

        paiement.setStatut(StatutPaiement.CONFIRME);
        paiement.setDateConfirmation(LocalDateTime.now(ZoneOffset.UTC));
        paiement = paiementRepository.save(paiement);

        enregistrerAuditPaiement(
            echeance.getContrat(),
            gestionnaire,
            "CONFIRMATION_PAIEMENT",
            "Paiement #" + paiement.getId() + " de " + paiement.getMontant()
                + " confirmé sur l'échéance " + echeance.getPeriode() + "."
        );
        publierEvenement("PAIEMENT_CONFIRME", paiement);

        return paiementMapper.toPaiementResponse(paiement);
    }

    @Transactional
    public PaiementResponse refuserPaiement(Long paiementId, String motif) {
        exigerGestionnaire();

        Paiement paiementInitial = paiementRepository.findById(paiementId)
            .orElseThrow(() -> new ResourceNotFoundException("Paiement introuvable : " + paiementId));

        verrouillerEcheance(paiementInitial.getEcheance().getId());
        Paiement paiement = paiementRepository.findByIdForUpdate(paiementId)
            .orElseThrow(() -> new ResourceNotFoundException("Paiement introuvable : " + paiementId));

        if (paiement.getStatut() == StatutPaiement.CONFIRME) {
            throw new PaiementInvalideException("Impossible de refuser un paiement déjà confirmé.");
        }
        if (paiement.getStatut() == StatutPaiement.REFUSE) {
            return paiementMapper.toPaiementResponse(paiement);
        }

        paiement.setStatut(StatutPaiement.REFUSE);
        String motifNettoye = normaliserTexteOptionnel(motif);
        if (motifNettoye != null) {
            paiement.setMotif(motifNettoye);
        }
        paiement = paiementRepository.save(paiement);

        publierEvenement("PAIEMENT_REFUSE", paiement);
        return paiementMapper.toPaiementResponse(paiement);
    }

    @Override
    @Transactional
    public PaymentCallbackResponse traiterCallback(PaymentCallbackRequest request) {
        if (request.statut() != StatutPaiement.CONFIRME && request.statut() != StatutPaiement.REFUSE) {
            throw new PaiementInvalideException(
                "Un callback prestataire ne peut transmettre que le statut CONFIRME ou REFUSE."
            );
        }

        // Règle C3 + S3 : verrouiller l'échéance puis vérifier unicité, montant et idempotence.
        Echeance echeance = verrouillerEcheance(request.echeanceId());

        String referenceExterne = request.referenceExterne().trim();
        BigDecimal montantRecu = request.montant().setScale(2, RoundingMode.HALF_UP);
        String motif = normaliserTexteOptionnel(request.motif());

        Paiement existant = paiementRepository.findByReferenceExterne(referenceExterne).orElse(null);

        if (existant != null) {
            if (!existant.getEcheance().getId().equals(echeance.getId())) {
                throw new PaiementInvalideException(
                    "La référence externe '" + referenceExterne + "' est déjà associée à une autre échéance."
                );
            }
            if (existant.getMontant().compareTo(montantRecu) != 0) {
                throw new PaiementInvalideException(
                    "Montant du callback (" + montantRecu + ") différent du paiement enregistré ("
                        + existant.getMontant() + ")."
                );
            }

            if (existant.getStatut() == request.statut()) {
                return new PaymentCallbackResponse(
                    referenceExterne,
                    existant.getStatut(),
                    true,
                    "Notification déjà traitée de façon idempotente."
                );
            }

            if (existant.getStatut() == StatutPaiement.DECLARE) {
                if (request.statut() == StatutPaiement.CONFIRME) {
                    BigDecimal soldeRestant = calculerSoldeRestant(echeance);
                    soldeCalculator.validerMontantPaiement(montantRecu, soldeRestant);
                    existant.setStatut(StatutPaiement.CONFIRME);
                    existant.setDateConfirmation(LocalDateTime.now(ZoneOffset.UTC));
                    if (motif != null) {
                        existant.setMotif(motif);
                    }
                    paiementRepository.save(existant);
                    publierEvenement("PAIEMENT_CONFIRME", existant);
                    return new PaymentCallbackResponse(
                        referenceExterne,
                        StatutPaiement.CONFIRME,
                        false,
                        "Paiement déclaré confirmé via callback."
                    );
                } else {
                    existant.setStatut(StatutPaiement.REFUSE);
                    if (motif != null) {
                        existant.setMotif(motif);
                    }
                    paiementRepository.save(existant);
                    publierEvenement("PAIEMENT_REFUSE", existant);
                    return new PaymentCallbackResponse(
                        referenceExterne,
                        StatutPaiement.REFUSE,
                        false,
                        "Paiement déclaré refusé via callback."
                    );
                }
            }

            throw new PaiementInvalideException(
                "Transition incohérente pour la référence '" + referenceExterne
                    + "' : " + existant.getStatut() + " -> " + request.statut() + "."
            );
        }

        // Aucun paiement préalable : création directe depuis le callback authentifié.
        if (request.statut() == StatutPaiement.CONFIRME) {
            BigDecimal soldeRestant = calculerSoldeRestant(echeance);
            soldeCalculator.validerMontantPaiement(montantRecu, soldeRestant);
        }

        Paiement nouveau = new Paiement();
        nouveau.setEcheance(echeance);
        nouveau.setMontant(montantRecu);
        nouveau.setStatut(request.statut());
        nouveau.setReferenceExterne(referenceExterne);
        nouveau.setModePaiement("SIMULATEUR");
        nouveau.setMotif(motif);
        if (request.statut() == StatutPaiement.CONFIRME) {
            nouveau.setDateConfirmation(LocalDateTime.now(ZoneOffset.UTC));
        }
        nouveau = paiementRepository.save(nouveau);

        publierEvenement(
            request.statut() == StatutPaiement.CONFIRME ? "PAIEMENT_CONFIRME" : "PAIEMENT_REFUSE",
            nouveau
        );

        String message = (request.statut() == StatutPaiement.CONFIRME)
            ? "Paiement confirmé."
            : "Paiement refusé enregistré.";
        return new PaymentCallbackResponse(referenceExterne, nouveau.getStatut(), false, message);
    }

    private Echeance verrouillerEcheance(Long echeanceId) {
        return echeanceRepository.findByIdForUpdate(echeanceId)
            .orElseThrow(() -> new ResourceNotFoundException("Échéance introuvable : " + echeanceId));
    }

    private BigDecimal calculerSoldeRestant(Echeance echeance) {
        List<PaiementExistant> existants = paiementRepository
            .findByEcheance_IdOrderByDateVersementAsc(echeance.getId()).stream()
            .map(p -> new PaiementExistant(p.getMontant(), p.getStatut()))
            .toList();
        return soldeCalculator.calculerSoldeRestant(echeance.getMontant(), existants);
    }

    private EcheanceResponse toEcheanceResponse(Echeance echeance, LocalDate dateReference) {
        List<Paiement> paiements = paiementRepository.findByEcheance_IdOrderByDateVersementAsc(echeance.getId());
        return paiementMapper.toEcheanceResponse(echeance, paiements, dateReference);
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
        throw new AccessDeniedException("Vous n'êtes pas autorisé à consulter cette échéance.");
    }

    private void enregistrerAuditPaiement(Contrat contrat, Utilisateur auteur, String action, String details) {
        JournalAudit audit = new JournalAudit();
        audit.setContrat(contrat);
        audit.setAuteur(auteur);
        audit.setAction(action);
        audit.setDetails(details);
        journalAuditRepository.save(audit);
    }

    private void publierEvenement(String eventType, Paiement paiement) {
        outboxEventPublisher.publier(
            eventType,
            "PAIEMENT",
            paiement.getId(),
            Map.of(
                "paiementId", paiement.getId(),
                "echeanceId", paiement.getEcheance().getId(),
                "montant", paiement.getMontant().toPlainString(),
                "statut", paiement.getStatut().name()
            )
        );
    }

    private String normaliserTexteOptionnel(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        return valeur.trim();
    }
}