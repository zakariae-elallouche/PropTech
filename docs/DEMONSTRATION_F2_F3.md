# Démonstration locale F2/F3

Depuis PowerShell, ouvrir le lanceur local qui charge les secrets DPAPI du compte Windows. Pour les PDF, choisir un répertoire privé, dédié, hors du projet et hors des ressources statiques. Le répertoire racine doit exister et être accessible uniquement aux comptes Windows autorisés.

~~~powershell
$env:PROPTECH_DOCUMENTS_RACINE = Join-Path $env:LOCALAPPDATA 'PropTech-local\documents-prives'
New-Item -ItemType Directory -Force -Path $env:PROPTECH_DOCUMENTS_RACINE | Out-Null
$env:SPRING_FLYWAY_ENABLED = 'false'
& "$env:USERPROFILE\.codex\visualizations\2026\11\30\01a22e52-edfd-7d53-9f83-00915070ac37\PropTech-local.ps1" -Demarrer
~~~

Utiliser ce lanceur avec le schéma local déjà migré et le port 8081 libre. L’instance en cours peut être utilisée directement.

1. Ouvrir [la connexion](http://localhost:8081/login) avec le compte AGENT de démonstration. Sur le [tableau de bord](http://localhost:8081/dashboard), les totaux proviennent des dossiers accessibles à cet agent.
2. Consulter [Mes annonces](http://localhost:8081/annonces/mes-annonces). Conserver le [brouillon 13](http://localhost:8081/annonces/13). Pour une démonstration de publication, utiliser une autre annonce complète sur un bien disponible.
3. Ajouter un créneau futur dans le [Smart Calendar](http://localhost:8081/creneaux-agents).
4. Avec un compte CANDIDAT actif dans une autre session de navigateur, ouvrir le [catalogue](http://localhost:8081/annonces/catalogue). Choisir une offre publiée et une date de visite. Réserver une partie de la plage affichée.
5. Dans [Mes visites](http://localhost:8081/visites), confirmer avec l’agent. Vérifier la disparition de cet intervalle libre côté candidat. Les actions d’annulation et de résultat dépendent de l’heure et du statut.
6. Déposer une candidature comme candidat, ouvrir la fiche, joindre un PDF de test sans données personnelles. Ouvrir le [pipeline](http://localhost:8081/candidatures) comme agent, mettre le dossier en étude, puis accepter ou refuser. Le formulaire sous la carte permet aussi de décider au clavier.

**Dépendance de démonstration.** Les écritures de visites et de candidatures renvoient 503 tant que la table Outbox commune est absente. Le dépôt d’un PDF exige aussi le stockage privé. Les lectures restent utilisables. Faire valider le contrat et la migration par les membres 1 et 4 avant un essai complet.

**Pour la soutenance.** Les contrôleurs MVC préparent les vues Thymeleaf. Les contrôleurs REST renvoient les DTO en JSON. Les deux passent par le même service. Le service vérifie le rôle et les droits sur la ressource, applique les règles métier et appelle les repositories JPA. Oracle conserve les données et arbitre les transactions concurrentes. L’événement Outbox est inséré dans la même transaction métier. Le worker du membre 4 pourra ensuite le traiter.

## Intégration du mapping Oracle

OracleBooleanConverter applique le mapping numérique des booléens JPA aux colonnes Oracle NUMBER(1). Le test UtilisateurBooleanMappingTest vérifie la lecture et l’écriture de l’attribut actif. Ce correctif commun reste à valider avec le Membre 1 lors de l’intégration, notamment pour éviter deux convertisseurs automatiques sur les mêmes attributs.
