package ma.ensaj.proptech.service;

import java.time.LocalDate;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.IndicateursResponse;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.repository.jpa.ReportingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static ma.ensaj.proptech.service.MaintenanceAcces.GESTIONNAIRE;

/**
 * F7 : tableaux de bord proprietaire et gestionnaire.
 *
 * - PROPRIETAIRE : uniquement les donnees de ses propres biens ;
 * - GESTIONNAIRE : vue consolidee de tous les biens actifs.
 * Le role est lu en base a chaque appel, jamais depuis le client.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportingService {

    public static final String PROPRIETAIRE = "PROPRIETAIRE";

    private final MaintenanceAcces acces;
    private final ReportingRepository repository;
    private final ReportingCalculator calculateur;


    // Periode par defaut : l'annee en cours
    public IndicateursResponse indicateurs(
            String email, LocalDate debut, LocalDate fin) {

        Utilisateur utilisateur =
            acces.exigerRole(email, PROPRIETAIRE, GESTIONNAIRE);

        Long proprietaireId =
            PROPRIETAIRE.equals(utilisateur.getRole().getNom())
                ? utilisateur.getId()
                : null;

        LocalDate aujourdhui = LocalDate.now();
        LocalDate d = debut != null
            ? debut : LocalDate.of(aujourdhui.getYear(), 1, 1);
        LocalDate f = fin != null
            ? fin : LocalDate.of(aujourdhui.getYear(), 12, 31);

        if (d.isAfter(f)) {
            throw new IllegalArgumentException(
                "La date de debut doit preceder la date de fin");
        }

        return calculateur.calculer(
            repository.biens(proprietaireId),
            repository.echeances(proprietaireId, d, f),
            repository.paiements(proprietaireId, d, f),
            repository.paiementsConfirmes(proprietaireId, d, f),
            repository.biensOccupes(proprietaireId, d, f),
            repository.interventions(proprietaireId),
            d, f, aujourdhui);
    }
}
