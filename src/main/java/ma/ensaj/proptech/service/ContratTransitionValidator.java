package ma.ensaj.proptech.service;

import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.exception.TransitionStatutInvalideException;

@Component
public class ContratTransitionValidator {

    private static final Map<StatutContrat, Set<StatutContrat>> TRANSITIONS_AUTORISEES = Map.of(
        StatutContrat.BROUILLON, Set.of(StatutContrat.VALIDE, StatutContrat.ANNULE),
        StatutContrat.VALIDE,    Set.of(StatutContrat.SIGNE, StatutContrat.ANNULE),
        StatutContrat.SIGNE,     Set.of(StatutContrat.ACTIF, StatutContrat.ANNULE),
        StatutContrat.ACTIF,     Set.of(StatutContrat.TERMINE, StatutContrat.RESILIE),
        StatutContrat.TERMINE,   Set.of(),
        StatutContrat.RESILIE,   Set.of(),
        StatutContrat.ANNULE,    Set.of()
    );

    public boolean isTransitionAutorisee(StatutContrat statutActuel, StatutContrat nouveauStatut) {
        if (statutActuel == null || nouveauStatut == null) {
            return false;
        }
        return TRANSITIONS_AUTORISEES
                .getOrDefault(statutActuel, Set.of())
                .contains(nouveauStatut);
    }

    public void validerTransition(StatutContrat statutActuel, StatutContrat nouveauStatut) {
        if (!isTransitionAutorisee(statutActuel, nouveauStatut)) {
            throw new TransitionStatutInvalideException(
                "Transition de statut interdite : " + statutActuel + " -> " + nouveauStatut
            );
        }
    }
}