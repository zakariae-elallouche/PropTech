# Vérification du projet

## Suite locale sans bases réelles

Depuis PowerShell, lancez la suite qui compile le projet, exécute les tests unitaires et vérifie le style ainsi que les erreurs potentielles :

<pre><code>.\mvnw.cmd -B "-Dproptech.external-tests=false" verify</code></pre>

Les tests balisés external sont exclus. Pour le groupe F6/F7 :

<pre><code>.\mvnw.cmd -B "-Dproptech.external-tests=false" "-Dtest=IncidentServiceTest,InterventionServiceTest,ReportingCalculatorTest,ReportingServiceTest,ReportingControllerTest,OutboxSyncWorkerTest,EvenementActiviteServiceTest,OracleOutboxEventPublisherTest,InterventionApiControllerTest" test</code></pre>

## Oracle et MongoDB réels, dans un environnement jetable

Les tests externes peuvent exécuter Flyway et écrire en base. Ne les dirigez pas vers une base partagée ou de développement. Créez .env depuis .env.example et démarrez un projet Compose séparé avec des ports dédiés :

<pre><code>Copy-Item .env.example .env
$env:ORACLE_HOST_PORT = '1523'
$env:MONGODB_HOST_PORT = '27018'
$env:MAILPIT_UI_HOST_PORT = '8026'
$env:MAILPIT_SMTP_HOST_PORT = '1026'
docker compose -p proptech-it up -d oracle mongodb mailpit
docker compose -p proptech-it ps</code></pre>

Attendez l’état healthy des deux bases. Le test suivant crée un événement CONTRAT et un événement PAIEMENT dans Oracle, les traite avec le worker réel, vérifie la projection et la déduplication MongoDB, annule les écritures Oracle et supprime les projections Mongo :

<pre><code>$repoPath = (Get-Location).Path
docker run --rm --network proptech-it_default --env-file .env -e ORACLE_URL=jdbc:oracle:thin:@//oracle:1521/XEPDB1 -e MONGODB_URI=mongodb://mongodb:27017/proptech --mount "type=volume,source=proptech-maven-cache,target=/root/.m2" --mount "type=bind,source=$repoPath,target=/workspace" --workdir /workspace maven:3.9-eclipse-temurin-21 mvn -B "-Dproptech.external-tests=true" "-Dtest=OutboxOracleMongoProjectionIntegrationTest" test</code></pre>

Les tests de concurrence Contrat/Paiement sur Oracle se lancent séparément sur cette même base jetable :

<pre><code>docker run --rm --network proptech-it_default --env-file .env -e ORACLE_URL=jdbc:oracle:thin:@//oracle:1521/XEPDB1 -e MONGODB_URI=mongodb://mongodb:27017/proptech --mount "type=volume,source=proptech-maven-cache,target=/root/.m2" --mount "type=bind,source=$repoPath,target=/workspace" --workdir /workspace maven:3.9-eclipse-temurin-21 mvn -B "-Dproptech.external-tests=true" "-Dtest=ContratConcurrencyOracleTest,PaiementConcurrencyOracleTest" test</code></pre>

Après usage, arrêtez et supprimez les conteneurs et volumes de ce projet de test isolé avec <code>docker compose -p proptech-it down -v</code>.

L’API est décrite dans docs/API_MAINTENANCE.md. Les ports Compose par défaut restent inchangés ; les variables *_HOST_PORT isolent un stack de test en parallèle.
