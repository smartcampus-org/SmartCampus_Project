# SmartCampus — Frontend

> **Sprint :** Sprint 1 (Auth) + Sprint 2 (Salles, Bâtiments, Équipements)  
> **Auteure Sprint 2 :** Aicha — Responsable Backend (contributions frontend liées à l'intégration)  
> **Date :** Octobre 2026

---

## Stack technique

| Outil | Version | Rôle |
|---|---|---|
| React | 18.3 | Framework UI |
| Vite | 5.4 | Build tool + serveur de développement |
| React Router DOM | 6.28 | Routing SPA |
| Axios | 1.7 | Client HTTP + intercepteurs JWT |

---

## Démarrage rapide

### Prérequis
- Node.js 18+
- Le backend Spring Boot doit tourner sur `http://localhost:8083`

### Lancer en développement

```powershell
cd c:\Users\hp\Desktop\smartcampus_devs\SmartCampus_Project\frontend
npm install
npm run dev
```

Ouvre **http://localhost:3000**

### Build de production

```powershell
npm run build
npm run preview
```

---

## Structure des fichiers

```
frontend/
├── src/
│   ├── components/
│   │   └── Navbar.jsx            ← Barre de navigation commune
│   ├── pages/
│   │   ├── Home.jsx              ← Page d'accueil publique
│   │   ├── Login.jsx             ← Connexion
│   │   ├── Register.jsx          ← Inscription
│   │   ├── ForgotPassword.jsx    ← Mot de passe oublié
│   │   ├── ResetPassword.jsx     ← Réinitialisation avec token
│   │   ├── Profile.jsx           ← Profil + changement de mot de passe
│   │   ├── Dashboard.jsx         ← Tableau de bord générique
│   │   ├── DashboardAdmin.jsx    ← Espace administrateur
│   │   ├── DashboardEtudiant.jsx ← Espace étudiant
│   │   ├── Rooms.jsx             ← [Sprint 2] Catalogue des salles
│   │   ├── RoomDetail.jsx        ← [Sprint 2] Détail salle + équipements + historique
│   │   ├── RoomManage.jsx        ← [Sprint 2] Formulaire création / modification salle
│   │   └── Buildings.jsx         ← [Sprint 2] Gestion des bâtiments
│   ├── services/
│   │   └── api.js                ← Toutes les fonctions d'appel API (Axios)
│   ├── App.jsx                   ← Routing principal
│   ├── main.jsx                  ← Point d'entrée React
│   └── index.css                 ← Styles globaux (variables CSS, composants)
├── index.html
├── vite.config.js                ← Proxy /api → localhost:8083
├── package.json
└── Dockerfile
```

---

## Routing

| Route | Composant | Accès |
|---|---|---|
| `/` | `Home` | Public |
| `/login` | `Login` | Public |
| `/register` | `Register` | Public |
| `/forgot-password` | `ForgotPassword` | Public |
| `/reset-password` | `ResetPassword` | Public |
| `/dashboard` | `Dashboard` | Authentifié |
| `/dashboard/admin` | `DashboardAdmin` | Rôle ADMIN |
| `/dashboard/etudiant` | `DashboardEtudiant` | Rôle ETUDIANT |
| `/profile` | `Profile` | Authentifié |
| `/rooms` | `Rooms` | Authentifié |
| `/rooms/:id` | `RoomDetail` | Authentifié |
| `/rooms/new` | `RoomManage` | ADMIN ou PERSONNEL |
| `/rooms/:id/edit` | `RoomManage` | ADMIN ou PERSONNEL |
| `/buildings` | `Buildings` | Authentifié |

### Guards de navigation

- **`PrivateRoute`** — redirige vers `/login` si aucun token n'est présent
- **`RoleRoute`** — redirige vers `/dashboard` si le rôle ne correspond pas
- **`AdminRoute`** — redirige vers `/rooms` si le rôle n'est pas ADMIN ou PERSONNEL

---

## Comptes de test

| Email | Mot de passe | Rôle | Accès |
|---|---|---|---|
| `admin@smartcampus.ma` | `Admin@12345` | ADMIN | Toutes les opérations |
| `etudiant@smartcampus.ma` | `Etudiant@12345` | ETUDIANT | Lecture seule, EN_MAINTENANCE/DESACTIVEE masquées |

---

## Configuration proxy (Vite)

Le fichier `vite.config.js` redirige toutes les requêtes `/api/*` vers le backend :

```js
proxy: {
  '/api': {
    target: 'http://localhost:8083',
    changeOrigin: true
  }
}
```

Cela permet d'écrire `api.get('/rooms')` dans le code sans mentionner le port backend.

---

## Service API (`src/services/api.js`)

Toutes les fonctions d'appel HTTP sont centralisées dans ce fichier.

### Intercepteurs Axios

| Intercepteur | Comportement |
|---|---|
| **Request** | Injecte automatiquement `Authorization: Bearer <token>` sur chaque requête |
| **Response** | Si réponse `401` → vide le localStorage et redirige vers `/login` |

### APIs disponibles

#### `authAPI`
| Méthode | Endpoint | Description |
|---|---|---|
| `login(data)` | `POST /api/auth/login` | Connexion |
| `logout()` | `POST /api/auth/logout` | Déconnexion |
| `register(data)` | `POST /api/auth/register` | Inscription |
| `forgotPassword(data)` | `POST /api/auth/forgot-password` | Mot de passe oublié |
| `resetPassword(data)` | `POST /api/auth/reset-password` | Réinitialisation |

#### `userAPI`
| Méthode | Endpoint | Description |
|---|---|---|
| `getProfile()` | `GET /api/user/profile` | Profil connecté |
| `changePassword(data)` | `PUT /api/user/password` | Changer le mot de passe |

#### `roomAPI` *(Sprint 2)*
| Méthode | Endpoint | Description |
|---|---|---|
| `findAll(params)` | `GET /api/rooms` | Liste paginée |
| `search(params)` | `GET /api/rooms/search` | Recherche multi-critères |
| `findById(id)` | `GET /api/rooms/{id}` | Détail d'une salle |
| `create(data)` | `POST /api/rooms` | Créer une salle |
| `update(id, data)` | `PUT /api/rooms/{id}` | Modifier une salle |
| `remove(id)` | `DELETE /api/rooms/{id}` | Supprimer une salle |
| `changeStatus(id, data)` | `PATCH /api/rooms/{id}/status` | Changer le statut |
| `statusHistory(id, params)` | `GET /api/rooms/{id}/status-history` | Historique des statuts |
| `exportCsv()` | `GET /api/rooms/export` | Export CSV (blob) |

#### `buildingAPI` *(Sprint 2)*
| Méthode | Endpoint | Description |
|---|---|---|
| `findAll()` | `GET /api/buildings` | Liste des bâtiments |
| `findById(id)` | `GET /api/buildings/{id}` | Détail d'un bâtiment |
| `create(data)` | `POST /api/buildings` | Créer un bâtiment |
| `update(id, data)` | `PUT /api/buildings/{id}` | Modifier un bâtiment |
| `remove(id)` | `DELETE /api/buildings/{id}` | Supprimer un bâtiment |

#### `equipmentAPI` *(Sprint 2)*
| Méthode | Endpoint | Description |
|---|---|---|
| `findByRoom(roomId)` | `GET /api/rooms/{roomId}/equipments` | Équipements d'une salle |
| `create(roomId, data)` | `POST /api/rooms/{roomId}/equipments` | Ajouter un équipement |
| `update(roomId, id, data)` | `PUT /api/rooms/{roomId}/equipments/{id}` | Modifier un équipement |
| `remove(roomId, id)` | `DELETE /api/rooms/{roomId}/equipments/{id}` | Supprimer un équipement |

---

## Pages ajoutées au Sprint 2

### `Rooms.jsx` — Catalogue des salles

**Accès :** tous les utilisateurs authentifiés

**Fonctionnalités :**
- Affichage paginé des salles (9 par page)
- Filtres combinables : texte libre, statut, type, bâtiment, capacité minimale
- Bouton **Export CSV** — télécharge `smartcampus_rooms.csv` directement dans le navigateur
- Boutons **Modifier** et **Supprimer** visibles uniquement pour ADMIN et PERSONNEL
- Bouton **Nouvelle salle** visible uniquement pour ADMIN et PERSONNEL
- Les salles `EN_MAINTENANCE` et `DESACTIVEE` n'apparaissent pas pour les étudiants et professeurs (SC-21)

**Codes couleur des statuts :**

| Statut | Couleur |
|---|---|
| DISPONIBLE | Vert |
| OCCUPEE | Jaune |
| EN_MAINTENANCE | Rouge clair |
| DESACTIVEE | Gris |

---

### `RoomDetail.jsx` — Détail d'une salle

**Accès :** tous les utilisateurs authentifiés (salle EN_MAINTENANCE/DESACTIVEE → 404 pour ETUDIANT/PROFESSEUR)

**Fonctionnalités :**
- Informations complètes de la salle (numéro, bâtiment, étage, capacité, type, statut)
- **Équipements** : liste avec état fonctionnel, ajout / modification / suppression (ADMIN/PERSONNEL)
- **Changement de statut** : formulaire inline avec sélection du nouveau statut et raison optionnelle (ADMIN/PERSONNEL)
- **Historique des statuts** : liste chronologique des changements (ancien statut → nouveau statut, par qui, pourquoi)

---

### `RoomManage.jsx` — Formulaire salle

**Accès :** ADMIN et PERSONNEL uniquement

**Fonctionnalités :**
- Mode **création** (`/rooms/new`) et mode **modification** (`/rooms/:id/edit`)
- Champs : numéro, nom, bâtiment (liste déroulante), étage, capacité, type, statut, description
- Gestion des erreurs de validation par champ (retour du backend `400`)
- Redirection vers `/rooms` après succès

---

### `Buildings.jsx` — Gestion des bâtiments

**Accès :** tous les utilisateurs (lecture) / ADMIN et PERSONNEL (écriture)

**Fonctionnalités :**
- Liste de tous les bâtiments avec nombre de salles associées
- Formulaire **intégré dans la page** pour créer ou modifier un bâtiment
- Lien **Voir les salles** → redirige vers `/rooms?buildingId=X`
- Suppression avec confirmation (supprime aussi les salles en cascade)

---

## Modifications des fichiers existants

### `App.jsx`

Ajout des nouvelles routes Sprint 2 avec le guard `AdminRoute` :

```jsx
// Nouvelles routes ajoutées
<Route path="/rooms/new"       element={<AdminRoute><RoomManage /></AdminRoute>} />
<Route path="/rooms/:id/edit"  element={<AdminRoute><RoomManage /></AdminRoute>} />
<Route path="/rooms"           element={<PrivateRoute><Rooms /></PrivateRoute>} />
<Route path="/rooms/:id"       element={<PrivateRoute><RoomDetail /></PrivateRoute>} />
<Route path="/buildings"       element={<PrivateRoute><Buildings /></PrivateRoute>} />
```

> **Note technique :** `/rooms/new` est déclaré **avant** `/rooms/:id` pour éviter que React Router ne capture `"new"` comme identifiant numérique.

---

### `components/Navbar.jsx`

| Modification | Détail |
|---|---|
| Liens ajoutés | **🚪 Salles** et **🏢 Bâtiments** dans la barre de navigation |
| Lien actif | Style visuel (fond bleu clair + texte primary) sur la route courante via `useLocation` |
| Affichage du nom | Prénom + Nom affichés à la place de l'email si disponibles dans le localStorage |

---

### `pages/Login.jsx`

```js
// Avant — manquait firstName et lastName
localStorage.setItem('user', JSON.stringify({
  id, email, role
}))

// Après — données complètes pour la Navbar
localStorage.setItem('user', JSON.stringify({
  id, email, role, firstName, lastName
}))
```

---

### `dto/AuthResponse.java` (backend)

```java
// Avant
public record AuthResponse(String accessToken, String tokenType,
                            Long userId, String email, String role) {}

// Après — ajout firstName et lastName
public record AuthResponse(String accessToken, String tokenType,
                            Long userId, String email, String role,
                            String firstName, String lastName) {}
```

---

## Permissions par fonctionnalité

| Fonctionnalité | ETUDIANT | PROFESSEUR | PERSONNEL | ADMIN |
|---|:---:|:---:|:---:|:---:|
| Voir la liste des salles | ✅ | ✅ | ✅ | ✅ |
| Voir le détail d'une salle | ✅* | ✅ | ✅ | ✅ |
| Télécharger l'export CSV | ✅ | ✅ | ✅ | ✅ |
| Créer / modifier une salle | ❌ | ❌ | ✅ | ✅ |
| Supprimer une salle | ❌ | ❌ | ✅ | ✅ |
| Gérer les équipements | ❌ | ❌ | ✅ | ✅ |
| Changer le statut | ❌ | ❌ | ✅ | ✅ |
| Gérer les bâtiments | ❌ | ❌ | ✅ | ✅ |

> *Les salles avec statut `EN_MAINTENANCE` ou `DESACTIVEE` retournent 404 pour les étudiants et professeurs (RM-ROOM-06).

---

## Docker

Le frontend dispose de son propre `Dockerfile` dans `frontend/` :

```dockerfile
# Build
FROM node:20-alpine AS builder
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build

# Serve
FROM nginx:alpine
COPY --from=builder /app/dist /usr/share/nginx/html
```

Il est orchestré via `docker-compose.yml` à la racine du projet.
