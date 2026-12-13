# Outbox Oracle — proposition à valider avec les membres 1 et 4

Cette proposition est hors du répertoire Flyway. Le groupe choisira le numéro et le propriétaire de la migration.

## Transaction du producteur
Le service F3 écrit la visite ou la candidature et insère son événement sur la même connexion transactionnelle Oracle. L’identifiant UUID est créé une fois pour cet événement. L’échec de l’insertion annule toute la transition. Aucun appel Mongo ni envoi réseau dans cette transaction. Si la table est absente, la commande métier doit échouer sans changement persistant.

## Proposition SQL
~~~sql
CREATE TABLE outbox_events (
    id VARCHAR2(36 CHAR) PRIMARY KEY,
    type_evenement VARCHAR2(80 CHAR) NOT NULL,
    type_agregat VARCHAR2(32 CHAR) NOT NULL,
    agregat_id NUMBER(19) NOT NULL,
    payload CLOB NOT NULL CHECK (payload IS JSON),
    cree_le TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    statut VARCHAR2(16 CHAR) DEFAULT 'PENDING' NOT NULL
        CHECK (statut IN ('PENDING','PROCESSING','DONE','FAILED')),
    tentatives NUMBER(10) DEFAULT 0 NOT NULL CHECK (tentatives >= 0),
    prochaine_reprise TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
    bail_jusqua TIMESTAMP WITH TIME ZONE,
    jeton_bail VARCHAR2(36 CHAR)
);
CREATE INDEX ix_outbox_reprise ON outbox_events(statut, prochaine_reprise, bail_jusqua);
~~~

## Contrat de projection proposé
Le JSON versionné contient schemaVersion, annonceId, ancienStatut et nouveauStatut. La ligne porte le type, l’identité de l’agrégat et l’identifiant d’événement. Aucune adresse e-mail, pièce justificative, clé de stockage ou note privée dans le payload. Le worker du Membre 4 réserve sous bail et traite les doublons grâce à l’UUID. Pour une projection de l’état courant, relire l’état source ou convenir d’un ordre par agrégat avant activation. Les deux membres doivent valider noms, schéma JSON, reprise, contraintes et stratégie d’ordre avant application.
