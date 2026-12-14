# Contrat des endpoints migrés

Le périmètre couvre la gestion des annonces, le catalogue filtré et les créneaux personnels.

## Identité et droits
API : Bearer JWT, chaîne officielle `/api/**`. MVC : session Spring Security et CSRF.
Le rôle AGENT et l'activité sont relus dans Oracle, indépendamment des rôles du jeton.
Une session OIDC est résolue par issuer/subject, pas par rapprochement d'email.
Un brouillon est accessible uniquement à son agent créateur, encore affecté au bien.
La création/changement de bien exige un bien actif explicitement affecté à cet agent.
Pas de droit implicite du gestionnaire ou d'un autre agent.
Les créneaux sont personnels à l'agent authentifié.

## REST
| Méthode | Route | Succès | Description |
|---|---|---|---|
| GET | /api/annonces?page=0&taille=20 | 200 | Mes brouillons autorisés |
| GET | /api/annonces/mes-annonces?statut=PUBLIEE | 200 | Annonces du créateur avec affectation active, par statut |
| GET | /api/annonces/catalogue | 200 | Locations publiées et disponibles, filtres combinables |
| POST | /api/annonces/{id}/desactiver | 200 | Sans corps. Renvoie la même annonce au statut DESACTIVEE |
| GET | /api/annonces/{id} | 200 | Ma fiche autorisée, y compris après publication |
| POST | /api/annonces | 201 + Location | Créer un brouillon |
| POST | /api/annonces/{id}/publier | 200 | Publier le brouillon, sans corps ; renvoie le même id et le statut PUBLIEE |
| PUT | /api/annonces/{id} | 200 | Remplacer les champs éditables d'un brouillon |
| GET | /api/creneaux-agents/periode?debut=2027-01-04T00:00&fin=2027-01-11T00:00 | 200 | Tableau de mes créneaux recoupant la période |
| GET | /api/creneaux-agents?page=0&taille=20 | 200 | Mes créneaux |
| POST | /api/creneaux-agents | 201 | Ajouter un créneau sans chevauchement |

DTO annonce : bienId positif obligatoire, titre non blanc <=255 (espaces extérieurs
retirés), conditions facultatives <=10000, loyer facultatif strictement positif,
charges facultatives >=0 ; montants <=10 chiffres entiers et 2 décimales ; dateDisponibilite
facultative au format ISO date. Les nulls restent autorisés pour un brouillon incomplet.
PUT remplace aussi les champs facultatifs absents par null. Aucun agent/id/statut n'est
modifiable via ce DTO. MVC ignore les champs non autorisés ; le comportement de rejet
des propriétés JSON inconnues dépend du convertisseur officiel, sans pouvoir les binder.

DTO créneau : debut et fin obligatoires ISO date-time local, debut < fin.
Intervalles horaires semi-ouverts [début, fin) : 10–11 et 11–12 sont adjacents, non conflictuels.
Pas de règle future-only inventée : le membre doit décider l'édition des créneaux passés.

Réponse annonce : id, titre, conditions, loyer, charges, dateDisponibilite, statut,
bien {id, reference, adresse, ville, type, surface}, completude (0..6).
Réponse créneau : id, debut, fin. Pas d'entité JPA, email, hash, auteur de document,
chemin privé ou clé de stockage dans ces réponses.

Pagination : content[], page, size, totalElements, totalPages. Page >=0 ; taille 1..100.
Ordre stable : annonces id décroissant ; créneaux debut puis id croissants.
Pagination par page retenue pour ces listes internes conformément à la migration validée.
Pas de changement du versionnement des routes du socle existant.

Erreurs contrôleurs au format ProblemDetail RFC 9457 : 400 saisie/pagination,
403 rôle/compte, 404 ressource inexistante ou hors périmètre, 409 conflit de créneau
ou conflit de persistance. Les erreurs d'authentification sont traitées par les filtres
officiels (401 pour l'API), non refondus ici. Ne pas dépendre d'une forme ProblemDetail
pour les réponses émises directement par ces filtres.

POST annonce n'a pas de clé d'idempotence : pas de retry automatique après timeout.
PUT est idempotent sur les champs ; répéter un POST de créneau déjà créé renvoie 409.
Un mécanisme général de clés d'idempotence et OpenAPI/springdoc sont des travaux communs
à coordonner, pas une nouvelle dépendance ajoutée silencieusement.

## MVC
/annonces et /annonces/mes-brouillons : liste personnelle paginée.
/annonces/nouveau, /annonces/{id}, /annonces/{id}/modifier : parcours récupéré.
POST /annonces et /annonces/{id}/modifier : sauvegarde avec CSRF natif Spring Security.
/creneaux-agents GET/POST : liste et création. Aucune modification par GET.
Le sélecteur de biens est paginé par 100 ; changer de page recharge le formulaire,
ce qui est indiqué sur les liens. Le service revalide toujours le bien envoyé.
Le prototype brouillon-demo.html est conservé sans route métier : il n'enregistre rien.

## Publication
Le POST MVC `/annonces/{id}/publier` exige le jeton CSRF et redirige vers la fiche.
Le POST REST exige un JWT. Un compte hors rôle reçoit 403 ; une annonce hors périmètre, 404.
Un brouillon incomplet, un bien archivé, une indisponibilité bloquante à la date
annoncée ou une publication déjà présente entraînent un conflit (409 en REST).
Les bornes de l’indisponibilité sont inclusives et une fin absente est illimitée.
Les caractéristiques obligatoires du bien sont contrôlées via ses contraintes F1.
Le service verrouille l’annonce puis la ligne du bien jusqu’au commit, avant de rechercher
une annonce publiée. Les futurs parcours de publication doivent respecter le même verrou.
La fiche de gestion reste réservée au créateur affecté. Les informations locatives d’une annonce publiée apparaissent aussi au catalogue.

## Gestion et catalogue F2

En MVC, `GET /annonces/mes-annonces` accepte `statut=BROUILLON|PUBLIEE|DESACTIVEE`.
Le défaut est BROUILLON. Les routes historiques de liste gardent ce comportement.
Le POST `/annonces/{id}/desactiver` nécessite confirmation dans la vue et CSRF.
Seul le créateur actif, de rôle AGENT et encore affecté au bien, peut effectuer la transition PUBLIEE → DESACTIVEE.
La fiche et son identifiant sont conservés. Un second POST REST renvoie 409. Une ressource hors périmètre renvoie 404.

Le catalogue est disponible en MVC sur `/annonces/catalogue` et en REST sur `/api/annonces/catalogue`
pour les comptes actifs CANDIDAT et AGENT. Les deux routes acceptent les mêmes paramètres facultatifs.

| Paramètre | Interprétation |
|---|---|
| ville, type | Correspondance exacte, sans distinction de casse, espaces extérieurs ignorés |
| budget | Plafond mensuel en DH, **loyer et charges compris**, inclusif |
| surface | Minimum en m², inclusif |
| date | Date d’emménagement ISO. L’annonce doit être disponible au plus tard ce jour et le bien libre ce jour-là |
| page, taille | Page à partir de 0, taille de 1 à 100 (20 par défaut) |

Les filtres se cumulent. Résultats triés par date de disponibilité puis identifiant croissants.
Exemple : `/api/annonces/catalogue?ville=El%20Jadida&type=APPARTEMENT&budget=4500&surface=60&date=2027-02-01`.
Une liste vide renvoie 200 ; des filtres invalides, 400. La session MVC ou le JWT REST reste obligatoire.

Un bien archivé ou une indisponibilité bloquante couvrant la date annoncée retire immédiatement
l’offre des résultats. Toutes les minutes, un contrôle F2 traite jusqu’à 100 annonces incompatibles :
il revalide chaque cas sous verrou avant de persister DESACTIVEE. Son activation peut être désactivée
avec `proptech.annonces.veille-active=false`. Une indisponibilité couvrant uniquement la date recherchée
écarte l’offre pour cette recherche, sans changer son statut.

Les tests Oracle de `PublicationOracleTest` sont désactivés par défaut.
Sur le schéma local PROPTECH dans FREEPDB1, `-Dtest=PublicationOracleTest
-Dproptech.publication.oracle=true` active les tests en rollback.
Ajouter `-Dproptech.publication.concurrente=true` autorise le scénario à deux transactions :
il crée des fixtures identifiées par UUID, vérifie les deux statuts après commit puis supprime ses fixtures.
Flyway est désactivé dans ce contexte de test.

## Calendrier et période
GET /creneaux-agents accepte `semaine` (date ISO, semaine du lundi au dimanche).
La grille présente les horaires découpés par jour ; la liste paginée conserve les horaires complets.
Le formulaire utilise le CSRF commun. Une création depuis le calendrier redirige vers la semaine du début du créneau.

GET /api/creneaux-agents/periode exige le JWT et deux dates-heures locales ISO.
Les bornes forment un intervalle [debut, fin) strictement croissant (400 sinon).
Le service résout l’agent via UtilisateurCourant. La réponse est un tableau trié par début puis id,
vide si aucun créneau ne recoupe la période. Exemple pour un créneau commençant avant la période :

```json
[{"id":12,"debut":"2027-01-03T22:00:00","fin":"2027-01-04T01:00:00"}]
```

## Visites

La session MVC utilise CSRF pour chaque formulaire POST. L’API utilise le JWT commun. L’identité de l’appelant provient du principal authentifié.

| Méthode et URL | Entrée | Réponse |
|---|---|---|
| GET /api/visites | page, taille | Page des visites autorisées |
| GET /api/visites/{id} | — | Fiche privée de la visite |
| GET /api/visites/disponibilites | annonceId, jour (AAAA-MM-JJ) | Intervalles libres du jour |
| POST /api/visites | annonceId, debut, fin (date et heure locales ISO) | 201, visite DEMANDEE |
| POST /api/visites/{id}/confirmer ou /refuser | Sans corps | 200, décision de l’agent |
| POST /api/visites/{id}/annuler | Sans corps | 200, annulation avant le début |
| POST /api/visites/{id}/resultat | resultat | 200, visite REALISEE après la fin |

Un intervalle inclut son début et exclut sa fin. Une demande doit tenir dans un créneau. Plusieurs demandes peuvent attendre une décision. Une confirmation concurrente incompatible est refusée après acquisition des verrous Oracle sur le bien et l’agent.

## Candidatures et justificatifs

| Méthode et URL | Entrée | Réponse |
|---|---|---|
| GET /api/candidatures | page, taille | Page des dossiers autorisés |
| POST /api/candidatures | annonceId, commentaire facultatif | 201, dossier SOUMISE |
| GET /api/candidatures/{id} | — | Fiche et historique partagé |
| POST /api/candidatures/{id}/decision | statut, commentaire facultatif | 200, décision et suivi |
| GET /api/candidatures/{id}/pieces | — | Métadonnées privées |
| POST /api/candidatures/{id}/pieces | multipart/form-data, champ fichier (PDF ≤ 1 Mio) | 201 |
| GET /api/candidatures/{id}/pieces/{piece} | — | Téléchargement privé |

Le candidat consulte son propre dossier. La décision appartient à l’agent créateur de l’annonce toujours affecté au bien. Les dossiers passent de SOUMISE à EN_ETUDE, puis à ACCEPTEE ou REFUSEE. Les notes sont visibles du candidat. Le serveur refuse les doublons et contrôle chaque transition, y compris après glisser-déposer.

Les commandes peuvent retourner 400 (saisie), 401 (JWT absent ou invalide), 403 (rôle), 404 (ressource inaccessible), 409 (conflit métier) ou 503 (Outbox ou stockage privé indisponible). Les écritures F3 exigent la table décrite dans [la proposition commune](PROPOSITION_OUTBOX_F3.md).
