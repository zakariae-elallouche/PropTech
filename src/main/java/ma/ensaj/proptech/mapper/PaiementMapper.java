package ma.ensaj.proptech.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.EcheanceResponse;
import ma.ensaj.proptech.dto.response.PaiementResponse;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.service.PaiementSoldeCalculator;
import ma.ensaj.proptech.service.PaiementSoldeCalculator.PaiementExistant;

@Component
@RequiredArgsConstructor
public class PaiementMapper {

    private final PaiementSoldeCalculator soldeCalculator;

    public PaiementResponse toPaiementResponse(Paiement paiement) {
        return new PaiementResponse(
            paiement.getId(),
            paiement.getEcheance().getId(),
            paiement.getMontant(),
            paiement.getStatut(),
            paiement.getReferenceExterne(),
            paiement.getModePaiement(),
            paiement.getMotif(),
            paiement.getDateVersement(),
            paiement.getDateConfirmation()
        );
    }

    public EcheanceResponse toEcheanceResponse(
            Echeance echeance,
            List<Paiement> paiements,
            LocalDate dateReference) {

        List<Paiement> listePaiements = (paiements == null) ? List.of() : paiements;

        List<PaiementExistant> existants = listePaiements.stream()
            .map(p -> new PaiementExistant(p.getMontant(), p.getStatut()))
            .toList();

        BigDecimal totalConfirme = soldeCalculator.calculerTotalConfirme(existants);
        BigDecimal soldeRestant = soldeCalculator.calculerSoldeRestant(echeance.getMontant(), existants);
        boolean soldee = soldeCalculator.estSoldee(echeance.getMontant(), existants);
        boolean enRetard = soldeCalculator.estEnRetard(
            echeance.getDateLimite(),
            echeance.getMontant(),
            existants,
            dateReference
        );

        List<PaiementResponse> paiementsResponses = listePaiements.stream()
            .map(this::toPaiementResponse)
            .toList();

        return new EcheanceResponse(
            echeance.getId(),
            echeance.getContrat().getId(),
            echeance.getContrat().getReference(),
            echeance.getPeriode(),
            echeance.getMontant(),
            echeance.getDateLimite(),
            totalConfirme,
            soldeRestant,
            soldee,
            enRetard,
            paiementsResponses
        );
    }
}