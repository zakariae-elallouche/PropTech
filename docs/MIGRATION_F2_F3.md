# Rapport de migration — feature/annonces-visites2

## 1. Résultat et limites
Le périmètre existant est migré : brouillons d'annonces (création, modification,
consultation, liste personnelle, validation, complétude) et créneaux agent (création,
non-chevauchement, liste paginée). MVC et API partagent les mêmes services.
Compilation Java 21 réussie lors de la migration. L'environnement de test isolé a
ensuite été retiré à la demande du chef de projet. Les tests sans infrastructure
restent automatiques ; les anciens tests réels sont désormais volontaires uniquement
(voir `TESTS.md`). La réussite du packaging ne vaut pas validation Oracle réelle.

Visite/Candidature sont des modèles/repositories structurels seulement. Publication,
recherche publique, confirmation C2, candidature métier et téléchargement ne sont
pas implémentés. Pas de CRUD F1, pas de worker/outbox ni de projection Mongo nouvelle.

## 2. Sources et audit
- Base officielle après dernier fetch : origin/develop / d40aaef.
- Source historique : origin/feature/annonces-visites / 0c6e9c5.
- **Substitution expressément approuvée** : origin/feature/f2-f3-v3 n'existe pas ;
  origin/review/f2-f3-00ff171 / 6863423 fournit le même contenu que f2-f3-v3.zip
  après normalisation des fins de ligne. Son historique n'est pas assimilé à la branche absente.
- Aucun nouveau commit sur ces références au dernier fetch. Aucun merge global.
- L'ancienne branche n'a pas d'ancêtre commun trouvé avec le socle V3 ; review est
  un commit racine sans POM/classe d'application. Sa compilation autonome n'est pas possible.
- Les trois fichiers du prototype sont identiques entre les deux sources F2/F3.
- Le rapport de phase 1 est transcrit dans `phase1-audit.txt` (état historique).

Incompatibilités corrigées : packages anciens, dépendance BienService absente,
UtilisateurService retournant désormais un DTO, service couplé à HttpSession,
CSRF artisanal, chargements JPA après transaction, statuts libres, schéma métier absent,
exposition sans affectation explicite. POM/configuration historiques non repris.

## 3. Architecture finale
Voir aussi `../ARCHITECTURE.md` et `API_F2_F3.md`.

```text
Session MVC + CSRF / API JWT (SecurityConfig existante)
                  |
controllers MVC / API  -> DTO request validés
                  |
services transactionnels -> UtilisateurCourant -> compte/droits actuels Oracle
                  |
repositories JPA (requêtes bornées et restreintes par agent/affectation)
                  |
Oracle (Flyway V1..V6, Hibernate validate)
                  |
mapping dans la transaction -> DTO response / modèles de vue
```

`UtilisateurCourant` n'est pas une deuxième authentification : il résout le principal
du contexte officiel et relit le compte. Pour OIDC : issuer/subject dans IdentiteExterne.
Pour local/JWT : email normalisé correspondant au sub existant. Les rôles du client
ou d'une session ancienne ne remplacent pas le rôle actuel Oracle.

### UML et cardinalités
```mermaid
classDiagram
    Role "1" <-- "0..*" Utilisateur : role
    Utilisateur "1" <-- "0..*" Bien : proprietaire
    Bien "1" <-- "0..*" AffectationAgentBien : bien
    Utilisateur "1" <-- "0..*" AffectationAgentBien : agent
    Bien "1" <-- "0..*" Disponibilite : bien
    Bien "1" <-- "0..*" Equipement : bien
    Bien "0..1" <-- "0..*" Document : contexte BIEN
    Utilisateur "1" <-- "0..*" Document : auteur
    Bien "1" <-- "0..*" Annonce : bien
    Utilisateur "1" <-- "0..*" Annonce : agent createur
    Utilisateur "1" <-- "0..*" CreneauAgent : agent
    Annonce "1" <-- "0..*" Visite : annonce
    Utilisateur "1" <-- "0..*" Visite : agent
    Utilisateur "1" <-- "0..*" Visite : candidat
    Annonce "1" <-- "0..*" Candidature : annonce
    Utilisateur "1" <-- "0..*" Candidature : candidat
    Candidature "0..1" <.. "0..*" Document : FK scalaire contexte CANDIDATURE
```
Chaque document a exactement un contexte ; les deux liens optionnels ne peuvent
pas être renseignés simultanément. Le lien Candidature est une FK Oracle scalaire
`Document.candidatureId`, volontairement sans import JPA F3 dans le code F1.
Aucune collection bidirectionnelle ni cascade de suppression ajoutée.
Les rôles des utilisateurs référencés devront être contrôlés par les futurs services
F1/F3 lors du provisionnement (une FK ne vérifie pas le rôle d'une ligne référencée).

## 4. Dictionnaire des données ajoutées
Conventions : toutes les tables ont `id NUMBER(19) IDENTITY` / `Long`, PK NOT NULL.
Les FK sont NUMBER(19)/Long. Les associations JPA sont LAZY sans cascade.
`NN` = NOT NULL ; autres colonnes facultatives sauf indication contraire.

| Table / entité | Colonnes SQL : type Java, contraintes |
|---|---|
| biens / Bien | reference VARCHAR2(80): String NN unique ; proprietaire_id: Utilisateur NN ; adresse VARCHAR2(500): String NN ; ville VARCHAR2(120): String NN ; type VARCHAR2(80): String NN ; surface NUMBER(12,2): BigDecimal NN >0 ; actif NUMBER(1): boolean NN défaut 1, 0/1 |
| affectations_agents_biens / AffectationAgentBien | bien_id: Bien NN ; agent_id: Utilisateur NN ; actif NUMBER(1): boolean NN défaut 1 ; unique(bien_id,agent_id), actif 0/1 |
| disponibilites / Disponibilite | bien_id: Bien NN ; debut DATE: LocalDate NN ; fin DATE: LocalDate nullable ; motif VARCHAR2(500): String NN ; bloquante NUMBER(1): boolean NN défaut 1, 0/1 ; fin null ou >= debut |
| equipements / Equipement | bien_id: Bien NN ; nom VARCHAR2(150): String NN ; etat VARCHAR2(150): String NN |
| documents / Document | auteur_id: Utilisateur NN ; contexte VARCHAR2(30): ContexteDocument NN ; bien_id: Bien nullable ; candidature_id: Long nullable ; nom_original VARCHAR2(255): String NN ; cle_stockage VARCHAR2(500): String NN unique ; type_contenu VARCHAR2(150): String NN ; taille_octets NUMBER(19): long NN >=0 ; cree_le TIMESTAMP: LocalDateTime NN |
| annonces / Annonce | titre VARCHAR2(255): String NN ; conditions CLOB: String nullable ; loyer/charges NUMBER(12,2): BigDecimal nullable, respectivement >0 et >=0 ; date_disponibilite DATE: LocalDate nullable ; statut VARCHAR2(30): StatutAnnonce NN défaut BROUILLON ; bien_id: Bien NN ; agent_id: Utilisateur NN |
| creneaux_agents / CreneauAgent | agent_id: Utilisateur NN ; debut/fin TIMESTAMP: LocalDateTime NN ; debut < fin |
| visites / Visite | annonce_id: Annonce NN ; agent_id/candidat_id: Utilisateur NN ; debut/fin TIMESTAMP: LocalDateTime NN ; statut VARCHAR2(30): StatutVisite NN défaut DEMANDEE ; resultat CLOB: String nullable ; debut < fin |
| candidatures / Candidature | annonce_id: Annonce NN ; candidat_id: Utilisateur NN ; statut VARCHAR2(30): StatutCandidature NN défaut SOUMISE ; date_depot TIMESTAMP: LocalDateTime NN ; commentaire CLOB: String nullable |

Énumérations contrôlées aussi par CHECK Oracle :
- StatutAnnonce : BROUILLON, PUBLIEE, DESACTIVEE (seul BROUILLON est produit ici).
- StatutVisite : DEMANDEE, CONFIRMEE, REALISEE, REFUSEE, ANNULEE.
- StatutCandidature : SOUMISE, EN_ETUDE, ACCEPTEE, REFUSEE.
- ContexteDocument : BIEN, CANDIDATURE ; contexte exclusif imposé par CHECK.

Ne pas confondre enum disponible et transition métier implémentée. Les contraintes
Java des saisies non blanches/longueurs sont renforcées dans les DTO/services ; le
modèle structurel ne remplace pas les futurs services de création F1/F3.
Les futurs traitements ne doivent jamais retourner Document ni cleStockage au client.

## 5. Décisions et migrations
- Affectation explicite unique (bien,agent) avec actif pour révocation. Aucun endpoint
  d'auto-affectation. Sans affectation provisionnée, aucun bien n'est proposé à l'agent.
- Gestion d'un brouillon exige sa propriété ET l'affectation encore active. Un agent
  affecté au même bien n'hérite pas des brouillons privés d'un autre agent.
- Bien archivé : consultation historique autorisée sous affectation, création/modification
  avec ce bien refusée. Aucune suppression physique exposée.
- Disponibilite représente des indisponibilités historiques, dates inclusives et fin
  ouverte permise. Bloquante est distinct du motif. Aucun interdit de chevauchement
  global ajouté : les futurs services appliqueront la règle propre à chaque opération.
  Un brouillon n'est pas une publication et peut être préparé pendant des travaux.
- Type de bien et état d'équipement restent des chaînes validées, faute de vocabulaire
  fermé imposé par la V3. Ne pas inventer une liste excluant les futurs types F1.

V5 crée biens, affectations, disponibilites, equipements et documents, puis FK/index.
La colonne candidature_id est un point d'extension scalaire, obligatoirement null en
V5 : le CHECK autorise uniquement BIEN. V5 n'importe ni ne référence une table F3.
V6 crée annonces, creneaux_agents, visites, candidatures, puis ajoute la FK documentaire
et remplace le CHECK par BIEN xor CANDIDATURE. Aucun cycle SQL F1/F3.
Les migrations V1 à V4 ne sont pas modifiées ; V5/V6 étaient libres au contrôle Git.
Toutes les FK ajoutées sont couvertes par un index simple ou le préfixe d'un index
composé/unique. Index agent/statut/id et agent/début/fin pour les requêtes migrées.

Pas de Flyway clean, pas de ddl-auto update/create, pas de suppression de données.
Oracle DDL n'est pas transactionnel comme les opérations métier : tester V5 puis V6
sur une cible approuvée avant diffusion. En cas de déploiement partiel, diagnostic et
migration corrective approuvée, pas de reset ni édition d'une migration publiée.

## 6. Conformité fonctionnelle actuelle
| Fonction | État réel |
|---|---|
| Brouillons, formulaire, montants français, complétude | Implémentés ; tests unitaires et MVC/API réussis ; persistance réelle à valider |
| Listes privées et affectations Oracle | Implémentées ; logique testée ; requêtes Oracle à valider |
| Créneaux, adjacency, conflits, pagination | Implémentés et testés sans DB ; verrou Oracle/concurrence à valider |
| Entités visites/candidatures et liens documents | Structure compilable ; intégration SQL non validée ; aucun workflow |
| Publication/filtres/désactivation | À terminer par membre 2 avec F1/F4 |
| Confirmation/refus/résultat visites, C2 | À terminer par membre 2 |
| Dépôt/décision candidature, pièces privées | À terminer par membre 2 avec responsable F1 |
| Audit/outbox et projections Mongo | À coordonner avec responsable du socle/worker ; absents de ce lot |
| OpenAPI automatique/scénarios bout en bout | À terminer ; contrat actuel dans API_F2_F3.md |

## 7. Validation et changement de stratégie de test
Historique de la migration : compilation Java 21 réussie, 87 tests ciblés réussis ;
la suite complète comptait 28 erreurs de contexte faute de configuration externe.
Ces résultats historiques ne décrivent plus la sélection actuelle.

Le chef de projet a demandé le retrait de la configuration de connexion propre aux
tests, de son enregistrement Spring, de son garde-fou et de ses tests, ainsi que
des deux nouvelles classes d'intégration Oracle. Aucune infrastructure distante ou
locale n'est supprimée. Les douze anciennes classes avec @SpringBootTest restent
présentes, mais exigent une activation JVM volontaire documentée dans `TESTS.md`.
Sans cette activation, aucun contexte Boot de ces classes n'est démarré.

Les tests automatiques conservés couvrent 25 cas web, 8 cas DTO, 4 cas patrimoine
Java, 7 cas d'identité courante, 37 cas de services et 2 cas de mappers : 83 cas.
Les résultats après retrait sont consignés dans `TESTS.md`.
La connexion OIDC réelle n'est pas testée. JWT invalide est refusé par les vrais filtres
avec un decoder mocké ; cela ne remplace pas la vérification cryptographique intégrée.
Migrations, Hibernate sur Oracle, repositories réels et concurrence restent à valider
volontairement avant livraison ; ils ne sont pas validés par les tests avec mocks.

Versions résolues par `dependency:tree` pendant le travail, sans modification du POM :
Boot 4.2.0 ; Security 7.2.0 ; Hibernate 7.4.15.Final ; Flyway 12.11.0 ;
Thymeleaf 3.1.7.RELEASE ; ojdbc17 23.26.4.0.0 ; Lombok 1.18.48 ;
JUnit Jupiter 6.1.3 ; Mockito 5.24.0. JUnit est donc **6**, malgré la mention JUnit 5
du PDF : priorité au POM officiel, pas de downgrade silencieux.
Thymeleaf spring6 est bien la dépendance réellement résolue et fonctionne dans les tests.
Avertissements Maven de métadonnées 401 sur dépôts Flyway secondaires ; les dépendances
utilisées ont néanmoins été résolues et la compilation réussit. Pas de scan CVE exécuté.

## 8. Inventaire et lots récupérables
Tous les chemins Java ci-dessous sont relatifs à `src/main/java/ma/ensaj/proptech/`,
ceux de tests à `src/test/java/ma/ensaj/proptech/`. Aucun fichier suivi supprimé ou
déplacé ; les anciens packages sont adaptés en nouveaux fichiers sur cette branche.

### Lot 1 — configuration commune et activation volontaire des tests réels
Modifiés :
- src/main/resources/application.properties : seul changement commun de production,
  mot de passe externalisé, niveaux DEBUG remplacés par INFO, autres réglages conservés.
- Tests FlywayConnectionTest.java, FlywayMigrationTest.java, MongoConnectionTest.java,
  ProptechApplicationTests.java : même intention de test, configuration principale
  réutilisée uniquement en cas d'activation volontaire, jamais automatiquement.
- Les huit autres anciennes classes @SpringBootTest portent la même condition
  d'activation volontaire ; aucune assertion métier supprimée.
Créés : testsupport/InfrastructureExterneTest.java et docs/TESTS.md.
Les fichiers de configuration et classes spécifiques à l'ancienne infrastructure
de test ont été retirés ; aucune modification du POM ni nouvelle dépendance.
Proposition : `fix(test): make external infrastructure opt-in`.

### Lot 2 — patrimoine F1 indépendant
Créés :
- entity/Bien.java, entity/Disponibilite.java, entity/Document.java,
  entity/Equipement.java, entity/AffectationAgentBien.java, entity/ContexteDocument.java.
- repository/jpa/BienRepository.java, repository/jpa/AffectationAgentBienRepository.java.
- src/main/resources/db/migration/V5__create_patrimoine_structure.sql.
- Test entity/PatrimoineValidationTest.java (sans dépendance aux fixtures F2/F3).
Proposition : `feat(f1): prepare property integration structure`.
Ces fichiers compilent sans modèle F2/F3 ; V5 s'applique seule après V4.
Pas de repositories document/disponibilité/équipement inutilisés : le futur F1 les
ajoutera avec ses cas d'usage. Pas de service métier F1 complet.

### Lot 3 — F2/F3 et documentation de transmission
Créés/adaptés :
- controller/api/AnnonceApiController.java, CreneauAgentApiController.java.
- controller/mvc/AnnonceController.java, CreneauAgentController.java.
- dto/request/AnnonceFormulaire.java, CreneauAgentFormulaire.java.
- dto/response/AnnonceResponse.java, BienOptionResponse.java,
  CreneauAgentResponse.java, PageResponse.java.
- entity/Annonce.java, CreneauAgent.java, Visite.java, Candidature.java,
  StatutAnnonce.java, StatutVisite.java, StatutCandidature.java.
- exception/ConflitMetierException.java, F2ApiExceptionHandler.java, F2MvcExceptionHandler.java.
- mapper/AnnonceMapper.java, CreneauAgentMapper.java.
- repository/jpa/AnnonceRepository.java, CreneauAgentRepository.java,
  VisiteRepository.java, CandidatureRepository.java.
- security/UtilisateurCourant.java.
- service/AnnonceService.java, CreneauAgentService.java, Pagination.java.
- src/main/resources/db/migration/V6__create_annonces_visites_structure.sql.
- src/main/resources/static/css/annonces-brouillon.css : repris du prototype.
- src/main/resources/static/js/annonces-brouillon.js : repris, démo locale uniquement.
- src/main/resources/static/js/annonces-formulaire.js : repris du formulaire adapté.
- src/main/resources/templates/annonces/brouillon-demo.html : prototype conservé.
- src/main/resources/templates/annonces/details.html, formulaire.html,
  mes-brouillons.html : interfaces récupérées et adaptées.
- src/main/resources/templates/creneaux/liste.html : nouveau parcours minimal.
- Tests controller/F2WebTest.java (regroupe/adapte scénarios controller et vues),
  dto/request/AnnonceFormulaireTest.java, CreneauAgentFormulaireTest.java,
  service/AnnonceServiceTest.java, CreneauAgentServiceTest.java,
  security/UtilisateurCourantTest.java et testsupport/MetierFixtures.java.
- ARCHITECTURE.md, docs/API_F2_F3.md, docs/phase1-audit.txt, docs/MIGRATION_F2_F3.md.
Proposition : `feat(f2-f3): migrate drafts and agent slots`.
Les messages sont des propositions : aucun commit créé.

## 9. Travail restant
### Membre 2
- [ ] Valider volontairement repositories et migrations sur une cible Oracle approuvée.
- [ ] Réintroduire une validation de concurrence des créneaux avant livraison réelle.
- [ ] Publication avec validation renforcée (montants/date/conditions/caractéristiques).
- [ ] Filtres ville/type/budget/surface/date avec pagination et droits.
- [ ] Désactivation d'annonce selon indisponibilités et contrats F4.
- [ ] Demande/confirmation/refus/annulation/réalisation des visites et résultat.
- [ ] C2 : verrou Bien puis Utilisateur dans le même ordre global, contrôles créneau,
      disponibilité et visites confirmées ; même protocole pour toutes les mutations concernées.
- [ ] Test concurrent Oracle de confirmations incompatibles (une seule réussit), pas H2.
- [ ] SOUMISE -> EN_ETUDE -> ACCEPTEE/REFUSEE, contrôle candidat/agent et audit.
- [ ] Dépôt du dossier avec F1 ; aucun chemin privé ni téléchargement hors autorisation.
- [ ] Tester ressources étrangères, compte désactivé, rôle révoqué et affectation révoquée.
- [ ] Coordonner outbox/projections, OpenAPI et tests bout en bout avec l'équipe.
- [ ] Idempotence des opérations sensibles/retry et historique des transitions à définir.

### Responsable F1 / socle
- [ ] Définir ultérieurement la stratégie de validation réelle des migrations sans
      activer automatiquement les anciens tests sur les données de développement.
- [ ] Réaliser CRUD patrimoine, archivage, listes autorisées et contrôles des rôles référencés.
- [ ] Provisionner/révoquer les affectations sans auto-affectation ; tracer ces décisions.
- [ ] Pour toute mutation d'affectation/disponibilité, définir verrous et audit cohérents
      avec F2/C2 ; la simple existence de la table n'implémente pas ce protocole complet.
- [ ] Développer stockage privé, antivirus/limites upload et téléchargement autorisé.
- [ ] Ajouter les repositories/services F1 au fil des usages, sans dupliquer les entités.
- [ ] Projection bien_details via outbox idempotente avec responsable worker ; pas de double-write.
- [ ] Rotation du secret Oracle historiquement commité, revue des historiques et archives
      par le responsable habilité. Cette mission n'a ni récupéré ni réécrit ces secrets.
- [ ] Audience JWT, durée/renouvellement et contrôle des droits actuels au niveau global,
      refus par défaut fin et protection Actuator à revoir transversalement.
- [ ] Harmoniser erreurs émises par filtres/API et OpenAPI sans casser l'identité existante.
- [ ] Valider volontairement OIDC réel, JWT expiré/invalide signé et OTP intégré
      sur une cible approuvée, avec effets de bord maîtrisés.

## 10. Git et contrôle de confidentialité
Branche de travail : feature/annonces-visites2, créée directement depuis origin/develop.
develop et origin/develop restent d40aaef ; ancienne source 0c6e9c5 et review 6863423
inchangées. Aucun push, merge, reset, suppression de branche ou commit effectué.
Aucun fichier indexé, donc aucun ZIP/PDF préparé pour un commit. Archives conservées.
POM, SecurityConfig, JWT/OIDC/OTP communs et migrations V1..V4 inchangés.

`git diff --stat origin/develop` affiche seulement les cinq fichiers déjà suivis
modifiés : les nouveaux fichiers restent non suivis et sont listés séparément dans
`git status`. Ce diff seul ne représente donc pas tout le lot migré.
`git diff --check` ne signale pas d'erreur ; contrôle séparé des nouveaux fichiers
sans espaces de fin de ligne. Avertissements LF/CRLF normaux selon .gitattributes.
Scan local des fichiers modifiés/nouveaux hors ZIP/PDF : aucune valeur des variables
sensibles connues trouvée. Ce contrôle ne remplace ni gitleaks ni une analyse de tout
l'historique ; pas d'affirmation d'absence de secrets dans les archives historiques.
Les logs Maven détaillés sont hors dépôt, sous le répertoire temporaire OpenCode ;
les sorties Surefire/compilation restent dans target ignoré par Git.

**Limite de validation : aucun résultat réel Oracle/MongoDB/SMTP/OIDC n'est établi
par la suite automatique actuelle. Aucune opération administrative ni exécution
volontaire des tests réels n'a été effectuée pendant le retrait.**
