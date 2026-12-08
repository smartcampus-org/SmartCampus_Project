# SmartCampus — État actuel de l'application

> **Dernière mise à jour :** Décembre 2026  
> **Sprint en cours :** Sprint 2 (terminé)

---

## Corrections appliquées — Sprint 1 & 2 (finalisation CDC)

### P0.1 — SC-15 : `resolveRole()` avec PERSONNEL + `InvalidEmailDomainException`

`RegisterRequest.resolveRole()` gère maintenant les 4 rôles selon le domaine **et le préfixe** :
- `@etu.univ.fr` → ETUDIANT
- `prof.xxx@univ.fr` → PROFESSEUR
- `personnel.xxx@univ.fr` → PERSONNEL ← **nouveau**
- `@admin.univ.fr` → ADMIN
- Domaine inconnu → `InvalidEmailDomainException` 400 Bad Request (RM-AUTH-02) ← **nouveau**

Nouveau test `RegisterRequestTest` — 8 cas : 4 rôles valides, legacy `@smartcampus.ma`, domaine invalide.

### P0.2 — RM-ROOM-06 : OCCUPEE visible pour Étudiant/Professeur

Clarification documentée et testée — seules `DESACTIVEE` et `EN_MAINTENANCE` sont masquées. `OCCUPEE` reste visible (l'étudiant voit qu'une salle existe mais est prise).  
4 nouveaux tests unitaires dans `RoomServiceTest`.

### P0.3 — SC-16 : Blacklist JWT documentée

`TokenBlacklistService` enrichi avec Javadoc complet décrivant les deux limites (perte au redémarrage, non partagé entre instances) et le TODO Sprint 5 (Redis).

### P1.1 — RM-SEC-05 : AuditLog enrichi avec `beforeState`/`afterState`

`AuditLog` a deux nouveaux champs BDD :
- `before_state` — état avant l'action (ex : `locked=false, attempts=4`)
- `after_state` — état après (ex : `locked=true, lockedUntil=2026-12-03T15:00`)
- Nouveaux types : `ACCOUNT_UNLOCKED`, `STATUS_CHANGE`
- `RoomService.changeStatus()` logue maintenant avec état avant/après

### P1.2 — RM-SEC-06 : Masquage emails dans les logs console

`AuditService.maskEmail()` : `alice@etu.univ.fr` → `a***@etu.univ.fr` dans les logs, email complet stocké en base.

### P1.3 — RM-AUTH-04 : Mot de passe exige un caractère spécial

`RegisterRequest` aligné avec `ChangePasswordRequest` — pattern renforcé : `(?=.*[@$!%*?&])`.

### P1.4 — Tests mis à jour

| Fichier | Corrections |
|---|---|
| `AuthControllerIntegrationTest` | Seuil verrouillage à 5, test blacklist JWT (RM-AUTH-07), test 3 échecs non verrouillant |
| `JwtServiceTest` | Constructeur avec `TokenBlacklistService`, 3 tests blacklist |
| `UserControllerIntegrationTest` | Champ `role` supprimé, 4 rôles testés par domaine email |
| `AuditServiceTest` | Nouveau — maskEmail, beforeState/afterState, ipAddress |
| `RegisterRequestTest` | Nouveau — 8 cas resolveRole() |

### P1.5 — Frontend `Register.jsx`

Champ `role` supprimé du formulaire, info domaines affichée, placeholder adapté.

### P1.6 — `application-test.properties`

`jwt.expiration` aligné à 1800000ms (30 min) — cohérence avec la production (RM-AUTH-06).

---

## Ce qui a été ajouté ou modifié lors des sessions précédentes

### 1. Renommage `FERMEE` → `DESACTIVEE` (RM-ROOM-03)

L'enum `RoomStatus` contenait `FERMEE` qui ne correspondait pas au cahier des charges. Renommé en `DESACTIVEE` dans l'ensemble de la codebase :
- `RoomStatus.java` — enum mis à jour
- `RoomService.java` — toutes les références
- `RoomRepository.java` — requêtes JPQL
- Tests Java (`RoomServiceTest`, `RoomControllerIntegrationTest`)
- Frontend : `Rooms.jsx`, `RoomDetail.jsx`, `RoomManage.jsx`, `DashboardPersonnel.jsx`

---

### 2. Verrouillage temporaire 15 min après 5 échecs (SC-19 / RM-AUTH-09)

**Avant :** verrouillage permanent (boolean `locked`) après 3 échecs.

**Après :**
- Champ `lockedUntil` (timestamp) ajouté sur l'entité `User`
- Seuil relevé à **5 échecs** (RM-AUTH-09)
- Durée de verrouillage : **15 minutes**
- Déblocage **automatique** à expiration via `isAccountLocked()` dans `UserService`
- Compteur remis à zéro + `lockedUntil = null` après connexion réussie (RM-AUTH-10)
- `AuthService` utilise désormais `userService.isAccountLocked()` au lieu de `user.isLocked()`

---

### 3. Blacklist JWT côté serveur (SC-16 / RM-AUTH-07)

**Avant :** le JWT n'était pas révoqué à la déconnexion (stateless pur).

**Après :**
- Nouveau service `TokenBlacklistService` — stockage en mémoire (ConcurrentHashMap)
- Entrées auto-purgées à expiration pour éviter les fuites mémoire
- `JwtService.revokeToken()` — révoque un token et l'ajoute à la blacklist
- `JwtService.isTokenValid()` — vérifie la blacklist avant de valider
- `AuthController.logout()` — extrait le token du header `Authorization` et le révoque
- Toute requête avec un token révoqué retourne **401 Unauthorized**

---

### 4. Attribution automatique du rôle selon le domaine email (SC-15 / RM-AUTH-01)

**Avant :** le rôle était saisi manuellement par l'utilisateur dans le formulaire d'inscription.

**Après :**
- `RegisterRequest` ne contient plus le champ `role`
- Méthode `resolveRole()` dans `RegisterRequest` déduit le rôle depuis le domaine :
  - `@etu.univ.fr` → ETUDIANT
  - `@univ.fr` → PROFESSEUR
  - `@admin.univ.fr` → ADMIN
  - `@smartcampus.ma` → ETUDIANT (domaine legacy)
- `UserService.register()` appelle `request.resolveRole()` au lieu de lire le champ `role`

---

### 5. Durée JWT réduite à 30 minutes (RM-AUTH-06)

`application.properties` : `jwt.expiration` passé de `3600000` (1h) à `1800000` (30 min).

---

### 6. Soft delete des salles (SC-46 / RM-ROOM-09)

**Avant :** `DELETE /api/rooms/{id}` supprimait physiquement la salle de la base.

**Après :**
- `RoomService.delete(id, changedBy)` passe la salle en statut `DESACTIVEE`
- Aucune suppression physique — la salle reste en base
- Le changement est tracé dans `RoomStatusHistory`
- `RoomController` passe `authentication.getName()` comme `changedBy`

---

### 7. Règles de transitions de statut (SC-46/47 / RM-ROOM-04/05)

Nouvelle exception `InvalidStatusTransitionException` retournant **409 Conflict**.

Transitions **interdites** :
- `OCCUPEE → EN_MAINTENANCE` (RM-ROOM-04)
- `DESACTIVEE → OCCUPEE` (RM-ROOM-05)
- `OCCUPEE → tout sauf DISPONIBLE` (sauf retour automatique)

Transitions **autorisées** :
- `DISPONIBLE ↔ EN_MAINTENANCE`
- `DISPONIBLE ↔ DESACTIVEE`
- `EN_MAINTENANCE → DESACTIVEE`
- `OCCUPEE → DISPONIBLE` (fin réservation)

---

### 8. Visibilité étendue (RM-ROOM-06)

**Avant :** seules les salles `FERMEE` étaient masquées pour les étudiants.

**Après :** `DESACTIVEE` **et** `EN_MAINTENANCE` sont invisibles pour les rôles **ETUDIANT** et **PROFESSEUR** dans :
- `GET /api/rooms` (liste paginée)
- `GET /api/rooms/search`
- `GET /api/rooms/{id}` (retourne 404)
- `GET /api/rooms/export` (CSV)

---

### 9. Nouveaux endpoints (SC-40 / SC-50)

| Endpoint | Description |
|---|---|
| `GET /api/rooms/available` | Retourne uniquement les salles DISPONIBLE (SC-40) |
| `GET /api/rooms/stats` | Statistiques d'occupation : compteurs par statut, taux de disponibilité, détail par bâtiment (SC-50) |

---

### 10. Frontend — DashboardPersonnel amélioré

- Utilise `GET /api/rooms/stats` au lieu de 4 requêtes parallèles
- Affiche : total, disponibles, en maintenance, désactivées en temps réel
- `api.js` : ajout de `roomAPI.findAvailable()` et `roomAPI.getStats()`

---

### 11. Tests mis à jour

**`AuthServiceTest`** — 8 cas :
- Anti-énumération (RM-AUTH-08) : même message pour email inconnu et mauvais mot de passe
- Verrouillage temporaire (RM-AUTH-09) : AccountLockedException si lockedUntil pas expiré
- Verrou expiré : connexion autorisée après déblocage automatique

**`RoomServiceTest`** — 4 nouveaux cas :
- OCCUPEE → EN_MAINTENANCE → `InvalidStatusTransitionException`
- DESACTIVEE → OCCUPEE → `InvalidStatusTransitionException`
- DISPONIBLE → EN_MAINTENANCE → OK
- Soft delete → statut DESACTIVEE, aucun `deleteById` appelé

---

## État actuel complet par rôle

---

## 🔓 Public (sans connexion)

### Interfaces disponibles

| Page | Route | Description |
|---|---|---|
| Accueil | `/` | Présentation de SmartCampus avec liens connexion/inscription |
| Connexion | `/login` | Formulaire email + mot de passe, gestion des erreurs, lien reset |
| Inscription | `/register` | Formulaire prénom, nom, email institutionnel, mot de passe |
| Mot de passe oublié | `/forgot-password` | Envoi de lien de réinitialisation |
| Réinitialisation | `/reset-password` | Formulaire token + nouveau mot de passe |

### Fonctionnalités

- Connexion avec e-mail institutionnel et mot de passe
- Redirection automatique vers le dashboard selon le rôle après connexion
- Inscription avec e-mail institutionnel (domaine `@etu.univ.fr`, `@univ.fr`, `@admin.univ.fr`, `@smartcampus.ma`)
- Rôle attribué automatiquement selon le domaine email
- Réinitialisation de mot de passe par lien email (token 30 min, usage unique)
- Messages d'erreur génériques (anti-énumération)

---

## 🛡️ ADMIN

### Interfaces disponibles

| Page | Route | Description |
|---|---|---|
| Dashboard Admin | `/dashboard/admin` | Statistiques (statiques), actions rapides, test accès API |
| Profil | `/profile` | Infos personnelles + changement de mot de passe |
| Catalogue des salles | `/rooms` | Liste + filtres + export CSV |
| Détail salle | `/rooms/:id` | Fiche complète + équipements + changement statut + historique |
| Créer une salle | `/rooms/new` | Formulaire de création |
| Modifier une salle | `/rooms/:id/edit` | Formulaire pré-rempli |
| Bâtiments | `/buildings` | Liste + formulaire création/modification |

### Fonctionnalités

**Authentification**
- Connexion / déconnexion avec révocation JWT côté serveur
- Changement de mot de passe depuis le profil

**Salles — lecture**
- Consulter toutes les salles (tous statuts visibles)
- Recherche multi-critères (keyword, statut, type, bâtiment, capacité)
- Consulter le détail complet d'une salle
- Consulter les statistiques d'occupation (`GET /api/rooms/stats`)
- Exporter le catalogue en CSV

**Salles — écriture**
- Créer une salle (validation, unicité nom+bâtiment)
- Modifier une salle
- Désactiver une salle (soft delete → DESACTIVEE)
- Changer le statut avec raison (règles de transition vérifiées)
- Consulter l'historique des changements de statut

**Équipements**
- Ajouter / modifier / supprimer des équipements sur une salle

**Bâtiments**
- Créer / modifier / supprimer des bâtiments

---

## 👨‍🏫 PERSONNEL

### Interfaces disponibles

| Page | Route | Description |
|---|---|---|
| Dashboard Personnel | `/dashboard/personnel` | Stats temps réel (4 compteurs), actions rapides, infos compte |
| Profil | `/profile` | Infos personnelles + changement de mot de passe |
| Catalogue des salles | `/rooms` | Liste + filtres + export CSV |
| Détail salle | `/rooms/:id` | Fiche complète + équipements + changement statut + historique |
| Créer une salle | `/rooms/new` | Formulaire de création |
| Modifier une salle | `/rooms/:id/edit` | Formulaire pré-rempli |
| Bâtiments | `/buildings` | Liste + formulaire création/modification |

### Fonctionnalités

Identiques à ADMIN pour tout ce qui concerne les salles, bâtiments et équipements.

**Dashboard spécifique :**
- Statistiques en temps réel via `GET /api/rooms/stats` : total salles, disponibles, en maintenance, désactivées
- Actions rapides : catalogue, créer salle, gérer bâtiments, export CSV

---

## 👨‍🔬 PROFESSEUR

### Interfaces disponibles

| Page | Route | Description |
|---|---|---|
| Dashboard Professeur | `/dashboard/professeur` | Services rapides + grille des 6 salles DISPONIBLE |
| Profil | `/profile` | Infos personnelles + changement de mot de passe |
| Catalogue des salles | `/rooms` | Liste filtrée (DESACTIVEE et EN_MAINTENANCE masquées) |
| Détail salle | `/rooms/:id` | Lecture seule (DESACTIVEE/EN_MAINTENANCE → 404) |
| Bâtiments | `/buildings` | Lecture seule |

### Fonctionnalités

**Salles — lecture uniquement**
- Consulter les salles visibles (DISPONIBLE et OCCUPEE uniquement)
- Recherche avec filtres (DESACTIVEE/EN_MAINTENANCE exclues automatiquement)
- Consulter le détail d'une salle et ses équipements
- Consulter les bâtiments
- Exporter le catalogue CSV (sans DESACTIVEE/EN_MAINTENANCE)

**Dashboard spécifique :**
- Grille des 6 premières salles DISPONIBLE en temps réel via `GET /api/rooms/available`

**Pas d'accès en écriture :**
- Création/modification/suppression de salles : ❌
- Changement de statut : ❌
- Gestion des équipements : ❌

---

## 🎓 ETUDIANT

### Interfaces disponibles

| Page | Route | Description |
|---|---|---|
| Dashboard Etudiant | `/dashboard/etudiant` | Agenda (statique), modules/notes (statiques), services |
| Profil | `/profile` | Infos personnelles + changement de mot de passe |
| Catalogue des salles | `/rooms` | Liste filtrée (DESACTIVEE et EN_MAINTENANCE masquées) |
| Détail salle | `/rooms/:id` | Lecture seule (DESACTIVEE/EN_MAINTENANCE → 404) |
| Bâtiments | `/buildings` | Lecture seule |

### Fonctionnalités

**Salles — lecture uniquement**
- Consulter les salles visibles (DISPONIBLE et OCCUPEE uniquement)
- Recherche avec filtres (statuts restreints filtrés automatiquement)
- Consulter le détail d'une salle et ses équipements
- Consulter les bâtiments
- Exporter le catalogue CSV (sans DESACTIVEE/EN_MAINTENANCE)

**Dashboard spécifique :**
- Agenda du jour (données statiques)
- Modules et notes (données statiques)
- Services campus (liens statiques)

**Pas d'accès en écriture :**
- Création/modification/suppression : ❌
- Changement de statut : ❌
- Gestion des équipements : ❌

---

## Statuts des salles et visibilité par rôle

| Statut | Description | ADMIN | PERSONNEL | PROFESSEUR | ETUDIANT |
|---|---|:---:|:---:|:---:|:---:|
| `DISPONIBLE` | Salle libre, réservable | ✅ | ✅ | ✅ | ✅ |
| `OCCUPEE` | En cours d'utilisation | ✅ | ✅ | ✅ | ✅ |
| `EN_MAINTENANCE` | Travaux / indisponible | ✅ | ✅ | ❌ | ❌ |
| `DESACTIVEE` | Soft delete / hors service | ✅ | ✅ | ❌ | ❌ |

---

## Transitions de statut autorisées

| De → Vers | DISPONIBLE | OCCUPEE | EN_MAINTENANCE | DESACTIVEE |
|---|:---:|:---:|:---:|:---:|
| **DISPONIBLE** | — | auto¹ | ✅ | ✅ |
| **OCCUPEE** | ✅ auto¹ | — | ❌ | ❌ |
| **EN_MAINTENANCE** | ✅ | ❌ | — | ✅ |
| **DESACTIVEE** | ✅ | ❌ | ✅ | — |

> ¹ OCCUPEE est calculé automatiquement par le système de réservations (non encore implémenté).

---

## APIs disponibles

### Authentification

| Méthode | Route | Accès | Description |
|---|---|---|---|
| POST | `/api/auth/login` | Public | Connexion — retourne JWT (30 min) |
| POST | `/api/auth/logout` | Authentifié | Déconnexion + révocation JWT blacklist |
| POST | `/api/auth/register` | Public | Inscription, rôle auto selon domaine |
| POST | `/api/auth/forgot-password` | Public | Lien reset par email (30 min) |
| POST | `/api/auth/reset-password` | Public | Réinitialisation avec token |
| GET | `/api/user/profile` | Authentifié | Mon profil |
| PUT | `/api/user/password` | Authentifié | Changer le mot de passe |

### Salles

| Méthode | Route | Accès | Description |
|---|---|---|---|
| GET | `/api/rooms` | Authentifié | Liste paginée (filtrée selon rôle) |
| GET | `/api/rooms/available` | Authentifié | Salles DISPONIBLE uniquement |
| GET | `/api/rooms/stats` | Authentifié | Statistiques d'occupation |
| GET | `/api/rooms/search` | Authentifié | Recherche multi-critères (filtrée selon rôle) |
| GET | `/api/rooms/export` | Authentifié | Export CSV (filtré selon rôle) |
| GET | `/api/rooms/{id}` | Authentifié | Détail (404 si DESACTIVEE/EN_MAINTENANCE pour Étudiant/Professeur) |
| POST | `/api/rooms` | ADMIN/PERSONNEL | Créer une salle |
| PUT | `/api/rooms/{id}` | ADMIN/PERSONNEL | Modifier une salle |
| DELETE | `/api/rooms/{id}` | ADMIN/PERSONNEL | Désactiver (soft delete → DESACTIVEE) |
| PATCH | `/api/rooms/{id}/status` | ADMIN/PERSONNEL | Changer le statut (transitions vérifiées) |
| GET | `/api/rooms/{id}/status-history` | Authentifié | Historique des changements |
| GET | `/api/rooms/{id}/equipments` | Authentifié | Liste des équipements |
| POST | `/api/rooms/{id}/equipments` | ADMIN/PERSONNEL | Ajouter un équipement |
| PUT | `/api/rooms/{id}/equipments/{eid}` | ADMIN/PERSONNEL | Modifier un équipement |
| DELETE | `/api/rooms/{id}/equipments/{eid}` | ADMIN/PERSONNEL | Supprimer un équipement |

### Bâtiments

| Méthode | Route | Accès | Description |
|---|---|---|---|
| GET | `/api/buildings` | Authentifié | Liste des bâtiments |
| GET | `/api/buildings/{id}` | Authentifié | Détail d'un bâtiment |
| POST | `/api/buildings` | ADMIN/PERSONNEL | Créer un bâtiment |
| PUT | `/api/buildings/{id}` | ADMIN/PERSONNEL | Modifier un bâtiment |
| DELETE | `/api/buildings/{id}` | ADMIN/PERSONNEL | Supprimer un bâtiment |

---

## Comptes de test

| Email | Mot de passe | Rôle | Dashboard |
|---|---|---|---|
| `admin@smartcampus.ma` | `Admin@12345` | ADMIN | `/dashboard/admin` |
| `personnel@smartcampus.ma` | `Personnel@12345` | PERSONNEL | `/dashboard/personnel` |
| `professeur@smartcampus.ma` | `Professeur@12345` | PROFESSEUR | `/dashboard/professeur` |
| `etudiant@smartcampus.ma` | `Etudiant@12345` | ETUDIANT | `/dashboard/etudiant` |

---

## Ce qui reste à implémenter (hors scope Sprint 2)

| Fonctionnalité | Story | Notes |
|---|---|---|
| Système de réservations | — | Transition OCCUPEE automatique |
| Statistiques d'occupation réelles | SC-50 | Basé sur les réservations |
| Gestion des utilisateurs par l'Admin | SC-18 | CRUD utilisateurs, modification de rôle |
| Journal d'audit côté Admin | SC-94 | Interface pour consulter les logs |
| Notifications email | SC-13 | Email lors du verrouillage |
| Blacklist JWT multi-instance | RM-AUTH-07 | Remplacer ConcurrentHashMap par Redis |
| Dashboard Etudiant dynamique | — | Notes, agenda depuis une API |
| Dashboard Admin dynamique | — | Statistiques utilisateurs depuis une API |
