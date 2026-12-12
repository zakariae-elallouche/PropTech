# Démonstration locale F2/F3

Préparer les variables d’environnement du projet via le lanceur sécurisé de votre poste. Utiliser un schéma de développement dédié, vérifier les migrations disponibles et sauvegarder la base avant de lancer Flyway. Pour les photos, suivre [le guide des galeries](PHOTOS_SIGNATURE.md). Adapter le port si nécessaire.

~~~powershell
$env:SERVER_PORT = '8081'
$env:PROPTECH_DOCUMENTS_RACINE = Join-Path $env:LOCALAPPDATA 'PropTech-local\documents-prives'
New-Item -ItemType Directory -Force -Path $env:PROPTECH_DOCUMENTS_RACINE | Out-Null
$env:SPRING_FLYWAY_ENABLED = 'true'
.\mvnw.cmd spring-boot:run
~~~

Pour les étapes de visite et de candidature, attendre la disponibilité du journal [Outbox](PROPOSITION_OUTBOX_F3.md).

1. Ouvrir [la connexion](http://localhost:8081/login) avec le compte AGENT de démonstration. Sur le [tableau de bord](http://localhost:8081/dashboard), les totaux proviennent des dossiers accessibles à cet agent.
2. Consulter [Mes annonces](http://localhost:8081/annonces/mes-annonces). Pour une démonstration de publication, créer une annonce de test complète sur un bien disponible.
3. Ajouter un créneau futur dans le [Smart Calendar](http://localhost:8081/creneaux-agents).
4. Avec un compte CANDIDAT actif dans une autre session de navigateur, ouvrir le [catalogue](http://localhost:8081/annonces/catalogue). Choisir une offre publiée et une date de visite. Réserver une partie de la plage affichée.
5. Dans [Mes visites](http://localhost:8081/visites), confirmer avec l’agent. Vérifier la disparition de cet intervalle libre côté candidat. Les actions d’annulation et de résultat dépendent de l’heure et du statut.
6. Déposer une candidature comme candidat, ouvrir la fiche, joindre un PDF de test sans données personnelles. Ouvrir le [pipeline](http://localhost:8081/candidatures) comme agent, mettre le dossier en étude, puis accepter ou refuser. Le formulaire sous la carte permet aussi de décider au clavier.

**Dépendance de démonstration.** Les écritures de visites et de candidatures renvoient 503 tant que la table Outbox commune est absente. Le dépôt d’un PDF exige aussi le stockage privé. Les lectures restent utilisables. Faire valider le contrat et la migration par les membres 1 et 4 avant un essai complet.

**Pour la soutenance.** Les contrôleurs MVC préparent les vues Thymeleaf. Les contrôleurs REST renvoient les DTO en JSON. Les deux passent par le même service. Le service vérifie le rôle et les droits sur la ressource, applique les règles métier et appelle les repositories JPA. Oracle conserve les données et arbitre les transactions concurrentes. L’événement Outbox est inséré dans la même transaction métier. Le worker du membre 4 pourra ensuite le traiter.

## Intégration du mapping Oracle

OracleBooleanConverter applique le mapping numérique des booléens JPA aux colonnes Oracle NUMBER(1). Le test UtilisateurBooleanMappingTest vérifie la lecture et l’écriture de l’attribut actif. Ce correctif commun reste à valider avec le Membre 1 lors de l’intégration, notamment pour éviter deux convertisseurs automatiques sur les mêmes attributs.

Pour les photos, vérifier la migration V7 et suivre [le guide des galeries](PHOTOS_SIGNATURE.md).
