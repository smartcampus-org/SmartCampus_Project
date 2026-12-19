# SmartCampus — API d'authentification

## Base URL

`http://localhost:8080`

## 1. Connexion

**POST** `/api/auth/login`

Authentifie un utilisateur et retourne un token JWT.

Exemple de requête :

```json
{
  "email": "admin@smartcampus.ma",
  "password": "mot-de-passe"
}
```

Réponse attendue : `200 OK`

La réponse contient le token, son type, l'identifiant, l'email et le rôle de l'utilisateur.

Erreurs possibles : `401 Unauthorized` si les identifiants sont incorrects ou si le compte n'est pas autorisé à se connecter.

## 2. Déconnexion

**POST** `/api/auth/logout`

Retourne un message de déconnexion.

**Limite actuelle :** cet endpoint ne révoque pas le JWT côté serveur.

## 3. Profil connecté

**GET** `/api/auth/me`

Retourne le profil de l'utilisateur authentifié.

Authentification requise : `Bearer Token`.

Réponse attendue : `200 OK`.

## 4. Création des comptes (Admin uniquement)

**POST** `/api/admin/users` — corps : `firstName`, `lastName`, `email`, `role` (facultatif).

Rôle requis : `ADMIN`. Il n'y a pas d'inscription publique.

Réponse attendue : `201 Created`. L'utilisateur reçoit un lien d'activation (72 h) pour choisir son mot de passe.
`400` si le domaine n'est pas accepté, `409` si l'e-mail est déjà utilisé.

## 5. Gestion des accès

- Token absent ou invalide : accès refusé.
- Utilisateur authentifié sans le rôle requis : `403 Forbidden`.
- Identifiants de connexion incorrects : `401 Unauthorized`, après vérification de la gestion des erreurs.
