# SmartCampus

Plateforme de gestion universitaire — Spring Boot 4 · React 18 · MySQL 8 · JWT · Redis · Docker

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

Lance : backend (8083) + MySQL (3306) + Redis (6379) + MailHog (8025). Dans Docker Compose, la liste noire des JWT est stockée dans Redis.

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
| Mot de passe oublié | `/forgot-password` |
| Réinitialisation avec token / activation d'un compte créé par l'Admin | `/reset-password` |
| Confirmation de l'adresse d'un compte Admin (Sprint 5) | `/verify-email?token=...` |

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

**Ajouts du Sprint 5**

| Rôle | Fonctionnalité | Route |
|---|---|---|
| PERSONNEL | Tableau de bord du jour (demandes, planning, salles occupées, maintenance, signalements) | `/dashboard/personnel` |
| PERSONNEL | Validation groupée des demandes (cases à cocher) | `/demandes-reservations` |
| ADMIN | Tableau de bord (comptes, activité du jour, alertes de sécurité) | `/dashboard/admin` |
| ADMIN | Statistiques (occupation, heures de pointe, parts confirmées/refusées/expirées) | `/admin/stats` |
| ADMIN | Paramètres (délais, quotas, domaines email) | `/admin/settings` |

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

#### Ajouts du Sprint 5

| Méthode | Route | Accès | Description |
|---|---|---|---|
| POST | `/api/auth/verify-email` | Public | Confirmer l'adresse d'un compte Admin |
| POST | `/api/auth/resend-verification` | Public | Renvoyer le lien de confirmation |
| GET | `/api/auth/email-domains` | Public | Domaines email acceptés |
| GET | `/api/personnel/dashboard` | PERSONNEL | Tableau de bord du jour |
| POST | `/api/bookings/bulk-decision` | PERSONNEL | Confirmer ou refuser jusqu'à 50 demandes |
| GET / PUT | `/api/admin/settings` | ADMIN | Délais, quotas, domaines email (journalisé) |
| GET | `/api/admin/stats?from=&to=` | ADMIN | Statistiques d'occupation et de demandes |
| GET | `/api/admin/dashboard` | ADMIN | Comptes, activité du jour, alertes de sécurité |

La liste complète et à jour est dans `docs/CDC.md` (section 9) et dans Swagger.

---

## Limites connues

### Blacklist JWT (SC-16) — résolu au Sprint 5

`TokenBlacklistService` délègue à un stockage choisi par `APP_TOKEN_BLACKLIST_STORE` :

- `memory` (par défaut, développement et tests) : en mémoire, perdu au redémarrage ;
- `redis` (production et Docker Compose) : partagé entre instances et conservé au redémarrage. Seule l'empreinte SHA-256 du token est stockée, avec une durée de vie égale au temps restant avant son expiration.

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

Depuis le Sprint 5, l'Admin peut changer la liste des domaines et le rôle de chacun dans **Paramètres**. Un compte Admin doit confirmer son adresse par email avant de se connecter.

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

- **JWT stateless** — signé HS256, durée réglée par `jwt.expiration` (24 h pour le moment), révoqué à la déconnexion (Redis en production)
- **BCrypt** — hachage des mots de passe
- **Verrouillage** — compte bloqué 15 minutes après 5 échecs de connexion consécutifs
- **Reset token** — valable 30 minutes, usage unique
- **Messages génériques** — les erreurs ne révèlent jamais si un e-mail existe
- **Domaines institutionnels** — liste réglable par l'Admin
- **Comptes Admin** — adresse confirmée par email (lien 24 h) ; compte Admin principal créé au démarrage
- **HTTPS** — profil `prod` : port 8443, redirection HTTP → HTTPS, en-tête HSTS
- **D10** — les salles `DESACTIVEE` sont invisibles pour les étudiants et professeurs ; `EN_MAINTENANCE` est visible mais non réservable

---

## Lancer les tests

```powershell
cd backend
.\mvnw test -Dspring.profiles.active=test
```

Les tests utilisent H2 en mémoire — MySQL n'est pas requis.

Quelques tests tournent aussi sur un vrai **MySQL 8.4** et un vrai **Redis 7.4** grâce à Testcontainers (`MySqlContainerTest`, `RedisTokenBlacklistTest`). Ils ont besoin de Docker (Docker Desktop sous Windows) ; sans Docker, ils sont ignorés et le reste passe.

---

## Variables d'environnement

| Variable | Description |
|---|---|
| `DB_PASSWORD` | Mot de passe MySQL |
| `JWT_SECRET` | Clé secrète JWT encodée en Base64 (min 32 chars) |
| `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD` | Compte Admin principal créé au démarrage s'il n'existe pas (mot de passe fort exigé) |
| `APP_ADMIN_FIRST_NAME` / `APP_ADMIN_LAST_NAME` | Nom du compte Admin principal (facultatif) |
| `APP_DEMO_DATA` | `true` (défaut) crée les comptes et salles de test ; `false` en production |
| `APP_TOKEN_BLACKLIST_STORE` | `memory` (défaut) ou `redis` |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | Connexion Redis (défaut `localhost:6379`) |
| `APP_REQUIRE_HTTPS` | `true` redirige HTTP vers HTTPS et ajoute HSTS (défaut `false`, `true` en `prod`) |
| `SPRING_PROFILES_ACTIVE` | `prod` pour la mise en production |
| `SSL_KEYSTORE_PATH` / `SSL_KEYSTORE_PASSWORD` / `SSL_KEY_ALIAS` / `SSL_ENABLED` | Certificat HTTPS (profil `prod`) |
| `DB_URL` / `DB_USERNAME` | Base MySQL (profil `prod`) |
| `MAIL_HOST` / `MAIL_PORT` / `MAIL_USERNAME` / `MAIL_PASSWORD` | Serveur d'emails réel (profil `prod`) |
| `SWAGGER_ENABLED` | `true` pour garder Swagger en production (désactivé par défaut) |

Ces variables peuvent aussi être mises dans un fichier `.env` au format `CLE=valeur`, placé dans le dossier d'où l'application est lancée (`backend/`) : il est lu au démarrage. Ne jamais le committer.

---

## Mise en production (Sprint 5)

1. **Certificat HTTPS.** Pour un essai, créer un certificat auto-signé :

   ```powershell
   keytool -genkeypair -alias smartcampus -keyalg RSA -keysize 2048 -validity 365 `
     -storetype PKCS12 -keystore smartcampus.p12 -dname "CN=smartcampus.local"
   ```

   En vrai déploiement, utiliser un certificat d'une autorité (Let's Encrypt par exemple), ou terminer le TLS sur un proxy (Nginx, Traefik) et lancer l'application avec `SSL_ENABLED=false` : l'en-tête `X-Forwarded-Proto` est pris en compte.

2. **Variables.** `SPRING_PROFILES_ACTIVE=prod`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `SSL_KEYSTORE_PATH=file:/chemin/smartcampus.p12`, `SSL_KEYSTORE_PASSWORD`, `REDIS_HOST`, `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`, et les variables `MAIL_*`.

3. **Lancer.** L'application écoute en HTTPS sur le port 8443. Aucune donnée de démonstration n'est créée ; le compte Admin principal l'est au premier démarrage. Se connecter avec ce compte, puis régler les délais, quotas et domaines dans **Paramètres**.

---

## Documentation complémentaire

| Fichier | Contenu |
|---|---|
| `README_AICHA.md` | Détail complet du Sprint 2 backend (Membre 1) |
| `frontend/README.md` | Documentation complète du frontend |
| `http://localhost:8083/swagger-ui.html` | Documentation interactive de l'API |
