package ma.ensaj.proptech.service.archivage;

/** Codes stables et messages publics : aucun identifiant ou détail de dossier. */
public record MotifArchivage(DependanceArchivage dependance, Code code, String message) {
    public enum Code { DEPENDANCE_BLOQUANTE, CONTROLE_INDISPONIBLE }

    public static MotifArchivage bloquant(DependanceArchivage dependance) {
        return new MotifArchivage(dependance, Code.DEPENDANCE_BLOQUANTE, dependance.messageBlocage());
    }

    public static MotifArchivage indisponible(DependanceArchivage dependance) {
        return new MotifArchivage(dependance, Code.CONTROLE_INDISPONIBLE,
            "Le contrôle " + dependance.name() + " est indisponible");
    }
}
