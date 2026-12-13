# Tests sans infrastructure automatique

## Décision actuelle
L'environnement de test isolé est retiré. Aucun schéma dédié, configuration de test
de connexion, processeur d'environnement ou variable de connexion spécifique aux tests
n'est requis. Aucune base, aucun utilisateur Oracle, conteneur ou variable Windows
n'a été supprimé ou modifié par cette opération.

## Exécution habituelle, sans services externes
```powershell
.\mvnw.cmd clean verify
```
Les huit classes conservées sont : AnnonceFormulaireTest, CreneauAgentFormulaireTest,
AnnonceServiceTest, CreneauAgentServiceTest, UtilisateurCourantTest,
PatrimoineValidationTest, F2WebTest et MapperTest.
Elles utilisent des validations, mocks et contextes web locaux ; les vrais filtres
Spring Security sont conservés dans F2WebTest, sans accès Oracle, MongoDB ou SMTP.

## Anciens tests du socle : activation expressément volontaire
Les douze classes qui chargent l'application réelle portent l'annotation de test
`InfrastructureExterneTest`. Sans propriété JVM d'activation explicite, JUnit les
signale comme ignorées AVANT le chargement du contexte Spring.

Classes concernées : EmailServiceTest, FlywayConnectionTest, FlywayMigrationTest,
IdentityExtensionTest, IdentityRepositoryTest, JwtAuthenticationTest,
MongoConnectionTest, OracleConnectionTest (fichier ProptechApplicationTests.java),
OtpGenerationTest, OtpHasherTest, OtpVerificationTest et UtilisateurServiceTest.
Les scénarios métier et assertions de ces tests sont conservés.

**Attention :** ces tests utilisent alors la configuration principale habituelle.
Même un test de lecture chargeant @SpringBootTest peut déclencher les migrations
Flyway au démarrage. Certains tests écrivent en base ou envoient un email réel.
Les transactions rollbackées ne neutralisent pas les DDL Oracle ni les envois SMTP.
L'activation n'est pas une garantie d'innocuité : inspecter la cible, les migrations
et les effets de bord, sauvegarder les données et obtenir l'accord du responsable.

Seulement APRÈS cet accord, exemple d'exécution d'une classe sélectionnée :
```powershell
.\mvnw.cmd test "-Dproptech.external-tests=true" "-Dtest=FlywayConnectionTest"
```
Ne pas ajouter cette propriété aux commandes habituelles ni à une CI automatique.
Sans `-Dtest`, elle autorise toutes les classes concernées, donc aussi les écritures.
Aucun lancement avec cette propriété n'a été réalisé pour le retrait de l'infrastructure.

## Configuration préservée et limites
Oracle conserve son URL locale et son utilisateur proptech ; le mot de passe reste
externalisé via ORACLE_PASSWORD. JWT_SECRET, OTP_SECRET et la configuration Google
restent inchangés. Pas de création de clés ni de modification de variables Windows.
Flyway reste actif et Hibernate reste en validate.

La réussite de la suite habituelle ne valide pas les migrations Oracle, les mappings
sur base réelle, la concurrence, SMTP, MongoDB ou une connexion OIDC complète.
Les nouveaux tests Oracle de la migration et le garde-fou spécifique à l'ancien
environnement ont été supprimés à la demande du chef de projet. Les validations
réelles restent à organiser avant une mise en production ou une fusion validée.

## Vérifications réellement effectuées après le retrait
- `.\mvnw.cmd clean verify "-Dproptech.external-tests=false"` : BUILD SUCCESS ;
  compilation et génération du JAR exécutable réussies.
- `.\mvnw.cmd test` sans propriété d'activation : BUILD SUCCESS.
- Pour chaque passage : 107 tests comptabilisés, **83 exécutés avec succès,
  24 ignorés volontairement, 0 échec et 0 erreur**.
- Les 24 tests ignorés appartiennent aux douze anciennes classes avec accès réel.
  Leur absence d'exécution n'est pas présentée comme une réussite d'intégration.
- Aucune exécution avec activation des tests externes, migration réelle, connexion
  de test Oracle/MongoDB ou envoi SMTP n'a été déclenché par ces commandes.
- Recherche dans les sources et documents : aucune référence restante aux anciennes
  variables de connexion de test, au schéma dédié ou au processeur supprimé.
