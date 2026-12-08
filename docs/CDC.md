# SmartCampus — Cahier des charges (CDC)

> **Version :** 2.1  
> **Dernière mise à jour :** Décembre 2026  
> **Statut :** Sprint 2 finalisé

---

## 1. Présentation du projet

SmartCampus est une plateforme web de gestion des services d'un campus universitaire.  
Elle permet à quatre types d'utilisateurs (Étudiant, Professeur, Personnel, Admin) d'accéder à des fonctionnalités adaptées à leur rôle, notamment la gestion des salles et l'authentification sécurisée.

---

## 2. Stack technique

| Composant | Technologie |
|---|---|
| Backend | Java 21, Spring Boot 4, Spring Security, Spring Data JPA |
| Base de données | MySQL 8.4 (prod), H2 (tests) |
| Authentification | JWT (jjwt 0.12.6), BCrypt |
| Frontend | React 18, Vite 5, Axios |
| Tests | JUnit 5, Mockito, Spring Boot Test |
| CI/CD | Jenkins, Docker, Docker Compose |
| Documentation | OpenAPI 3 (SpringDoc 2.8.9) |
| Email (dev) | MailHog |

---

## 3. Règles d'authentification (RM-AUTH)

| Règle | Description | Statut |
|---|---|---|
| RM-AUTH-01 | Rôle attribué automatiquement selon le domaine email | ✅ |
| RM-AUTH-02 | Email hors domaine institutionnel → 400 Bad Request | ✅ |
| RM-AUTH-03 | Email déjà utilisé → 409 Conflict | ✅ |
| RM-AUTH-04 | Mot de passe : min 8 car., 1 maj., 1 min., 1 chiffre, 1 symbole | ✅ |
| RM-AUTH-05 | Mot de passe haché BCrypt (coût >= 10) | ✅ |
| RM-AUTH-06 | JWT durée de vie 30 minutes | ✅ |
| RM-AUTH-07 | JWT invalidé à la déconnexion (blacklist en mémoire) | ✅ |
| RM-AUTH-08 | Messages d'erreur identiques (anti-énumération) | ✅ |
| RM-AUTH-09 | 5 échecs → verrouillage temporaire 15 minutes | ✅ |
| RM-AUTH-10 | Compteur remis à zéro après connexion réussie | ✅ |
| RM-AUTH-11 | Token de réinitialisation : unique, 30 min, usage unique | ✅ |
| RM-AUTH-12 | Admin ne peut pas modifier son propre rôle | 🔜 Sprint 3 |
| RM-AUTH-13 | Changement de rôle journalisé + invalide sessions | 🔜 Sprint 3 |
| RM-AUTH-14 | Seul Admin peut modifier le rôle | 🔜 Sprint 3 |
| RM-AUTH-15 | Routes publiques limitées (register, login, reset, doc) | ✅ |

### Attribution automatique du rôle (RM-AUTH-01)

| Email | Rôle |
|---|---|
| `xxx@etu.univ.fr` | ETUDIANT |
| `prof.xxx@univ.fr` | PROFESSEUR |
| `personnel.xxx@univ.fr` | PERSONNEL |
| `xxx@admin.univ.fr` | ADMIN |
| `admin@smartcampus.ma` | ADMIN (legacy) |
| `personnel@smartcampus.ma` | PERSONNEL (legacy) |
| `professeur@smartcampus.ma` | PROFESSEUR (legacy) |
| `xxx@smartcampus.ma` | ETUDIANT (legacy) |
| Tout autre domaine | 400 Bad Request (RM-AUTH-02) |

---

## 4. Règles de gestion des salles (RM-ROOM)

| Règle | Description | Statut |
|---|---|---|
| RM-ROOM-01 | Unicité (numéro + bâtiment) | ✅ |
| RM-ROOM-02 | Statut par défaut = DISPONIBLE | ✅ |
| RM-ROOM-03 | Statuts : DISPONIBLE, OCCUPEE, EN_MAINTENANCE, DESACTIVEE | ✅ |
| RM-ROOM-04 | OCCUPEE → EN_MAINTENANCE : interdit | ✅ |
| RM-ROOM-05 | DESACTIVEE → OCCUPEE : interdit | ✅ |
| RM-ROOM-06 | Visibilité selon le rôle (voir section 5) | ✅ |
| RM-ROOM-07 | Désactivation avec réservations futures → avertissement | 🔜 Sprint 3 |
| RM-ROOM-08 | Tout changement de statut tracé dans l'historique | ✅ |
| RM-ROOM-09 | Pas de suppression physique — soft delete via DESACTIVEE | ✅ |
| RM-ROOM-10 | Modification salle n'annule pas les réservations (avertissement) | 🔜 Sprint 3 |

### Transitions de statut autorisées (RM-ROOM-03/04/05)

| De → Vers | DISPONIBLE | OCCUPEE | EN_MAINTENANCE | DESACTIVEE |
|---|:---:|:---:|:---:|:---:|
| **DISPONIBLE** | — | auto¹ | ✅ | ✅ |
| **OCCUPEE** | ✅ auto¹ | — | ❌ | ❌ |
| **EN_MAINTENANCE** | ✅ | ❌ | — | ✅ |
| **DESACTIVEE** | ✅ | ❌ | ✅ | — |

> ¹ OCCUPEE est calculé automatiquement par le système de réservations (Sprint 3).

---

## 5. Visibilité des salles par rôle (RM-ROOM-06)

### 5.1 Étudiant

L'étudiant voit uniquement les salles avec statut **`DISPONIBLE`** et **`OCCUPEE`**.

- `DISPONIBLE` : salle libre, l'étudiant peut la consulter
- `OCCUPEE` : salle prise — l'étudiant sait qu'elle existe mais est actuellement utilisée

> **Note :** Les statuts `EN_MAINTENANCE` et `DESACTIVEE` restent **invisibles** pour l'étudiant.
> Toute requête sur une salle `EN_MAINTENANCE` ou `DESACTIVEE` retourne **404 Not Found**.

### 5.2 Professeur

Le professeur voit uniquement les salles avec statut **`DISPONIBLE`** et **`OCCUPEE`**.

- `DISPONIBLE` : salle consultable et potentiellement réservable
- `OCCUPEE` : salle prise — le professeur sait qu'elle existe mais est en cours d'utilisation

> **Note :** Les statuts `EN_MAINTENANCE` et `DESACTIVEE` restent **invisibles** pour le professeur.
> Toute requête sur une salle `EN_MAINTENANCE` ou `DESACTIVEE` retourne **404 Not Found**.

### 5.3 Personnel

Le personnel voit **tous les statuts** : DISPONIBLE, OCCUPEE, EN_MAINTENANCE, DESACTIVEE.  
Il peut créer, modifier, désactiver les salles et changer leur statut.

### 5.4 Admin

L'admin voit **tous les statuts** et dispose de tous les droits du personnel, plus la gestion des utilisateurs (Sprint 3).

### Tableau récapitulatif

| Statut | ETUDIANT | PROFESSEUR | PERSONNEL | ADMIN |
|---|:---:|:---:|:---:|:---:|
| DISPONIBLE | ✅ | ✅ | ✅ | ✅ |
| OCCUPEE | ✅ | ✅ | ✅ | ✅ |
| EN_MAINTENANCE | ❌ → 404 | ❌ → 404 | ✅ | ✅ |
| DESACTIVEE | ❌ → 404 | ❌ → 404 | ✅ | ✅ |

---

## 6. Règles d'accès et de rôles (RM-ACC)

| Règle | Description | Statut |
|---|---|---|
| RM-ACC-01 | Hiérarchie Étudiant → Professeur → Personnel → Admin | ✅ |
| RM-ACC-02 | ETUDIANT sur route Admin → 403 | ✅ |
| RM-ACC-03 | Sans JWT sur route protégée → 401/403 | ✅ |
| RM-ACC-04 | Admin ne peut pas modifier son propre rôle | 🔜 Sprint 3 |
| RM-ACC-05 | Visiteur = routes publiques uniquement | ✅ |

### Droits par opération

| Opération | ETUDIANT | PROFESSEUR | PERSONNEL | ADMIN |
|---|:---:|:---:|:---:|:---:|
| Consulter les salles DISPONIBLE/OCCUPEE | ✅ | ✅ | ✅ | ✅ |
| Consulter les salles EN_MAINTENANCE/DESACTIVEE | ❌ | ❌ | ✅ | ✅ |
| Exporter le catalogue CSV | ✅* | ✅* | ✅ | ✅ |
| Créer / modifier une salle | ❌ | ❌ | ✅ | ✅ |
| Désactiver une salle | ❌ | ❌ | ✅ | ✅ |
| Changer le statut | ❌ | ❌ | ✅ | ✅ |
| Gérer les équipements | ❌ | ❌ | ✅ | ✅ |
| Gérer les bâtiments | ❌ | ❌ | ✅ | ✅ |

> *Export CSV filtré : ETUDIANT et PROFESSEUR n'exportent que les salles DISPONIBLE et OCCUPEE.

---

## 7. Règles de sécurité (RM-SEC)

| Règle | Description | Statut |
|---|---|---|
| RM-SEC-01 | Validation serveur de toutes les entrées | ✅ |
| RM-SEC-02 | Pas de détails techniques dans les erreurs | ✅ |
| RM-SEC-03 | Secrets via variables d'environnement | ✅ |
| RM-SEC-04 | Journalisation des actions sensibles | ✅ |
| RM-SEC-05 | Journal : utilisateur, action, date/heure, IP, état avant/après | ✅ |
| RM-SEC-06 | Pas de données personnelles dans les logs (masquage email) | ✅ |
| RM-SEC-07 | HTTPS en production | 🔜 Déploiement |
| RM-SEC-08 | Données de test fictives | ✅ |

---

## 8. Limites connues

### Blacklist JWT (RM-AUTH-07)

La blacklist JWT est implémentée en mémoire (`ConcurrentHashMap`).

- **Limite 1 :** tokens perdus au redémarrage de l'application
- **Limite 2 :** non partagée entre plusieurs instances (scaling horizontal)
- **Solution prévue Sprint 5 :** migrer vers Redis ou table BDD `invalidated_tokens`

### Réservations

Le système de réservations (passage automatique en OCCUPEE, règles RM-ROOM-07/10) est prévu pour le **Sprint 3**.

---

## 9. Endpoints API

Documentation interactive disponible après démarrage :
```
http://localhost:8083/swagger-ui.html
```

### Auth

| Méthode | Route | Accès | Description |
|---|---|---|---|
| POST | `/api/auth/login` | Public | Connexion — JWT 30 min |
| POST | `/api/auth/logout` | Authentifié | Déconnexion + révocation JWT |
| POST | `/api/auth/register` | Public | Inscription, rôle auto |
| POST | `/api/auth/forgot-password` | Public | Lien reset 30 min |
| POST | `/api/auth/reset-password` | Public | Réinitialisation avec token |

### Salles

| Méthode | Route | Accès | Description |
|---|---|---|---|
| GET | `/api/rooms` | Authentifié | Liste paginée (filtrée selon rôle) |
| GET | `/api/rooms/available` | Authentifié | DISPONIBLE uniquement |
| GET | `/api/rooms/stats` | Authentifié | Statistiques d'occupation |
| GET | `/api/rooms/search` | Authentifié | Recherche multi-critères |
| GET | `/api/rooms/export` | Authentifié | Export CSV |
| GET | `/api/rooms/{id}` | Authentifié | Détail (404 si invisible pour le rôle) |
| POST | `/api/rooms` | ADMIN/PERSONNEL | Créer |
| PUT | `/api/rooms/{id}` | ADMIN/PERSONNEL | Modifier |
| DELETE | `/api/rooms/{id}` | ADMIN/PERSONNEL | Désactiver (soft delete) |
| PATCH | `/api/rooms/{id}/status` | ADMIN/PERSONNEL | Changer statut |
| GET | `/api/rooms/{id}/status-history` | Authentifié | Historique |
| GET | `/api/rooms/{id}/equipments` | Authentifié | Équipements |
| POST | `/api/rooms/{id}/equipments` | ADMIN/PERSONNEL | Ajouter équipement |
| PUT | `/api/rooms/{id}/equipments/{eid}` | ADMIN/PERSONNEL | Modifier équipement |
| DELETE | `/api/rooms/{id}/equipments/{eid}` | ADMIN/PERSONNEL | Supprimer équipement |

### Bâtiments

| Méthode | Route | Accès | Description |
|---|---|---|---|
| GET | `/api/buildings` | Authentifié | Liste |
| GET | `/api/buildings/{id}` | Authentifié | Détail |
| POST | `/api/buildings` | ADMIN/PERSONNEL | Créer |
| PUT | `/api/buildings/{id}` | ADMIN/PERSONNEL | Modifier |
| DELETE | `/api/buildings/{id}` | ADMIN/PERSONNEL | Supprimer |
