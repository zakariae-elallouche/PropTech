# Politique de tests

## Suite habituelle

La commande sûre, sans connexion à Oracle, MongoDB ou SMTP, est :

<pre><code>.\mvnw.cmd -B "-Dproptech.external-tests=false" verify</code></pre>

Elle compile aussi les tests d’intégration, mais ne les exécute pas. Les tests portant l’annotation @Tag("external") sont exclus par le profil Maven activé avec proptech.external-tests=false. Checkstyle et SpotBugs sont inclus dans la phase verify.

## Tests d’intégration

Des tests externes peuvent exécuter Flyway et écrire dans Oracle ou MongoDB. Ils doivent tourner seulement contre le projet Docker jetable proptech-it décrit dans TESTING.md. Les suites Contrat/Paiement Oracle et la projection Outbox Oracle/MongoDB sont lancées par classes ciblées. Ne lancez pas proptech.external-tests=true sans la propriété -Dtest=... sur une base partagée.

## Couverture et limites

La suite sans services réels vérifie les règles métier par tests unitaires et mocks. Seuls les tests externes sur les conteneurs dédiés vérifient les mappings, Flyway, la concurrence Oracle et la projection MongoDB. Les notifications SMTP ne sont pas testées par la suite unitaire.
