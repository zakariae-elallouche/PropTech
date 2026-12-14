# PropTech — intégration F1 structurel / F2-F3

## Produit et décisions validées
Monolithe académique de gestion immobilière, équipe de quatre, Java 21 et Spring Boot
4.2.0/Maven selon `origin/develop`. Pas de microservices ni de nouvelle plateforme.
Oracle est la source de vérité transactionnelle et des droits. MongoDB reste réservé
aux projections et descriptions flexibles prévues par la V3. Aucun double-write ajouté.

## Isolation et identité
La V3 ne définit pas d'organisations/tenants : ne pas inventer de tenant_id ou remplacer
le mono-rôle existant. L'isolation est par propriétaire, candidat et affectation agent/bien.
Les recommandations génériques SaaS (PostgreSQL/RLS, rôles par organisation) ne
s'appliquent pas au modèle Oracle et aux six rôles validés du projet.
Spring Security reste l'unique authentification (session MVC/CSRF, JWT API, OIDC).
L'identité vient du SecurityContext ; compte, rôle et affectations sont relus dans Oracle.
Un utilisateur ne fournit jamais l'identifiant de l'agent agissant dans un DTO.

## Frontières et ordre de construction
1. Configuration : secret Oracle externalisé, logs sécurité INFO ; aucun refactoring JWT/OTP.
2. F1 structurel : Bien, Equipement, Disponibilite, Document, AffectationAgentBien ; V5.
3. F2/F3 : brouillons et créneaux, modèles visites/candidatures ; V6.
4. Validation unitaire et MVC/API sans services externes ; contrôles réels volontaires
   uniquement, puis reprise par les responsables F1/F2 (voir docs/TESTS.md).
Controllers -> services transactionnels -> repositories. DTO/mappers aux frontières.
Pas de CRUD F1, publication, confirmation de visite ou candidature métier dans ce lot.

## Décisions de données
- Affectation explicite persistée, unique (bien, agent), révocable par actif=false.
  Aucun droit implicite aux autres agents. Le provisionnement est hors périmètre.
- Disponibilite désigne une période d'indisponibilité : début obligatoire, fin ouverte
  possible, fin >= début, motif obligatoire, indicateur bloquante. Compatible avec le
  modèle proposé V3 (qui n'impose pas une autre sémantique). Les jours sont inclusifs.
  Les brouillons restent possibles sur un bien actif indisponible ; cela ne vaut pas publication.
- Documents F1 indépendants de Candidature : contexte et bien_id en V5, extension
  candidature_id et contrainte de contexte exclusif en V6. Aucun endpoint de fichier.
- PK Long/NUMBER(19), IDENTITY comme le socle ; BigDecimal et dates natives ; FK indexées.
  Pas de cascades destructrices ni d'associations bidirectionnelles inutiles.
- Archivage Bien via actif, pas d'API de suppression. Les autres objets n'ont pas de
  suppression exposée ; pas de deleted_at/tenant_id imposé hors conventions du socle.
- Pagination par numéro conservée pour les listes internes d'agent (taille bornée 100,
  ordre stable). Routes /api/annonces et /api/creneaux-agents conformes aux conventions
  non versionnées existantes. POST brouillon non idempotent : pas de retry automatique.
  PUT de remplacement idempotent ; doublon de créneau refusé en conflit.

## Sources et validation
Base : origin/develop d40aaef. Historique : origin/feature/annonces-visites 0c6e9c5.
La branche origin/feature/f2-f3-v3 est absente : substitution explicitement autorisée
par origin/review/f2-f3-00ff171 (6863423), identique au ZIP fourni hors fins de ligne.
Ne pas merger ce commit racine. Préserver les scénarios et interfaces existants.
Plan approuvé par le chef de projet avant implémentation ; affectations et périodes
d'indisponibilité approuvées dans son message de validation. Pas de nouvelle décision
d'organisation/tenancy. Les workflows restants et l'outbox appartiennent aux lots futurs.

## Portes à ne pas franchir sans validation
Pas d'administration Oracle, de migration sur le schéma de développement important,
de modification des variables Windows, de commit/push ou de merge vers develop.
Le protocole C2 (verrous Bien puis Utilisateur, dans cet ordre pour tous les modules)
devra être adopté par les futurs services de confirmation et de disponibilité.
