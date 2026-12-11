# SmartCampus

Plateforme de gestion universitaire — Spring Boot 4 · React 18 · MySQL 8 · JWT · Docker

---

## Structure du projet

```
SmartCampus_Project/
├── backend/          ← API REST Spring Boot
├── frontend/         ← Interface React (Vite)
├── docker-compose.yml
├── Jenkinsfile
├── .env
└── README.md
```

---

## Démarrage rapide

### Prérequis

- Java 21+ (testé avec Java 23)
- Node.js 18+
- MySQL 8 en cours d'exécution sur le port 3306

### 1. Lancer le backend

```powershell
cd backend
$env:DB_PASSWORD = "Aicha@2001"
$env:JWT_SECRET  = "c21hcnRjYW1wdXMtc2VjcmV0LWtleS0zMmNoYXJzISE="
.\mvnw spring-boot:run
```

Backend disponible sur **http://localhost:8083**

### 2. Lancer le frontend

```powershell
cd frontend
npm install
npm run dev
```

Frontend disponible sur **http://localhost:3000**

### 3. Avec Docker Compose (optionnel)

```powershell
# depuis la racine du projet
docker-compose up -d
```

Lance : backend (8083) + MySQL (3306) + MailHog (8025)

---

## Comptes de test

| Email | Mot de passe | Rôle | Dashboard |
|---|---|---|---|
| `admin@smartcampus.ma` | `Admin@12345` | ADMIN | `/dashboard/admin` |
| `personnel@smartcampus.ma` | `Personnel@12345` | PERSONNEL | `/dashboard/personnel` |
| `professeur@smartcampus.ma` | `Professeur@12345` | PROFESSEUR | `/dashboard/professeur` |
| `etudiant@smartcampus.ma` | `Etudiant@12345` | ETUDIANT | `/dashboard/etudiant` |

---

## Fonctionnalités par rôle

### 🔓 Public (sans connexion)

| Fonctionnalité | Route |
|---|---|
| Page d'accueil | `/` |
| Connexion | `/login` |
| Inscription | `/register` |
| Mot de passe oublié | `/forgot-password` |
| Réinitialisation avec token | `/reset-password` |

### 🛡️ ADMIN & 👨‍🏫 PERSONNEL

| Fonctionnalité | Route |
|---|---|
| Dashboard dédié | `/dashboard/admin` ou `/dashboard/personnel` |
| Profil + changement mot de passe | `/profile` |
| Catalogue des salles (toutes) | `/rooms` |
| Recherche avec filtres | `/rooms?keyword=...` |
| Détail complet d'une salle | `/rooms/:id` |
| Créer une salle | `/rooms/new` |
| Modifier une salle | `/rooms/:id/edit` |
| Supprimer une salle | via `/rooms` |
| Changer le statut d'une salle | via `/rooms/:id` |
| Historique des statuts | via `/rooms/:id` |
| Gérer les équipements | via `/rooms/:id` |
| Gérer les bâtiments | `/buildings` |
| Export CSV | `/rooms` → bouton |

### 👨‍🔬 PROFESSEUR

| Fonctionnalité | Route |
|---|---|
| Dashboard + salles disponibles | `/dashboard/professeur` |
| Profil + changement mot de passe | `/profile` |
| Catalogue des salles (lecture) | `/rooms` |
| Recherche avec filtres | `/rooms/search` |
| Détail d'une salle (lecture) | `/rooms/:id` |
| Consulter les bâtiments | `/buildings` |
| Export CSV | `/rooms` → bouton |

### 🎓 ETUDIANT

| Fonctionnalité | Route |
|---|---|
| Dashboard (agenda, modules) | `/dashboard/etudiant` |
| Profil + changement mot de passe | `/profile` |
| Catalogue des salles (EN_MAINTENANCE/DESACTIVEE masquées) | `/rooms` |
| Recherche avec filtres | `/rooms/search` |
| Détail d'une salle (EN_MAINTENANCE/DESACTIVEE → 404) | `/rooms/:id` |
| Consulter les bâtiments | `/buildings` |
| Export CSV (sans EN_MAINTENANCE/DESACTIVEE) | `/rooms` → bouton |

---

## API REST

Documentation Swagger disponible après démarrage :
```
http://localhost:8083/swagger-ui.html
```

### Endpoints principaux

| Méthode | Route | Accès | Description |
|---|---|---|---|
| POST | `/api/auth/login` | Public | Connexion |
| POST | `/api/auth/logout` | Authentifié | Déconnexion |
| POST | `/api/auth/register` | Public | Inscription |
| POST | `/api/auth/forgot-password` | Public | Mot de passe oublié |
| POST | `/api/auth/reset-password` | Public | Réinitialisation |
| GET | `/api/user/profile` | Authentifié | Mon profil |
| PUT | `/api/user/password` | Authentifié | Changer le mot de passe |
| GET | `/api/rooms` | Authentifié | Liste paginée des salles |
| GET | `/api/rooms/search` | Authentifié | Recherche multi-critères |
| GET | `/api/rooms/{id}` | Authentifié | Détail d'une salle |
| POST | `/api/rooms` | ADMIN/PERSONNEL | Créer une salle |
| PUT | `/api/rooms/{id}` | ADMIN/PERSONNEL | Modifier une salle |
| DELETE | `/api/rooms/{id}` | ADMIN/PERSONNEL | Supprimer une salle |
| PATCH | `/api/rooms/{id}/status` | ADMIN/PERSONNEL | Changer le statut |
| GET | `/api/rooms/{id}/status-history` | Authentifié | Historique des statuts |
| GET | `/api/rooms/{id}/equipments` | Authentifié | Équipements d'une salle |
| POST | `/api/rooms/{id}/equipments` | ADMIN/PERSONNEL | Ajouter un équipement |
| PUT | `/api/rooms/{id}/equipments/{eid}` | ADMIN/PERSONNEL | Modifier un équipement |
| DELETE | `/api/rooms/{id}/equipments/{eid}` | ADMIN/PERSONNEL | Supprimer un équipement |
| GET | `/api/rooms/export` | Authentifié | Export CSV |
| GET | `/api/buildings` | Authentifié | Liste des bâtiments |
| POST | `/api/buildings` | ADMIN/PERSONNEL | Créer un bâtiment |
| PUT | `/api/buildings/{id}` | ADMIN/PERSONNEL | Modifier un bâtiment |
| DELETE | `/api/buildings/{id}` | ADMIN/PERSONNEL | Supprimer un bâtiment |

---

## Limites connues

### Blacklist JWT en mémoire (SC-16)

La révocation de token à la déconnexion est implémentée via un `ConcurrentHashMap` en mémoire dans `TokenBlacklistService`.

**Deux limites à connaître :**

1. **Perte au redémarrage** — les tokens révoqués sont perdus si l'application redémarre. Un utilisateur déconnecté peut réutiliser son ancien token jusqu'à son expiration naturelle (30 min).
2. **Non partagé entre instances** — en déploiement multi-instance (scaling horizontal), un token révoqué sur une instance reste valide sur les autres.

**Solution prévue (Sprint 5)** — migrer vers Redis ou une table BDD `invalidated_tokens(token_hash, expires_at)`.

### Attribution des rôles (SC-15 / RM-AUTH-01)

Les rôles sont attribués automatiquement selon le domaine et le préfixe de l'email à l'inscription :

| Email | Rôle attribué |
|---|---|
| `xxx@etu.univ.fr` | ETUDIANT |
| `prof.xxx@univ.fr` | PROFESSEUR |
| `personnel.xxx@univ.fr` | PERSONNEL |
| `xxx@admin.univ.fr` | ADMIN |
| `admin@smartcampus.ma` | ADMIN (legacy) |
| `personnel@smartcampus.ma` | PERSONNEL (legacy) |
| `professeur@smartcampus.ma` | PROFESSEUR (legacy) |
| `xxx@smartcampus.ma` | ETUDIANT (legacy) |
| Tout autre domaine | 400 Bad Request |

---

## Architecture backend

```
backend/src/main/java/com/smartcampus/smartcampus/
├── config/
│   ├── DataInitializer.java     ← Seed rôles, comptes test, bâtiments, salles
│   └── OpenApiConfig.java       ← Swagger v2.0.0
├── controller/
│   ├── AuthController.java      ← /api/auth/*
│   ├── UserController.java      ← /api/user/*
│   ├── RoomController.java      ← /api/rooms/*
│   ├── RoomCsvController.java   ← /api/rooms/export
│   ├── BuildingController.java  ← /api/buildings/*
│   ├── EquipmentController.java ← /api/rooms/{id}/equipments/*
│   ├── AdminController.java
│   ├── EtudiantController.java
│   ├── PersonnelController.java
│   └── ProfesseurController.java
├── dto/                         ← Records Java (requêtes / réponses)
├── entity/
│   ├── User.java
│   ├── Role.java
│   ├── Room.java
│   ├── Building.java
│   ├── Equipment.java
│   ├── RoomStatus.java          ← DISPONIBLE, OCCUPEE, EN_MAINTENANCE, DESACTIVEE
│   ├── RoomType.java            ← AMPHITHEATRE, SALLE_TP, SALLE_COURS, ...
│   ├── RoomStatusHistory.java
│   ├── AuditLog.java
│   └── PasswordResetToken.java
├── exception/                   ← GlobalExceptionHandler + exceptions métier
├── repository/                  ← Interfaces JPA
├── security/
│   ├── SecurityConfig.java
│   └── JwtAuthenticationFilter.java
└── service/
    ├── AuthService.java
    ├── UserService.java
    ├── JwtService.java
    ├── EmailService.java
    ├── AuditService.java
    ├── RoomService.java
    ├── BuildingService.java
    └── EquipmentService.java
```

---

## Architecture frontend

```
frontend/src/
├── components/
│   └── Navbar.jsx               ← Navbar commune (liens actifs, rôle, déconnexion)
├── pages/
│   ├── Home.jsx                 ← Accueil public
│   ├── Login.jsx                ← Connexion → redirection par rôle
│   ├── Register.jsx             ← Inscription
│   ├── ForgotPassword.jsx
│   ├── ResetPassword.jsx
│   ├── Profile.jsx              ← Profil + changement mot de passe
│   ├── Dashboard.jsx            ← Dashboard générique (fallback)
│   ├── DashboardAdmin.jsx       ← Espace ADMIN
│   ├── DashboardPersonnel.jsx   ← Espace PERSONNEL + stats temps réel
│   ├── DashboardProfesseur.jsx  ← Espace PROFESSEUR + salles disponibles
│   ├── DashboardEtudiant.jsx    ← Espace ETUDIANT
│   ├── Rooms.jsx                ← Catalogue + recherche + export
│   ├── RoomDetail.jsx           ← Détail + équipements + statut + historique
│   ├── RoomManage.jsx           ← Formulaire création / modification
│   └── Buildings.jsx            ← Gestion des bâtiments
└── services/
    └── api.js                   ← authAPI, userAPI, roomAPI,
                                    buildingAPI, equipmentAPI,
                                    adminAPI, etudiantAPI,
                                    personnelAPI, professeurAPI
```

---

## Sécurité

- **JWT stateless** — token valide 1 heure, signé HS256
- **BCrypt** — hachage des mots de passe
- **Verrouillage** — compte bloqué après 3 échecs de connexion consécutifs
- **Reset token** — valable 15 minutes, usage unique
- **Messages génériques** — les erreurs ne révèlent jamais si un e-mail existe
- **Domaine institutionnel** — inscription réservée à `@smartcampus.ma`
- **SC-21** — les salles `EN_MAINTENANCE` et `DESACTIVEE` sont invisibles pour les étudiants et professeurs

---

## Lancer les tests

```powershell
cd backend
.\mvnw test -Dspring.profiles.active=test
```

Les tests utilisent H2 en mémoire — MySQL n'est pas requis.

---

## Variables d'environnement

| Variable | Description |
|---|---|
| `DB_PASSWORD` | Mot de passe MySQL |
| `JWT_SECRET` | Clé secrète JWT encodée en Base64 (min 32 chars) |

Copier `.env.example` en `.env` et remplir les valeurs.

---

## Documentation complémentaire

| Fichier | Contenu |
|---|---|
| `README_AICHA.md` | Détail complet du Sprint 2 backend (Membre 1) |
| `frontend/README.md` | Documentation complète du frontend |
| `http://localhost:8083/swagger-ui.html` | Documentation interactive de l'API |
