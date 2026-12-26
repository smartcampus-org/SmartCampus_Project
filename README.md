# SmartCampus

SmartCampus est une application web de gestion des salles d'un campus universitaire. Elle permet de consulter les salles, de les réserver, de signaler un problème et d'administrer les comptes. Chaque utilisateur a un rôle (Étudiant, Professeur, Personnel ou Administrateur) et ne voit que les écrans de ce rôle.

> Ce document décrit l'application telle qu'elle existe dans le code au 25 décembre 2026.

## Sommaire

1. [Objectif du projet](#1-objectif-du-projet)
2. [Rôles et droits](#2-rôles-et-droits)
3. [Fonctionnalités](#3-fonctionnalités)
4. [Règles de gestion](#4-règles-de-gestion)
5. [Technologies](#5-technologies)
6. [Architecture](#6-architecture)
7. [Modèle de données](#7-modèle-de-données)
8. [Sécurité](#8-sécurité)
9. [Installation et lancement](#9-installation-et-lancement)
10. [Pages de l'application](#10-pages-de-lapplication)
11. [API REST](#11-api-rest)
12. [Tests](#12-tests)
13. [Déploiement et DevOps](#13-déploiement-et-devops)
14. [Limites connues](#14-limites-connues)
15. [Autres documents](#15-autres-documents)

---

## 1. Objectif du projet

L'application répond à quatre besoins :

- **Trouver une salle** : catalogue unique avec les bâtiments, la capacité, les équipements et l'état de chaque salle.
- **Réserver sans conflit** : le système refuse les créneaux qui se chevauchent et gère une liste d'attente.
- **Suivre les problèmes** : un étudiant ou un professeur signale une panne, et le Personnel la traite.
- **Superviser** : l'Administrateur gère les comptes, consulte les statistiques et le journal de sécurité.

---

## 2. Rôles et droits

| Rôle | Mission |
|---|---|
| **Étudiant** | Consulte les salles, demande une réservation (validée par le Personnel), signale un problème |
| **Professeur** | Consulte les salles, réserve avec confirmation immédiate, signale un problème |
| **Personnel** | Gère les salles, bâtiments et équipements, valide les demandes, traite les signalements |
| **Administrateur** | Gère les comptes et les rôles, règle les paramètres, consulte les statistiques et le journal |

L'Administrateur supervise : il **ne gère pas** les salles et **ne réserve pas**.

| Action | Étudiant | Professeur | Personnel | Admin |
|---|:---:|:---:|:---:|:---:|
| Consulter les salles, les bâtiments et les équipements | ✅ | ✅ | ✅ | ✅ |
| Voir les salles désactivées | ❌ | ❌ | ✅ | ✅ |
| Exporter les salles en CSV | ✅ | ✅ | ✅ | ✅ |
| Créer, modifier ou désactiver une salle, changer son statut | ❌ | ❌ | ✅ | ❌ |
| Gérer les bâtiments et les équipements | ❌ | ❌ | ✅ | ❌ |
| Réserver une salle | ✅ à valider | ✅ immédiat | ✅ immédiat | ❌ |
| S'inscrire en liste d'attente | ✅ | ✅ prioritaire | ✅ prioritaire | ❌ |
| Valider ou refuser les demandes | ❌ | ❌ | ✅ | ❌ |
| Signaler un problème | ✅ | ✅ | ❌ | ❌ |
| Traiter les signalements | ❌ | ❌ | ✅ | ❌ |
| Recevoir des notifications | ✅ | ✅ | ✅ | ✅ |
| Gérer les utilisateurs, les rôles et les paramètres | ❌ | ❌ | ❌ | ✅ |
| Consulter les statistiques et le journal de sécurité | ❌ | ❌ | ❌ | ✅ |

---

## 3. Fonctionnalités

### 3.1 Comptes et connexion

- Connexion par e-mail et mot de passe, puis redirection vers le tableau de bord du rôle.
- **Pas d'inscription publique** : seul l'Administrateur crée les comptes. L'utilisateur reçoit par e-mail un lien d'activation pour choisir son mot de passe.
- Mot de passe oublié : lien de réinitialisation envoyé par e-mail.
- Consultation du profil et changement du mot de passe.
- Déconnexion avec révocation du jeton côté serveur.

### 3.2 Salles, bâtiments et équipements

- Catalogue paginé, avec recherche par mot-clé, statut, type, bâtiment et capacité minimale.
- Fiche d'une salle : informations, équipements, historique des statuts et formulaire de réservation.
- Liste des bâtiments, avec un accès direct aux salles de chacun.
- Export du catalogue en CSV, lisible dans Excel.
- Pour le Personnel : création et modification des salles, changement de statut, gestion des bâtiments et des équipements (nom, catégorie, quantité, état, notes).

Types de salle : amphithéâtre, salle de TP, salle de cours, laboratoire, salle de réunion, bureau, autre.

### 3.3 Réservations

- Réservation d'un créneau depuis la fiche d'une salle, avec vérification de la disponibilité pendant la saisie.
- **Mes réservations** : liste filtrable par statut. Une demande en attente peut être modifiée (créneau et motif) ou annulée ; une réservation confirmée peut seulement être annulée.
- **Historique** : réservations passées, filtrables par date et par salle.
- **Liste d'attente** : inscription quand le créneau est pris, affichage du rang, possibilité de la quitter.
- **Demandes à valider** (Personnel) : confirmation ou refus, une par une ou par lot de 50 au maximum. Le motif du refus est obligatoire et transmis à l'étudiant.
- Expiration automatique des demandes restées sans réponse.

### 3.4 Notifications

- Cloche dans la barre de navigation avec le nombre de notifications non lues, actualisé toutes les 30 secondes.
- Chaque notification est aussi envoyée par e-mail lorsque l'envoi est activé.
- Marquage comme lue, une par une ou toutes à la fois.

Une notification est envoyée quand :

- une demande est enregistrée, confirmée, refusée ou expirée ;
- une réservation est annulée parce que la salle n'est plus disponible ;
- un créneau attendu se libère, ou la liste d'attente est fermée ;
- un signalement change de statut ;
- un rôle est modifié ou un compte réactivé.

### 3.5 Signalement de problèmes

- L'Étudiant ou le Professeur signale un problème sur une salle ou sur un équipement précis, avec une catégorie et une description.
- Catégories : équipement, informatique et réseau, électricité, chauffage et climatisation, mobilier, propreté, sécurité, autre.
- L'auteur suit l'avancement dans **Mes signalements**.
- Le Personnel prend en charge le signalement, ajoute un commentaire et le marque résolu.
- Le Personnel peut aussi marquer l'équipement en panne (la salle reste réservable) ou mettre la salle en maintenance.

### 3.6 Tableaux de bord

| Rôle | Contenu |
|---|---|
| Étudiant | Accès rapides à ses services |
| Professeur | Accès rapides et salles disponibles |
| Personnel | Demandes en attente, planning du jour, salles occupées, salles en maintenance, signalements, équipements en panne (actualisé toutes les 60 secondes) |
| Administrateur | Nombre de comptes, comptes verrouillés, réservations du jour, demandes en attente, signalements, échecs de connexion et alertes de sécurité |

### 3.7 Administration

- **Utilisateurs** : recherche et filtres, création de compte, fiche détaillée, désactivation, réactivation, déverrouillage, changement de rôle, envoi d'un lien de réinitialisation.
- **Statistiques** sur une période choisie : utilisateurs par rôle, taux d'occupation par salle et par bâtiment, heures de pointe, jours les plus chargés, part des demandes confirmées, refusées et expirées, salles les plus et les moins utilisées.
- **Paramètres** : délais de réservation, quotas et domaines e-mail acceptés, modifiables sans redémarrer l'application.
- **Journal de sécurité** : actions sensibles avec auteur, date, adresse IP, résultat et état avant/après, filtrables et exportables en CSV.

---

## 4. Règles de gestion

### Statuts d'une salle

| Statut | Signification | Réservable |
|---|---|:---:|
| `DISPONIBLE` | Salle en service | ✅ |
| `OCCUPEE` | Une réservation confirmée est en cours | ✅ sur un autre créneau |
| `EN_MAINTENANCE` | Visible par tous | ❌ |
| `DESACTIVEE` | Cachée aux étudiants et aux professeurs | ❌ |

- `OCCUPEE` n'est jamais enregistré ni choisi à la main : il est calculé à partir des réservations.
- Une salle n'est pas effacée de la base quand on la supprime : elle passe en `DESACTIVEE`.
- Une salle occupée ne peut pas passer en maintenance ni être désactivée.
- S'il existe des réservations futures, le Personnel doit confirmer le changement. Elles sont alors annulées et leurs auteurs prévenus.
- Le numéro d'une salle est unique dans son bâtiment.

### Cycle de vie d'une réservation

```mermaid
stateDiagram-v2
    [*] --> EN_ATTENTE : demande d'un étudiant
    [*] --> CONFIRMEE : réservation d'un professeur ou du Personnel
    EN_ATTENTE --> CONFIRMEE : validée par le Personnel
    EN_ATTENTE --> REFUSEE : refusée, ou priorité enseignant
    EN_ATTENTE --> EXPIREE : sans réponse à temps
    EN_ATTENTE --> ANNULEE : annulée avant le début
    CONFIRMEE --> ANNULEE : annulée avant le début
```

- Deux réservations en attente ou confirmées ne peuvent pas se chevaucher dans la même salle.
- **Priorité enseignant** : si un professeur ou un membre du Personnel réserve un créneau pris uniquement par des demandes étudiantes encore en attente, celles-ci sont refusées automatiquement et les étudiants prévenus. Une réservation déjà confirmée n'est jamais remplacée.
- **Liste d'attente** : quand un créneau se libère, les professeurs et le Personnel passent d'abord, puis les étudiants, dans l'ordre d'inscription.
- Pour changer de salle, il faut annuler la réservation et en faire une nouvelle.

### Délais et quotas

Ces valeurs par défaut sont modifiables par l'Administrateur.

| Règle | Valeur | S'applique à |
|---|---|---|
| Délai minimum avant le début | 4 h | Étudiant |
| Expiration d'une demande après sa création | 24 h | Étudiant |
| Expiration d'une demande avant le début du créneau | 2 h | Étudiant |
| Demandes en attente en même temps | 3 | Étudiant |
| Réservations à venir | 10 | Étudiant et Professeur |
| Durée maximale d'une réservation | 8 h | Étudiant et Professeur |

Une demande expire à la première des deux échéances (24 h après sa création ou 2 h avant le début).

### Signalements

- Un signalement suit l'ordre `OUVERT` → `EN_COURS` → `RESOLU`. Il peut aussi passer directement de `OUVERT` à `RESOLU`, qui est définitif.
- La description contient entre 10 et 1000 caractères.
- Un même utilisateur ne peut pas ouvrir deux signalements identiques tant que le premier n'est pas résolu.
- Un équipement mis en panne depuis un signalement repasse en service quand celui-ci est résolu, sauf si un autre signalement le concerne encore.

### Comptes

- L'adresse doit appartenir à un domaine accepté. Le domaine propose un rôle, que l'Administrateur peut changer.

| Adresse | Rôle proposé |
|---|---|
| `xxx@etu.univ.fr` | Étudiant |
| `xxx@univ.fr` | Professeur |
| `personnel.xxx@univ.fr` | Personnel |
| `xxx@admin.univ.fr` | Administrateur |
| `xxx@smartcampus.ma` | Étudiant, sauf les comptes de test `admin@`, `personnel@` et `professeur@` |

- L'Administrateur ne peut ni changer son propre rôle, ni désactiver son propre compte. Il reste toujours au moins un administrateur actif.
- Désactiver un compte ferme ses sessions et annule ses réservations futures.

---

## 5. Technologies

| Partie | Technologies |
|---|---|
| Backend | Java 21, Spring Boot 4.1.1, Spring Security, Spring Data JPA (Hibernate), Lombok |
| Frontend | React 18, Vite 5, React Router 6, Axios |
| Base de données | MySQL 8.4 |
| Authentification | JWT (jjwt 0.12.6), BCrypt |
| Jetons révoqués | Redis 7.4, ou mémoire en développement |
| E-mails | Spring Mail, MailHog pour les essais |
| Documentation de l'API | OpenAPI / Swagger (springdoc 3.1.1) |
| Tests | JUnit 5, Mockito, MockMvc, H2, Testcontainers |
| DevOps | Docker, Docker Compose, Jenkins, Kubernetes (Minikube), Terraform, Ansible |

---

## 6. Architecture

```mermaid
flowchart LR
    U[Navigateur] --> F[Frontend React]
    F -->|API REST /api + JWT| B[Backend Spring Boot]
    B --> D[(MySQL)]
    B --> R[(Redis : jetons révoqués)]
    B --> M[Serveur SMTP ou MailHog]
```

Le backend est organisé en couches : un **contrôleur** reçoit la requête, un **service** applique les règles de gestion, un **repository** accède à la base. Les échanges avec le frontend passent par des **DTO**, et un gestionnaire central transforme les erreurs en réponses HTTP.

```
SmartCampus_Project/
├── backend/                    API REST Spring Boot
│   └── src/main/java/com/smartcampus/smartcampus/
│       ├── config/             Données de démonstration, Swagger, règles de réservation, paramètres
│       ├── controller/         Points d'entrée de l'API
│       ├── dto/                Objets de requête et de réponse
│       ├── entity/             Entités JPA et énumérations
│       ├── exception/          Exceptions métier et gestionnaire global
│       ├── repository/         Accès à la base de données
│       ├── security/           Configuration Spring Security, filtre JWT, jetons révoqués
│       └── service/            Règles de gestion
├── frontend/                   Interface React
│   └── src/
│       ├── components/         Composants réutilisables
│       ├── pages/              Écrans
│       ├── services/api.js     Appels à l'API
│       └── utils/              Libellés
├── docs/                       Cahier des charges, diagramme de classes, TP Kubernetes
├── infra/                      Déploiement avec Terraform et Ansible
├── k8s/                        Manifestes Kubernetes
├── docker-compose.yml
└── Jenkinsfile
```

---

## 7. Modèle de données

![Diagramme de classes](docs/diagramme-classes/diagramme-classes.png)

| Entité | Rôle |
|---|---|
| `User`, `Role` | Comptes et rôles |
| `Building`, `Room`, `Equipment` | Bâtiments, salles et équipements |
| `RoomStatusHistory` | Historique des changements de statut d'une salle |
| `Booking` | Réservations |
| `WaitlistEntry` | Inscriptions en liste d'attente |
| `ProblemReport` | Signalements |
| `Notification` | Notifications des utilisateurs |
| `AuditLog` | Journal de sécurité |
| `AppSetting` | Paramètres modifiés par l'Administrateur |
| `PasswordResetToken` | Liens d'activation et de réinitialisation du mot de passe |
| `EmailVerificationToken` | Liens de confirmation d'une adresse d'administrateur |

Relations principales : un bâtiment contient plusieurs salles, une salle contient plusieurs équipements, et une réservation relie un utilisateur à une salle. Hibernate crée les tables au démarrage (`ddl-auto=update`).

---

## 8. Sécurité

- **Mots de passe** hachés avec BCrypt : 8 à 72 caractères, avec au moins une majuscule, une minuscule et un chiffre.
- **Jeton JWT** signé, valable 24 heures et révoqué à la déconnexion.
- **Verrouillage** du compte pendant 15 minutes après 5 échecs de connexion.
- **Liens à usage unique** : activation du compte valable 72 heures, réinitialisation du mot de passe 30 minutes.
- **Droits contrôlés par le backend** pour chaque route, et pas seulement masqués dans l'interface.
- **Sessions fermées** quand un compte est désactivé ou change de rôle.
- **Messages neutres** : une erreur de connexion ne révèle pas si l'adresse existe.
- **Journal de sécurité** en lecture seule, avec l'adresse IP du client.
- **HTTPS** avec le profil `prod` : port 8443, redirection depuis HTTP et en-tête HSTS.

---

## 9. Installation et lancement

### Prérequis

- Java 21 ou plus récent
- Node.js 18 ou plus récent
- MySQL 8 sur le port 3306

### Backend

```powershell
cd backend
$env:DB_PASSWORD = "votre_mot_de_passe_mysql"
$env:JWT_SECRET  = "votre_cle_en_base64"
.\mvnw spring-boot:run
```

`JWT_SECRET` doit être une clé d'au moins 32 octets encodée en Base64. Pour en créer une :

```powershell
$b = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
[Convert]::ToBase64String($b)
```

### Frontend

Dans un second terminal :

```powershell
cd frontend
npm install
npm run dev
```

### Adresses

| Service | Adresse |
|---|---|
| Application | http://localhost:3000 |
| API | http://localhost:8083 |
| Swagger | http://localhost:8083/swagger-ui.html |

### Comptes de test

Ils sont créés au premier démarrage, avec 2 bâtiments, 6 salles et quelques réservations. À désactiver en production avec `APP_DEMO_DATA=false`.

| Rôle | E-mail | Mot de passe |
|---|---|---|
| Administrateur | `admin@smartcampus.ma` | `Admin@12345` |
| Personnel | `personnel@smartcampus.ma` | `Personnel@12345` |
| Professeur | `professeur@smartcampus.ma` | `Professeur@12345` |
| Étudiant | `etudiant@smartcampus.ma` | `Etudiant@12345` |

### Voir les e-mails

Par défaut, les e-mails sont seulement écrits dans les logs du backend. Pour les afficher dans une boîte de test, lancer MailHog, définir la variable, puis démarrer le backend :

```powershell
docker run -d -p 1025:1025 -p 8025:8025 mailhog/mailhog
$env:APP_EMAIL_ENABLED = "true"
```

Les messages apparaissent sur http://localhost:8025.

### Variables d'environnement

| Variable | Rôle |
|---|---|
| `DB_PASSWORD` | Mot de passe MySQL (obligatoire) |
| `JWT_SECRET` | Clé de signature des jetons, en Base64 (obligatoire) |
| `APP_EMAIL_ENABLED` | `true` pour envoyer réellement les e-mails (`false` par défaut) |
| `APP_FRONTEND_URL` | Adresse du frontend dans les liens des e-mails (`http://localhost:3000` par défaut) |
| `APP_DEMO_DATA` | `false` pour ne pas créer les comptes et données de test |
| `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD` | Compte administrateur principal créé au démarrage |
| `APP_TOKEN_BLACKLIST_STORE` | `memory` (par défaut) ou `redis` |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | Connexion à Redis |

Elles peuvent être placées dans un fichier `.env` au format `CLE=valeur`, dans `backend/` pour un lancement local ou à la racine pour Docker Compose. Ce fichier ne doit jamais être envoyé sur Git.

---

## 10. Pages de l'application

| Page | Route | Accès |
|---|---|---|
| Accueil | `/` | Public |
| Connexion | `/login` | Public |
| Mot de passe oublié | `/forgot-password` | Public |
| Activation du compte ou nouveau mot de passe | `/reset-password` | Public, avec un lien reçu |
| Confirmation d'une adresse d'administrateur | `/verify-email` | Public, avec un lien reçu |
| Tableau de bord | `/dashboard` (redirige vers celui du rôle) | Connecté |
| Profil | `/profile` | Connecté |
| Notifications | `/notifications` | Connecté |
| Catalogue et fiche d'une salle | `/rooms`, `/rooms/:id` | Connecté |
| Bâtiments | `/buildings` | Connecté |
| Mes réservations | `/mes-reservations` | Étudiant, Professeur, Personnel |
| Historique | `/historique-reservations` | Étudiant, Professeur, Personnel |
| Mes signalements | `/mes-signalements` | Étudiant, Professeur |
| Créer ou modifier une salle | `/rooms/new`, `/rooms/:id/edit` | Personnel |
| Équipements | `/equipements` | Personnel |
| Demandes à valider | `/demandes-reservations` | Personnel |
| Traitement des signalements | `/signalements` | Personnel |
| Utilisateurs | `/admin/users`, `/admin/users/:id` | Administrateur |
| Statistiques | `/admin/stats` | Administrateur |
| Paramètres | `/admin/settings` | Administrateur |
| Journal de sécurité | `/admin/journal` | Administrateur |

---

## 11. API REST

La liste complète, avec les paramètres et les réponses, est dans Swagger une fois le backend lancé. Les requêtes protégées envoient le jeton dans l'en-tête `Authorization: Bearer <jeton>`.

<details>
<summary><strong>Authentification et profil</strong></summary>

| Méthode | Route | Accès |
|---|---|---|
| POST | `/api/auth/login` | Public |
| POST | `/api/auth/logout` | Connecté |
| POST | `/api/auth/forgot-password` | Public |
| POST | `/api/auth/reset-password` | Public |
| POST | `/api/auth/verify-email` | Public |
| POST | `/api/auth/resend-verification` | Public |
| GET | `/api/auth/email-domains` | Public |
| GET | `/api/user/profile` | Connecté |
| PUT | `/api/user/password` | Connecté |

</details>

<details>
<summary><strong>Salles, équipements et bâtiments</strong></summary>

| Méthode | Route | Accès |
|---|---|---|
| GET | `/api/rooms`, `/api/rooms/{id}` | Connecté |
| GET | `/api/rooms/search` | Connecté |
| GET | `/api/rooms/available` | Connecté |
| GET | `/api/rooms/stats` | Connecté |
| GET | `/api/rooms/export` | Connecté |
| GET | `/api/rooms/{id}/status-history` | Connecté |
| POST | `/api/rooms` | Personnel |
| PUT, DELETE | `/api/rooms/{id}` | Personnel |
| PATCH | `/api/rooms/{id}/status` | Personnel |
| GET | `/api/rooms/{id}/equipments`, `/api/rooms/{id}/equipments/{eid}` | Connecté |
| POST | `/api/rooms/{id}/equipments` | Personnel |
| PUT, DELETE | `/api/rooms/{id}/equipments/{eid}` | Personnel |
| GET | `/api/buildings`, `/api/buildings/{id}` | Connecté |
| POST | `/api/buildings` | Personnel |
| PUT, DELETE | `/api/buildings/{id}` | Personnel |

</details>

<details>
<summary><strong>Réservations et liste d'attente</strong></summary>

| Méthode | Route | Accès |
|---|---|---|
| POST | `/api/bookings` | Étudiant, Professeur, Personnel |
| GET | `/api/bookings/my` | Étudiant, Professeur, Personnel |
| GET | `/api/bookings/history` | Étudiant, Professeur, Personnel |
| GET | `/api/bookings/check-availability` | Étudiant, Professeur, Personnel |
| PUT | `/api/bookings/{id}` | Auteur, demande en attente |
| PATCH | `/api/bookings/{id}/cancel` | Auteur |
| GET | `/api/bookings/pending` | Personnel |
| PATCH | `/api/bookings/{id}/approve` | Personnel |
| PATCH | `/api/bookings/{id}/reject` | Personnel, motif obligatoire |
| POST | `/api/bookings/bulk-decision` | Personnel |
| POST | `/api/bookings/waitlist` | Étudiant, Professeur, Personnel |
| GET | `/api/bookings/waitlist/my` | Étudiant, Professeur, Personnel |
| PATCH | `/api/bookings/waitlist/{id}/cancel` | Auteur |

</details>

<details>
<summary><strong>Signalements et notifications</strong></summary>

| Méthode | Route | Accès |
|---|---|---|
| POST | `/api/reports` | Étudiant, Professeur |
| GET | `/api/reports/my` | Étudiant, Professeur |
| GET | `/api/reports` | Personnel |
| GET | `/api/reports/{id}` | Auteur ou Personnel |
| PATCH | `/api/reports/{id}/status` | Personnel |
| POST | `/api/reports/{id}/maintenance` | Personnel |
| POST | `/api/reports/{id}/equipment-out-of-order` | Personnel |
| GET | `/api/notifications` | Connecté |
| GET | `/api/notifications/unread-count` | Connecté |
| PATCH | `/api/notifications/{id}/read` | Destinataire |
| PATCH | `/api/notifications/read-all` | Connecté |

</details>

<details>
<summary><strong>Tableaux de bord et administration</strong></summary>

| Méthode | Route | Accès |
|---|---|---|
| GET | `/api/personnel/dashboard` | Personnel |
| GET | `/api/admin/dashboard` | Administrateur |
| GET | `/api/admin/stats` | Administrateur |
| GET, PUT | `/api/admin/settings` | Administrateur |
| GET, POST | `/api/admin/users` | Administrateur |
| GET | `/api/admin/users/{id}` | Administrateur |
| PATCH | `/api/admin/users/{id}/disable`, `/enable`, `/unlock`, `/role` | Administrateur |
| POST | `/api/admin/users/{id}/reset-password-link` | Administrateur |
| GET | `/api/admin/roles` | Administrateur |
| GET | `/api/admin/audit-logs` | Administrateur |
| GET | `/api/admin/audit-logs/event-types` | Administrateur |
| GET | `/api/admin/audit-logs/export` | Administrateur |

</details>

---

## 12. Tests

```powershell
cd backend
.\mvnw test
```

Le backend contient 265 méthodes de test réparties dans 28 classes :

- **Tests unitaires** (JUnit et Mockito) : règles des services.
- **Tests d'intégration** (MockMvc et H2) : routes, droits d'accès et codes de réponse.
- **Tests sur de vrais services** (Testcontainers) : MySQL 8.4 et Redis 7.4. Ils demandent Docker et sont ignorés s'il n'est pas lancé.

La base MySQL locale n'est pas nécessaire. Le frontend n'a pas de tests automatisés.

---

## 13. Déploiement et DevOps

### Docker Compose

Créer un fichier `.env` à la racine avec `DB_PASSWORD=...` et `JWT_SECRET=...`, puis :

```powershell
docker-compose up -d
```

| Service | Port |
|---|---|
| Backend | 8083 |
| MySQL | 3307 sur la machine, 3306 dans le conteneur |
| Redis | 6379 |
| MailHog | 1025 (SMTP) et 8025 (interface web) |

Le frontend n'est pas inclus : le lancer avec `npm run dev`.

### Jenkins

Le `Jenkinsfile` enchaîne : récupération du code, compilation, vérification de Docker, tests, build du frontend et création du fichier JAR. L'image Docker est construite sur les branches `main` et `develop`, et le déploiement avec Terraform puis Ansible est automatique sur `main`. Sur une autre branche, il faut cocher `DEPLOYER` au lancement. La case `DEPLOYER_K8S` déploie aussi `k8s/` sur Minikube. Les outils et identifiants à prévoir sont dans [infra/README.md](infra/README.md).

### Kubernetes

Le dossier `k8s/` déploie l'application sur Minikube : 3 pods pour le backend, 2 pour le frontend, 1 pour MySQL avec un stockage persistant et 1 pour MailHog. Les étapes sont dans [k8s/README.md](k8s/README.md) et [docs/TP5-Kubernetes.md](docs/TP5-Kubernetes.md).

L'image du frontend se construit à part, car elle n'est pas dans Docker Compose :

```powershell
docker build -t smartcampus_project-frontend:latest ./frontend
```

### Terraform et Ansible

Le dossier `infra/` déploie toute l'application, frontend compris. Terraform crée les conteneurs MySQL, Redis et MailHog, plus deux serveurs Ubuntu vierges. Ansible y installe ensuite le backend et le frontend, avec les secrets chiffrés par Ansible Vault.

| Service | Adresse |
|---|---|
| Frontend | http://localhost:8081 |
| Backend | http://localhost:8083 |
| MailHog | http://localhost:8025 |

Les ports 8083 et 8025 sont aussi ceux de Docker Compose : ne pas lancer les deux en même temps. Les étapes sont dans [infra/README.md](infra/README.md).

### Production

Le profil `SPRING_PROFILES_ACTIVE=prod` active HTTPS, Redis et l'envoi réel des e-mails. Il désactive Swagger et les données de test. Il faut fournir :

- la base : `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` ;
- la clé des jetons : `JWT_SECRET` ;
- le certificat PKCS12 : `SSL_KEYSTORE_PATH`, `SSL_KEYSTORE_PASSWORD`, `SSL_KEY_ALIAS` ;
- Redis : `REDIS_HOST` ;
- le serveur d'e-mails : `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` ;
- l'adresse du frontend : `APP_FRONTEND_URL` ;
- le premier administrateur : `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`.

---

## 14. Limites connues

- Le jeton JWT dure 24 heures, alors que le cahier des charges prévoit 30 minutes (`jwt.expiration` dans `application.properties`).
- Les notifications sont actualisées toutes les 30 secondes, et non en temps réel.
- Le bouton de suppression du catalogue ne permet pas de confirmer l'annulation des réservations futures. Dans ce cas, il faut désactiver la salle depuis sa fiche, avec « Changer le statut ».
- Dans Kubernetes, Redis n'est pas déployé : un jeton révoqué par un pod n'est pas connu des autres pods.

---

## 15. Autres documents

| Document | Contenu |
|---|---|
| [docs/CDC.md](docs/CDC.md) | Cahier des charges et règles numérotées |
| [docs/diagramme-classes/](docs/diagramme-classes/) | Diagramme de classes (PNG, SVG, PlantUML) |
| [docs/TP5-Kubernetes.md](docs/TP5-Kubernetes.md) | Déploiement Kubernetes |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Conventions Git |
| [frontend/README.md](frontend/README.md), [README_AICHA.md](README_AICHA.md), [ETAT_ACTUEL.md](ETAT_ACTUEL.md) | Documents des premiers sprints, conservés pour l'historique. Ils ne décrivent plus la version actuelle |
