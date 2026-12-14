package ma.ensaj.proptech.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.exception.ConflitContratException;

@Component
public class ContratChevauchementValidator {

    private static final Set<StatutContrat> STATUTS_BLOQUANTS = Set.of(
        StatutContrat.SIGNE,
        StatutContrat.ACTIF
    );

    public record PeriodeExistante(
        Long contratId,
        StatutContrat statut,
        LocalDate dateDebut,
        LocalDate dateFin
    ) {}

    public boolean isStatutBloquant(StatutContrat statut) {
        return statut != null && STATUTS_BLOQUANTS.contains(statut);
    }

    public void validerPeriode(LocalDate dateDebut, LocalDate dateFin) {
        if (dateDebut == null || dateFin == null) {
            throw new IllegalArgumentException("Les dates de début et de fin sont obligatoires.");
        }
        if (!dateDebut.isBefore(dateFin)) {
            throw new IllegalArgumentException("La date de début doit être strictement antérieure à la date de fin.");
        }
    }

    public boolean seChevauchent(LocalDate debutA, LocalDate finA, LocalDate debutB, LocalDate finB) {
        validerPeriode(debutA, finA);
        validerPeriode(debutB, finB);
        return !debutA.isAfter(finB) && !finA.isBefore(debutB);
    }

    public void verifierAbsenceConflit(
            LocalDate nouvelleDateDebut,
            LocalDate nouvelleDateFin,
            Long contratExcluId,
            List<PeriodeExistante> periodesExistantes) {

        validerPeriode(nouvelleDateDebut, nouvelleDateFin);

        if (periodesExistantes == null || periodesExistantes.isEmpty()) {
            return;
        }

        for (PeriodeExistante existante : periodesExistantes) {
            if (contratExcluId != null && contratExcluId.equals(existante.contratId())) {
                continue;
            }
            if (!isStatutBloquant(existante.statut())) {
                continue;
            }
            if (seChevauchent(nouvelleDateDebut, nouvelleDateFin, existante.dateDebut(), existante.dateFin())) {
                throw new ConflitContratException(
                    "Chevauchement détecté avec le contrat #" + existante.contratId()
                        + " (" + existante.dateDebut() + " au " + existante.dateFin() + ")."
                );
            }
        }
    }
}