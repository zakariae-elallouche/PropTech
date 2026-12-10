package ma.ensaj.proptech.service.archivage;

/** Chaque domaine est obligatoire, même si son module n'est pas encore intégré. */
public enum DependanceArchivage {
    CONTRATS("Un contrat ou une obligation contractuelle empêche l'archivage"),
    ANNONCES("Une annonce publiée doit être désactivée avant l'archivage"),
    VISITES("Une visite en cours empêche l'archivage"),
    CANDIDATURES("Une candidature non clôturée empêche l'archivage"),
    INCIDENTS("Un incident non clôturé empêche l'archivage"),
    INTERVENTIONS("Une intervention non terminée empêche l'archivage");

    private final String message;

    DependanceArchivage(String message) {
        this.message = message;
    }

    public String messageBlocage() {
        return message;
    }
}
