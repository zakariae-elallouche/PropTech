package ma.ensaj.proptech.service.archivage;

/**
 * Contrat à implémenter par chaque module avec ses véritables repositories Oracle.
 * Appelé dans la transaction d'archivage, après verrouillage du bien.
 * Lecture seule : ni mutation, ni verrou de dépendance, ni transaction REQUIRES_NEW.
 * Une impossibilité de vérifier doit lever une exception, jamais retourner false.
 */
public interface BienArchiveGuard {
    DependanceArchivage dependance();

    boolean estBloquant(Long bienId);
}
