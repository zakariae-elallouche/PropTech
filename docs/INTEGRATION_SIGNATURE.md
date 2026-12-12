# PropTech · Intégrer Signature Architecture

Tous les chemins ci-dessous partent de `src/main/resources/`. Pour une nouvelle page, réutilisez les ressources existantes sur la branche intégrée. Ne copiez ni les secrets ni les fichiers de stockage des utilisateurs.

## 1. Partir de ce squelette Thymeleaf

~~~html
<!doctype html>
<html lang="fr" xmlns:th="http://www.thymeleaf.org">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Mon espace · PropTech</title>
  <link th:replace="~{fragments/branding :: favicon}">
  <link rel="stylesheet" th:href="@{/css/annonces-brouillon.css}">
  <!-- Insérer ici le CSS propre au module, si nécessaire. -->
  <link rel="stylesheet" th:href="@{/css/proptech-signature.css}">
</head>
<body>
  <nav th:replace="~{espace/navigation :: menu}"></nav>
  <main class="container">
    <header class="entete"><h1>Mon espace</h1></header>
    <section class="card vide">
      <svg th:replace="~{espace/illustrations :: maison}"></svg>
      <p>Aucun élément pour le moment.</p>
    </section>
  </main>
</body>
</html>
~~~

La première feuille fournit la structure F2/F3 et les dimensions de la barre latérale. Conservez le CSS structurel de votre module si vous avez déjà votre propre navigation. Chargez toujours `static/css/proptech-signature.css` **en dernier**. Limitez les sélecteurs supplémentaires à une classe racine du module. Utilisez les variables `--bg`, `--surface`, `--ink`, `--burgundy` et `--line`. Les classes `action-signature`, `avis succes` et `avis refus` harmonisent les actions et les messages.

## 2. Choisir les fragments

- `templates/espace/navigation.html` inclut déjà le logo et la déconnexion POST. Le menu actuel cible AGENT et CANDIDAT. Il attend `roleEspace`, `profilEmail` et `chemin`. Le conseil MVC `NavigationF2F3` est limité aux contrôleurs F2/F3. Pour un autre module, fournir ces attributs depuis le principal authentifié et la requête uniquement si le menu correspond aux droits du module. Pour les autres rôles, conserver le menu autorisé et y inclure simplement le logo.
- Pour un en-tête indépendant, placer `<a th:replace="~{fragments/branding :: logo('accueil')}"></a>`. Les variantes sont `accueil` sur fond clair, `navigation` sur bordeaux, `connexion` sur photographie sombre et `compact` pour le symbole seul. Conserver les proportions et le lien vers l’accueil. Le logo d’accueil passe en version compacte sur petit écran.
- `espace/illustrations :: maison` convient aux états vides. Pour les cartes immobilières, consulter `templates/annonces/mes-brouillons.html` et `annonces/photo :: couverture(bien, libelle, annonceId, photoId)`. Utiliser uniquement les identifiants autorisés par le serveur. Les boutons de changement de statut sont réservés aux vues agent des annonces et nécessitent `static/js/actions-annonce.js`.
- Garder les formulaires POST avec `th:action` pour le jeton CSRF. Le masquage d’un lien ne remplace jamais les vérifications serveur. Ne dupliquez pas la configuration de sécurité.

## 3. Ressources et vérification

Les quatre PNG de `static/images/branding/` sont le logo transparent, la variante ivoire, le symbole et le favicon. Les neuf JPEG publics, leurs sources et leur licence figurent dans [Photos Signature](PHOTOS_SIGNATURE.md). Les photos importées et les justificatifs restent hors de `static/` et de Git.

La maison animée reste dans `templates/accueil-signature.html`. La connexion utilise `templates/auth/login.html`. Pour reprendre le thème seul, aucune migration ni modification de sécurité n’est nécessaire. La galerie persistante F2 nécessite V7 et un stockage privé.

Avant revue, vérifier la page à 390 et 1 440 pixels, le logo unique, les liens, la navigation clavier, la déconnexion et le rôle autorisé. Les écritures F3 restent bloquées sans la table commune [Outbox](PROPOSITION_OUTBOX_F3.md). Aucune migration Outbox n’est fournie ici.
