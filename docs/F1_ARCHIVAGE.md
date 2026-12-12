# F1 — Étape 14.7 : archivage logique des biens

## Statut et périmètre

Implémentation F1 disponible, intégration intermodules **partiellement terminée**.
En configuration actuelle, un bien actif ne peut pas être archivé : les six contrôles
obligatoires sont absents et produisent un **503**, jamais un succès implicite.
Un bien déjà archivé retourne 204 après autorisation et verrouillage.
Aucun guard permissif n'est enregistré dans l'application de production.

## Audit préalable

Référence : `docs/PropTech_Cahier_des_charges_v3.pdf`, notamment pages 2 (archiver
les biens référencés), 3–5 (Oracle, relations et états), 6 (droits) et 7 (verrous).
Architecture conservée : monolithe Spring MVC/API, services transactionnels,
repositories JPA Oracle, fichiers privés, migrations Flyway. Aucun changement de
schéma, de mapping Boolean, de modèle d'identité ou de migration appliquée.

`git status --short` était vide. `git branch -a` et `git fetch --all` ont été exécutés.
Audit sans checkout, merge ou import de code, via `git ls-tree`, `git show`,
`git diff` et `git log` :

| Branche examinée | Constat |
| --- | --- |
| `feature/patrimoine` (`4ed08e5`) | F1 et identité ; migrations V1–V5 ; aucun F2–F6 intégré |
| `origin/feature/annonces-visites2` (`1de0f00`, après fetch) | Entités, repositories, services F2/F3 ; migration V6 |
| `origin/feature/contrats-finances` | `StatutContrat`, validateurs et simulateur ; ni entité Contrat, ni repository Contrat, ni migration correspondante |
| `origin/develop` | Socle et entités patrimoine, pas de maintenance |
| `origin/main`, `origin/feature/annonces-visites` | Pas de module métier exploitable dans `src/main` |
| `origin/review/f2-f3-00ff171` | Ancien modèle dans `entites`/`controleurs`, non retenu comme contrat actuel |

Aucune branche distante maintenance n'est publiée dans les références récupérées.
Les branches locales de sauvegarde ne constituent pas une intégration de modules.

## Règles métier

L'acteur doit être authentifié, actif dans Oracle et GESTIONNAIRE. Les autorités
du JWT ne remplacent pas le rôle courant en base. `UtilisateurCourant` vérifie déjà
l'activation ; `BienAccessService.verifierGestionnaire` la vérifie également.

Archiver signifie exclusivement `Bien.actif = false`, par dirty checking JPA.
Aucune suppression, aucune cascade, aucune désactivation automatique d'annonce ou
d'affectation. Documents, équipements, disponibilités et historique sont conservés.
Les recherches de biens actifs continuent à exclure les archives ; les lectures
par ID, équipements et téléchargements restent possibles selon les droits existants.

Les politiques ci-dessous sont des **décisions conservatrices de conception**,
pas des règles détaillées imposées par le cahier des charges :

| Domaine obligatoire | Blocage attendu | Historique autorisé |
| --- | --- | --- |
| CONTRATS | Contrat signé, actif, futur applicable ou obligation encore active | Terminé/résilié sans obligation active ; brouillon/annulé sans obligation |
| ANNONCES | `PUBLIEE` | `BROUILLON`, `DESACTIVEE` |
| VISITES | `DEMANDEE`, `CONFIRMEE` tant que non clôturées | `REALISEE`, `REFUSEE`, `ANNULEE` |
| CANDIDATURES | `SOUMISE`, `EN_ETUDE` ; `ACCEPTEE` tant que la clôture/transmission définitive n'est pas prouvée | `REFUSEE` ; acceptée uniquement avec preuve de clôture définitive |
| INCIDENTS | Non clôturé ; statut inconnu | Clôturé sans obligation restante |
| INTERVENTIONS | Non terminée ; statut inconnu | Terminée/clôturée sans obligation restante |

Une date de visite dépassée ne clôture pas automatiquement un état DEMANDEE ou
CONFIRMEE : le module doit régulariser la visite. Une candidature ACCEPTEE n'est
pas une preuve suffisante de clôture : aucun lien contractuel persistant n'est
actuellement intégré. Ces choix évitent de perdre des dossiers encore applicables.
Les statuts inattendus doivent bloquer, ou signaler une vérification indisponible.
Une annonce publiée doit être désactivée explicitement avant archivage.

Les écritures F1 existantes acquièrent déjà le verrou Bien et refusent `actif=false` :
modification du bien, création/modification/suppression d'équipement et disponibilité,
upload/suppression de document, création/réactivation d'affectation. La désaffectation
est désormais également refusée pour conserver l'historique des archives.
Il n'existe pas de route de restauration dans cette étape.

## Architecture des contrôles et contrat d'intégration

Package `ma.ensaj.proptech.service.archivage` :

- `DependanceArchivage` : registre fermé des six domaines obligatoires.
- `BienArchiveGuard` : port métier que chaque module implémente comme bean Spring.
- `BienArchiveService` : collecte les résultats dans l'ordre stable de l'enum.
- `MotifArchivage` : domaine, code stable et message public sans donnée de dossier.
- `ArchivageBienException` : résultats immuables, traduits en ProblemDetail par F1.

Signature à implémenter pour **chaque** domaine :

```java
public interface BienArchiveGuard {
    DependanceArchivage dependance();
    boolean estBloquant(Long bienId);
}
```

Il faut exactement un bean par domaine (les incidents et interventions ont chacun
leur bean). `false` signifie que la requête Oracle a réellement vérifié l'absence
de toute dépendance bloquante. Une panne ou impossibilité de vérifier doit lever une
exception, jamais retourner `false`. Une absence ou un doublon d'implémentation
rend le contrôle indisponible. Liste vide : six contrôles indisponibles.
Une exception d'exécution du guard devient un motif indisponible, sans renvoyer
la requête SQL, le message d'exception ou des données privées au client.

Tous les résultats bloquants sont agrégés. Si un contrôle est indisponible, le
statut 503 prime sur 409 ; les autres motifs déjà identifiés sont conservés.
Pas de paramètre de contournement, pas de flag permettant d'ignorer un domaine.

### Implémentations attendues par les autres membres

Les adaptateurs doivent être livrés avec les véritables modules, pas avec des
entités factices, SQL sur tables supposées, réflexion ou détection de classes.

- **F2, annonces** : `Annonce.bien.id`,
  `AnnonceRepository.existsByBien_IdAndStatut(id, StatutAnnonce.PUBLIEE)` existe
  sur la branche examinée. Fournir un guard ANNONCES utilisant ce repository.
- **F3, visites** : relation `Visite.annonce.bien.id`. Ajouter au vrai
  `VisiteRepository` une requête d'existence pour les états non clôturés. Les
  requêtes actuelles de conflits limitent CONFIRMEE et les périodes : elles ne
  suffisent pas pour ce contrôle d'archivage.
- **F3, candidatures** : relation `Candidature.annonce.bien.id`. Le vrai
  `CandidatureRepository` ne possède pas de contrôle d'archivage ; ajouter une
  requête d'existence et définir une preuve de clôture pour ACCEPTEE.
- **F4/F5, contrats** : statuts observés : BROUILLON, VALIDE, SIGNE, ACTIF,
  TERMINE, RESILIE, ANNULE. Entité/version/repository et obligations financières
  non disponibles. Le membre responsable doit définir la requête réelle tenant
  compte des versions, dates futures et obligations restantes avant d'enregistrer
  le bean CONTRATS. Ne pas assimiler un ancien contrat à une obligation éteinte.
- **F6, maintenance** : entités, relations et statuts non disponibles. Fournir
  les guards INCIDENTS et INTERVENTIONS après validation de leurs vrais modèles.
  Les noms du cahier des charges ne sont pas considérés comme du code intégré.

**Dépendances réellement interrogées en production par cette étape : aucune
dépendance F2–F6.** Les six contrôles sont donc indisponibles. Seuls l'identité,
l'autorisation et le verrou Bien utilisent les repositories de la branche F1.
Les scénarios de succès et blocage intermodules sont testés avec des guards de
test ; ils ne prouvent pas l'existence des adaptateurs métier manquants.

## Transactions et concurrence

`BienService.archiver` ouvre/rejoint une transaction d'écriture Oracle :

1. Vérification de l'acteur courant.
2. `BienRepository.findByIdForUpdate`, `PESSIMISTIC_WRITE`.
3. Retour sans modification si déjà archivé.
4. Appel `BienArchiveService.verifier`, propagation `MANDATORY`.
5. Changement de `actif` uniquement si tous les contrôles ont réussi.
6. Commit de la transaction appelante ; toute exception provoque rollback.

Les guards font des lectures Oracle dans la même transaction, sans mutation,
sans `REQUIRES_NEW`, sans appel distant et **sans verrouiller les dépendances**.
Ainsi l'archivage ne prend jamais le verrou d'une annonce après celui du bien.

Sur la branche F2/F3 auditée, publication/visite prennent déjà annonce → bien →
agent (visites). Préserver cet ordre pour leurs opérations. Le verrou Bien doit
être pris avant toute écriture incompatible, puis `actif` relu sous ce verrou.
Attention au cache JPA : une entité Bien chargée avant le verrou peut être périmée ;
rafraîchir son état sous verrou si nécessaire. Les guards lisent sans verrou de
dépendance pour ne pas inverser l'ordre annonce/bien.

**Écarts repérés hors branche F1** : création/modification de brouillon F2 lit
le bien sans verrou ; décision de candidature F3 ne verrouille pas Bien. Ces
chemins doivent être adaptés par leurs auteurs avant de revendiquer l'atomicité
intermodules. Les modules contrats/maintenance doivent adopter le même protocole.
Toute création ou activation, même depuis un job, doit refuser un bien archivé.

Les tests Oracle vérifient le verrou pessimiste avant chacun des guards de test,
la transaction d'écriture, le rollback du refus et la conservation des métadonnées.
**Pas de garantie de concurrence bout en bout F2–F6** tant que les adaptateurs
et services producteurs ne sont pas intégrés et testés avec deux transactions.
Ne pas écrire de fixtures commitée dans une base partagée pour simuler cette
validation : tous les nouveaux tests utilisent le rollback, sans DELETE de données.

## API

`DELETE /api/biens/{id}` archive uniquement, sans corps de requête.

| Situation | HTTP |
| --- | --- |
| Succès ou déjà archivé | 204, corps vide |
| Sans authentification Bearer valide | 401 (chaîne Spring Security existante) |
| Rôle non autorisé ou compte désactivé | 403 |
| Bien inexistant | 404 |
| Dépendances bloquantes, contrôles tous disponibles | 409 |
| Contrôle absent, dupliqué ou défaillant | 503 |
| Identifiant invalide | 400 |

Les erreurs métier suivent `application/problem+json` existant ; extension
`motifs` pour 409 et 503, sans identifiant de contrat/personne, montant ou clé privée :

```json
{
  "type": "about:blank",
  "title": "Archivage refusé",
  "status": 409,
  "detail": "L'archivage du bien ne peut pas être effectué",
  "motifs": [
    {
      "dependance": "ANNONCES",
      "code": "DEPENDANCE_BLOQUANTE",
      "message": "Une annonce publiée doit être désactivée avant l'archivage"
    }
  ]
}
```

Le frontend doit utiliser `dependance` et `code`, pas analyser les messages français.
Pour 503, le code de motif est `CONTROLE_INDISPONIBLE`. Les réponses 401 du filtre
conservent le comportement existant du Resource Server ; pas de nouveau format global.

## Validation

Tests ciblés :

```powershell
./mvnw test "-Dtest=BienArchiveServiceTest,BienArchivageTest,BienAccessServiceTest,BienApiControllerTest,AffectationAgentBienServiceTest,EquipementServiceTest,DisponibiliteServiceTest,DocumentServiceTest,BienArchivageIntegrationTest,BienArchivageFailClosedIntegrationTest" "-Dproptech.external-tests=true"
```

Suite complète avec Oracle, MongoDB et SMTP configurés :

```powershell
./mvnw clean verify "-Dproptech.external-tests=true"
```

La propriété est cohérente avec `pom.xml` : seule la valeur `false` active le
profil `without-external-tests` et exclut `@Tag("external")`. `true` ne masque
aucun test d'infrastructure. Les nouveaux tests Oracle portent ce tag.

Les mocks JWT de MockMvc testent les filtres et la résolution des droits Oracle,
pas la cryptographie du jeton (test JWT existant séparé). Les guards permissifs
sont des beans `@TestConfiguration` importés uniquement par le test de succès.
Le contexte de test fail-closed n'importe aucun de ces guards.

### Résultats de cette exécution

| Validation | Total | Réussis | Échecs | Erreurs | Ignorés |
| --- | ---: | ---: | ---: | ---: | ---: |
| Commande ciblée ci-dessus, dernière exécution | 123 | 123 | 0 | 0 | 0 |
| `clean verify -Dproptech.external-tests=true` | 249 | 249 | 0 | 0 | 0 |

Les premiers passages ciblés ont révélé deux problèmes de fixtures corrigés :
le mode de verrou interne Hibernate après insertion (fixture rechargée avant
archivage), puis le contexte de sécurité vidé par MockMvc (réauthentification
avant l'appel direct de service). Aucun test existant n'a été désactivé ou affaibli.

Oracle 21.3, MongoDB et le test SMTP étaient accessibles. Le build complet a
produit `target/proptech-0.0.1-SNAPSHOT.jar`. Démarrage réel de ce JAR avec la
configuration courante, adresse loopback et port temporaire 54012 :
`Started ProptechApplication in 11.523 seconds`, puis `GET /login` = **200**.
La JVM de validation et son lanceur ont ensuite été arrêtés, sans arrêter les
services Oracle/MongoDB/SMTP ni une autre application.

**Avertissement d'environnement observé au démarrage** : Oracle possède déjà une
version Flyway 6 alors que cette branche ne fournit que V1–V5. Flyway autorise le
démarrage et indique qu'aucune migration n'est nécessaire. Cette version déjà
présente ne prouve pas que les modules F2/F3 sont intégrés au code. Aucune migration
n'a été ajoutée, copiée, réparée ou supprimée pendant cette étape.

Les tests couvrent les six domaines bloquants via le contrat de guard, les motifs
multiples, absence totale/partielle, doublon et panne, l'ordre autorisation/verrou/
contrôles/mutation, idempotence, 400/401/403/404/409/503/204, rôle falsifié et compte
désactivé, conservation Oracle des documents/équipements/affectations/disponibilités,
consultations historiques, refus des écritures et filtrage des biens actifs.
Le rollback est vérifié dans le contexte de production sans guards et les fixtures
ne sont jamais commitées. Les lectures de fichiers historiques sont testées au
niveau service avec stockage mocké ; les tests existants de stockage privé restent
exécutés.

La validation concurrente de deux transactions créant réellement une dépendance
F2–F6 et archivant le même bien reste **non réalisée**, car ces producteurs ne sont
pas intégrés. Un test de guard simulé ne serait pas une preuve de cette garantie.
Il faudra ajouter ces tests sur Oracle lors de l'intégration, sans utiliser H2.

### Inventaire des changements

Racine Java commune : `src/main/java/ma/ensaj/proptech/`.
Fichiers créés :

- `exception/ArchivageBienException.java`
- `service/archivage/BienArchiveGuard.java`
- `service/archivage/BienArchiveService.java`
- `service/archivage/DependanceArchivage.java`
- `service/archivage/MotifArchivage.java`
- `docs/F1_ARCHIVAGE.md`
- `src/test/java/ma/ensaj/proptech/service/BienArchivageTest.java`
- `src/test/java/ma/ensaj/proptech/service/archivage/BienArchiveServiceTest.java`
- `src/test/java/ma/ensaj/proptech/integration/persistence/BienArchivageIntegrationTest.java`
- `src/test/java/ma/ensaj/proptech/integration/persistence/BienArchivageFailClosedIntegrationTest.java`

Fichiers Java de production modifiés (sous la racine commune) :

- `controller/api/BienApiController.java`
- `exception/BienApiExceptionHandler.java`
- `service/BienService.java`
- `service/BienAccessService.java`
- `service/AffectationAgentBienService.java`

Tests modifiés sous `src/test/java/ma/ensaj/proptech/` :

- `controller/api/BienApiControllerTest.java`
- `service/BienAccessServiceTest.java`
- `service/AffectationAgentBienServiceTest.java`
- `service/DocumentServiceTest.java`
- `service/EquipementServiceTest.java`

`git diff --check` ne signale pas d'erreur. Résultat de `git diff --stat` pour les
fichiers déjà suivis : **10 fichiers modifiés, 131 insertions, 12 suppressions**.
Les **10 nouveaux fichiers non suivis** ci-dessus ne figurent pas dans ce compteur
Git, puisqu'aucun fichier n'a été ajouté à l'index.

Aucun commit, push, merge, rebase ou passage à l'étape 15 dans cette intervention.
