# Contrat des endpoints migrés

Le périmètre ne comprend que les brouillons et les créneaux. Visites, candidatures,
publication, pièces et recherche publique ne sont pas exposées par cette migration.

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
| GET | /api/annonces/{id} | 200 | Mon brouillon autorisé |
| POST | /api/annonces | 201 + Location | Créer un brouillon |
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
