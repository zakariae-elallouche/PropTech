# Environnement local avec Docker Compose

1. Copier `.env.example` vers `.env`, puis remplacer les secrets et identifiants Google par des valeurs locales.
2. Lancer `docker compose up --build` depuis la racine du dépôt.
3. Ouvrir l’application sur `http://localhost:8080` et Mailpit sur `http://localhost:8025`.

Les ports Oracle, MongoDB, SMTP et Mailpit sont publiés uniquement sur la boucle locale. Oracle, MongoDB et les documents utilisent des volumes nommés persistants. L’application attend que les bases passent leur healthcheck avant de démarrer.

Pour lancer Spring Boot hors Docker, les valeurs par défaut d’Oracle, MongoDB et Mailpit restent configurables par `ORACLE_URL`, `ORACLE_USERNAME`, `ORACLE_PASSWORD`, `MONGODB_URI`, `MAIL_HOST` et `MAIL_PORT`.

Les endpoints Actuator exposés sont `/actuator/health`, `/actuator/info` et `/actuator/metrics`. Ils passent par la chaîne MVC authentifiée. Les mesures Outbox sont disponibles sous les noms `proptech.outbox.events` et `proptech.outbox.processing`.
