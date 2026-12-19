# SmartCampus — Cahier des charges (CDC)

> **Version :** 5.0  
> **Dernière mise à jour :** 18 décembre 2026  
> **Statut :** Règles métier D1 à D11 validées par Aicha et intégrées au code, D6 comprise. Sprint 4 : notifications, signalements, administration des comptes et journal de sécurité (sections 7 bis à 7 quater). Sprint 5 : paramètres réglables, tableau de bord du Personnel et validation groupée, statistiques et tableau de bord Admin, Redis, HTTPS, vérification email Admin (sections 7 quinquies à 7 septies).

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
| Authentification | JWT (jjwt 0.12.6), BCrypt, liste noire Redis 7 (prod) |
| Frontend | React 18, Vite 5, Axios |
| Tests | JUnit 5, Mockito, Spring Boot Test, Testcontainers (MySQL 8.4, Redis 7.4) |
| CI/CD | Jenkins, Docker, Docker Compose |
| Documentation | OpenAPI 3 (SpringDoc 3.1.1) |
| Email (dev) | MailHog |

---

## 3. Règles d'authentification (RM-AUTH)

| Règle | Description | Statut |
|---|---|---|
| RM-AUTH-01 | Rôle proposé selon le domaine email ; l'Admin peut choisir un autre rôle à la création du compte | ✅ Version finale |
| RM-AUTH-02 | Email hors domaine institutionnel → 400 Bad Request (contrôlé à la création par l'Admin) | ✅ |
| RM-AUTH-03 | **Pas d'inscription publique** : seul l'Admin crée les comptes (`POST /api/admin/users`, « Ajouter un utilisateur »). Email déjà utilisé → 409 Conflict. L'Admin ne choisit pas le mot de passe : l'utilisateur reçoit un lien d'activation (72 h, usage unique) pour le définir (RM-ADM-02). Création journalisée (`USER_CREATED`) | ✅ Version finale |
| RM-AUTH-04 | Mot de passe : 8 à 72 caractères, au moins 1 majuscule, 1 minuscule et 1 chiffre. Symbole facultatif, tout caractère accepté (D8) | ✅ |
| RM-AUTH-05 | Mot de passe haché BCrypt (coût >= 10) | ✅ |
| RM-AUTH-06 | JWT durée de vie 30 minutes (réglée à 24 h pour le moment, `jwt.expiration`) | ✅ |
| RM-AUTH-07 | JWT invalidé à la déconnexion : liste noire Redis en production (`APP_TOKEN_BLACKLIST_STORE=redis`), mémoire en développement. Seule l'empreinte SHA-256 du token est stockée, jusqu'à son expiration | ✅ Sprint 5 |
| RM-AUTH-08 | Messages d'erreur identiques (anti-énumération) | ✅ |
| RM-AUTH-09 | 5 échecs → verrouillage temporaire 15 minutes | ✅ |
| RM-AUTH-10 | Compteur remis à zéro après connexion réussie | ✅ |
| RM-AUTH-11 | Token de réinitialisation : unique, 30 min, usage unique | ✅ |
| RM-AUTH-12 | Admin ne peut pas modifier son propre rôle → 409 (tentative journalisée) | ✅ Sprint 4 |
| RM-AUTH-13 | Changement de rôle journalisé (avant/après) + toutes les sessions de l'utilisateur coupées | ✅ Sprint 4 |
| RM-AUTH-14 | Seul Admin peut modifier le rôle (`/api/admin/**`) | ✅ Sprint 4 |
| RM-AUTH-15 | Routes publiques limitées (login, mot de passe oublié/réinitialisation, confirmation Admin, domaines, doc). `POST /api/auth/register` n'existe plus (403) | ✅ |
| RM-AUTH-16 | Vérification de l'adresse admin par email et compte admin principal créé au démarrage (D6, voir section 7 septies) | ✅ Sprint 5 |

### Rôle proposé selon l'adresse (RM-AUTH-01)

Quand l'Admin ajoute un utilisateur, le rôle est pré-sélectionné selon l'adresse. L'Admin peut le changer ; s'il n'envoie aucun rôle, le serveur applique celui du tableau.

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

> Sprint 5 : la liste des domaines acceptés et le rôle donné par chacun sont réglables par l'Admin (RM-PARAM-03). Le tableau ci-dessus est la valeur par défaut.

---

## 4. Règles de gestion des salles (RM-ROOM)

| Règle | Description | Statut |
|---|---|---|
| RM-ROOM-01 | Unicité du numéro de salle dans un même bâtiment (D9) | ✅ |
| RM-ROOM-02 | Statut par défaut = DISPONIBLE | ✅ |
| RM-ROOM-03 | Statuts **stockés** : DISPONIBLE (salle active), EN_MAINTENANCE, DESACTIVEE. OCCUPEE n'est jamais stocké : il est **calculé** à partir des réservations confirmées en cours (D1) | ✅ |
| RM-ROOM-04 | Passage manuel vers OCCUPEE interdit → 409 (D1) | ✅ |
| RM-ROOM-05 | Maintenance ou désactivation refusée si une réservation est en cours → 409 (D1) | ✅ |
| RM-ROOM-06 | Visibilité selon le rôle (voir section 5, D10) | ✅ |
| RM-ROOM-07 | Maintenance ou désactivation avec réservations futures : le Personnel doit confirmer ; les réservations sont alors annulées, la liste d'attente fermée et les propriétaires notifiés (D1) | ✅ |
| RM-ROOM-08 | Tout changement de statut tracé dans l'historique et le journal d'audit | ✅ |
| RM-ROOM-09 | Pas de suppression physique : « supprimer » = désactiver (DESACTIVEE) (D7) | ✅ |
| RM-ROOM-10 | Seul le Personnel gère le catalogue (salles, bâtiments, équipements, statuts) (D7) | ✅ |

> La tâche planifiée qui écrivait OCCUPEE en base a été supprimée. Au démarrage, une migration remet en DISPONIBLE les salles encore stockées en OCCUPEE. La valeur stockée DISPONIBLE joue le rôle de « ACTIVE », ce qui évite de migrer l'enum MySQL.

### Transitions de statut autorisées (Personnel)

| De → Vers | DISPONIBLE | EN_MAINTENANCE | DESACTIVEE |
|---|:---:|:---:|:---:|
| **DISPONIBLE** | — | ✅² | ✅² |
| **EN_MAINTENANCE** | ✅ | — | ✅² |
| **DESACTIVEE** | ✅ | ✅² | — |

> ² Refusé si une réservation est en cours ; confirmation exigée s'il y a des réservations futures (RM-ROOM-05/07).  
> Statut affiché = OCCUPEE quand la salle est DISPONIBLE et qu'une réservation CONFIRMEE est en cours.

---

## 5. Visibilité des salles par rôle (RM-ROOM-06, D10)

| Statut affiché | ETUDIANT | PROFESSEUR | PERSONNEL | ADMIN (lecture) |
|---|:---:|:---:|:---:|:---:|
| DISPONIBLE | ✅ réservable | ✅ réservable | ✅ réservable | ✅ |
| OCCUPEE (calculé) | ✅ réservable sur un autre créneau | ✅ | ✅ | ✅ |
| EN_MAINTENANCE | ✅ visible, **non réservable** | ✅ visible, **non réservable** | ✅ | ✅ |
| DESACTIVEE | ❌ → 404 | ❌ → 404 | ✅ | ✅ |

---

## 5 bis. Règles de réservation (RM-BOOK)

| Règle | Description | Décision |
|---|---|---|
| RM-BOOK-01 | Statuts : EN_ATTENTE, CONFIRMEE, REFUSEE, EXPIREE, ANNULEE. Seuls EN_ATTENTE et CONFIRMEE bloquent le créneau | D5 |
| RM-BOOK-02 | Réservation d'un Étudiant → EN_ATTENTE ; le Personnel la confirme ou la refuse (motif obligatoire). Professeur et Personnel → CONFIRMEE directement | D3 |
| RM-BOOK-03 | L'Admin ne réserve pas → 403 | D7 |
| RM-BOOK-04 | Une demande expire (EXPIREE) 24 h après sa création ou 2 h avant son début, au premier des deux. Vérification toutes les 60 s | D5 |
| RM-BOOK-05 | Un Étudiant réserve au moins 4 h à l'avance | D5 |
| RM-BOOK-06 | Délais (24 h, 2 h, 4 h) en heures normales, réglables par l'Admin dans l'application (RM-PARAM-01) ; `app.booking.*` donne la valeur par défaut | D5, D7 |
| RM-BOOK-07 | Annulation possible en EN_ATTENTE ou CONFIRMEE tant que la réservation n'a pas commencé | D4 |
| RM-BOOK-08 | Modification possible seulement en EN_ATTENTE, avant le début, sur la même salle ; une réservation CONFIRMEE ne se modifie pas (annuler puis réserver) | D4 |
| RM-BOOK-09 | Salle EN_MAINTENANCE ou DESACTIVEE : réservation refusée | D10 |
| RM-BOOK-10 | Chevauchement avec une réservation EN_ATTENTE ou CONFIRMEE → 409, avec possibilité de s'inscrire en liste d'attente | D2 |
| RM-BOOK-11 | Quotas (RM-PARAM-02) : un Étudiant a au plus 3 demandes en attente à venir ; un Étudiant ou un Professeur a au plus 10 réservations à venir ; une réservation dure au plus 8 h. Le Personnel n'est pas limité. Dépassement → 409 avec un message clair | Sprint 5 |

### Liste d'attente (RM-WAIT, D2)

| Règle | Description |
|---|---|
| RM-WAIT-01 | Une liste d'attente par salle et par créneau ; inscription seulement si le créneau est pris |
| RM-WAIT-02 | Quand le créneau se libère (annulation, refus, expiration, modification) : Professeurs et Personnel d'abord, puis Étudiants, chacun dans l'ordre d'inscription |
| RM-WAIT-03 | La personne servie reçoit une réservation (EN_ATTENTE pour un Étudiant, CONFIRMEE sinon) et une notification ; une entrée trop proche du début (4 h pour un Étudiant) est sautée |
| RM-WAIT-04 | Une entrée expire quand le créneau commence ; elle est fermée si la salle passe en maintenance ou est désactivée ; l'utilisateur peut la quitter |

---

## 6. Règles d'accès et de rôles (RM-ACC)

| Règle | Description | Statut |
|---|---|---|
| RM-ACC-01 | Chaque rôle a son périmètre : l'Admin supervise, il n'hérite pas des droits du Personnel (D7) | ✅ |
| RM-ACC-02 | ETUDIANT sur route Admin → 403 | ✅ |
| RM-ACC-03 | Sans JWT sur route protégée → 401/403 | ✅ |
| RM-ACC-04 | Admin ne peut pas modifier son propre rôle | ✅ |
| RM-ACC-05 | Visiteur = routes publiques uniquement | ✅ |
| RM-ACC-06 | Admin : gestion des utilisateurs et des rôles, réinitialisation de mot de passe par lien, paramètres, statistiques, journal de sécurité (D7) | ✅ utilisateurs, rôles, journal (Sprint 4) · paramètres et statistiques (Sprint 5) |

### Droits par opération

| Opération | ETUDIANT | PROFESSEUR | PERSONNEL | ADMIN |
|---|:---:|:---:|:---:|:---:|
| Consulter les salles (hors DESACTIVEE) | ✅ | ✅ | ✅ | ✅ |
| Consulter les salles DESACTIVEE | ❌ | ❌ | ✅ | ✅ |
| Exporter le catalogue CSV | ✅* | ✅* | ✅ | ✅ |
| Créer / modifier / désactiver une salle, changer son statut | ❌ | ❌ | ✅ | ❌ |
| Gérer les équipements et les bâtiments | ❌ | ❌ | ✅ | ❌ |
| Réserver | ✅ (en attente) | ✅ (confirmée) | ✅ (confirmée) | ❌ |
| Valider / refuser les demandes des étudiants (une par une ou par lot) | ❌ | ❌ | ✅ | ❌ |
| Tableau de bord du jour (salles, demandes, signalements) | ❌ | ❌ | ✅ | ❌ |
| Liste d'attente | ✅ | ✅ (prioritaire) | ✅ (prioritaire) | ❌ |
| Notifications (cloche) : les siennes | ✅ | ✅ | ✅ | ✅ |
| Signaler un problème dans une salle | ✅ | ✅ | ❌ | ❌ |
| Traiter les signalements, mettre la salle en maintenance | ❌ | ❌ | ✅ | ❌ |
| Utilisateurs, rôles, paramètres, statistiques, journal | ❌ | ❌ | ❌ | ✅ |

> *Export CSV : ETUDIANT et PROFESSEUR n'exportent pas les salles DESACTIVEE.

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
| RM-SEC-07 | HTTPS en production : profil `prod`, port 8443 (certificat PKCS12), redirection HTTP → HTTPS et en-tête HSTS (`APP_REQUIRE_HTTPS=true`). Derrière un proxy, l'en-tête `X-Forwarded-Proto` est respecté | ✅ Sprint 5 |
| RM-SEC-08 | Données de test fictives | ✅ |

---

## 7 bis. Notifications (RM-NOTIF) — Sprint 4

| Règle | Description |
|---|---|
| RM-NOTIF-01 | Chaque notification appartient à un seul utilisateur ; celle d'un autre → 404 |
| RM-NOTIF-02 | Chaque notification est affichée sous la cloche **et** envoyée par email (MailHog en dev, `APP_EMAIL_ENABLED=true` ; simulée dans les logs sinon) |
| RM-NOTIF-03 | Liste de la plus récente à la plus ancienne ; badge = nombre de non lues (rafraîchi toutes les 30 s) |
| RM-NOTIF-04 | « Marquer comme lu » sur une notification (au clic) ou sur toutes |
| RM-NOTIF-05 | Un échec d'envoi d'email ne bloque jamais l'action métier |

| Événement | Destinataire | Type |
|---|---|---|
| Demande enregistrée / réservation directe confirmée | Auteur | `BOOKING_CREATED` |
| Demande confirmée par le Personnel (D3) | Étudiant | `BOOKING_CONFIRMED` |
| Demande refusée, avec le motif (D3) | Étudiant | `BOOKING_REJECTED` |
| Demande expirée (D5) | Étudiant | `BOOKING_EXPIRED` |
| Créneau libéré, réservation créée depuis la liste d'attente (D2) | Inscrit servi | `WAITLIST_SERVED` |
| Réservation annulée : salle en maintenance ou désactivée (D1), compte passé Admin | Propriétaire | `BOOKING_CANCELLED` |
| Inscription sur liste d'attente fermée (salle indisponible) | Inscrit | `WAITLIST_CANCELLED` |
| Statut d'un signalement modifié | Auteur | `REPORT_STATUS_CHANGED` |
| Rôle modifié par l'Admin | Utilisateur | `ROLE_CHANGED` |
| Compte réactivé | Utilisateur | `ACCOUNT` |

---

## 7 ter. Signalements de problèmes (RM-REP) — Sprint 4

| Règle | Description |
|---|---|
| RM-REP-01 | Seuls l'Étudiant et le Professeur signalent ; seul le Personnel traite |
| RM-REP-02 | Catégorie (Équipement, Informatique/réseau, Électricité, Chauffage/climatisation, Mobilier, Propreté, Sécurité, Autre) + description de 10 à 1000 caractères ; la salle doit être visible pour l'auteur (DESACTIVEE → 404) |
| RM-REP-03 | Un même auteur ne peut pas avoir deux signalements non résolus pour la même salle et la même catégorie (signalements sans équipement), ni deux signalements non résolus pour le même équipement → 409 |
| RM-REP-04 | Statuts : OUVERT → EN_COURS → RESOLU (OUVERT → RESOLU permis). RESOLU est définitif → 409. Commentaire du Personnel facultatif (500 caractères), visible par l'auteur |
| RM-REP-05 | Chaque changement de statut notifie l'auteur (cloche + email) et est journalisé (avant/après) |
| RM-REP-06 | Le Personnel peut mettre la salle en maintenance depuis un signalement ; les règles D1 s'appliquent (réservation en cours → 409, réservations futures → confirmation puis annulation et notification). Le signalement passe EN_COURS. La remise en service de la salle se fait depuis sa fiche |
| RM-REP-07 | Un signalement peut viser un équipement précis de la salle (facultatif). Un équipement d'une autre salle → 404. Le nom de l'équipement est conservé dans le signalement ; si l'équipement est supprimé de l'inventaire, le signalement perd le lien mais garde ce nom |
| RM-REP-08 | Le Personnel peut marquer l'équipement visé « en panne » (hors service dans l'inventaire) sans changer le statut de la salle, qui reste réservable. Le signalement passe EN_COURS s'il était OUVERT ; l'action est journalisée (`EQUIPMENT_OUT_OF_ORDER`). Signalement résolu, sans équipement ou équipement déjà hors service → 409 |
| RM-REP-09 | Quand le signalement qui a mis l'équipement en panne est résolu, l'équipement repasse en service (journalisé `EQUIPMENT_BACK_IN_SERVICE`). Si un autre signalement non résolu vise encore cet équipement, il reprend la mise en panne et l'équipement reste hors service jusqu'à sa résolution |

---

## 7 quater. Administration des comptes (RM-ADM) et journal de sécurité (RM-LOG) — Sprint 4

| Règle | Description |
|---|---|
| RM-ADM-01 | Liste paginée des utilisateurs : recherche (nom, email), filtre par rôle et par état (actif, verrouillé, désactivé). Fiche : compte, dernière connexion, nombre de réservations, 10 dernières actions du journal |
| RM-ADM-02 | L'Admin ne voit ni ne saisit jamais un mot de passe : il envoie un lien de réinitialisation (30 min, usage unique, RM-AUTH-11) |
| RM-ADM-03 | Il reste toujours au moins un Administrateur actif (rôle retiré ou compte désactivé → 409) |
| RM-ADM-04 | Désactiver un compte coupe toutes ses sessions ; la connexion est ensuite refusée avec le message générique (RM-AUTH-08). L'Admin ne se désactive pas lui-même → 409 |
| RM-ADM-05 | Un compte désactivé, ou passé Admin (D7 : l'Admin ne réserve pas), libère ses réservations futures et ses listes d'attente ; les créneaux sont proposés à la liste d'attente (D2) |
| RM-ADM-06 | Déverrouiller un compte remet le compteur d'échecs à zéro |
| RM-ADM-07 | Chaque action est journalisée avec son auteur, son motif facultatif et l'état avant/après ; une tentative refusée l'est aussi (`ADMIN_ACTION_DENIED`) |
| RM-LOG-01 | Journal filtrable par type d'événement, email (contient), résultat (succès / échec) et période |
| RM-LOG-02 | Du plus récent au plus ancien, 50 lignes par page |
| RM-LOG-03 | Export CSV des résultats filtrés (UTF-8 avec BOM, séparateur « ; », 10 000 lignes maximum), protégé contre l'injection de formules |
| RM-LOG-04 | Chaque export est lui-même journalisé (`AUDIT_EXPORT`) |
| RM-LOG-05 | Le journal est en lecture seule : aucune route ne le modifie ni ne le supprime |

> **Coupure des sessions (RM-AUTH-13, RM-ADM-04).** Un JWT est sans état. Pour couper toutes les sessions d'un compte, on enregistre `users.sessions_invalidated_at` : tout token émis avant cette date, ou appartenant à un compte désactivé, reçoit **401** (« Votre session a été fermée »), ce qui renvoie le frontend vers la connexion. Contrairement à la blacklist de la déconnexion (RM-AUTH-07), cette coupure survit au redémarrage.

---

## 7 quinquies. Paramètres réglables (RM-PARAM) — Sprint 5

| Règle | Description |
|---|---|
| RM-PARAM-01 | L'Admin règle les délais de réservation : expiration d'une demande (24 h, 1 à 168), expiration avant le début (2 h, 0 à 48), délai minimum d'une demande étudiante (4 h, 0 à 168) |
| RM-PARAM-02 | L'Admin règle les quotas : demandes en attente par étudiant (3, 1 à 50), réservations à venir par utilisateur (10, 1 à 200), durée maximale d'une réservation (8 h, 1 à 24) |
| RM-PARAM-03 | L'Admin règle les domaines email acceptés et le rôle donné par chacun. Il faut au moins un domaine ; un domaine en double ou un rôle inconnu → 400. Sur un domaine Professeur, le préfixe `personnel.` donne le rôle Personnel |
| RM-PARAM-04 | Une modification est tout ou rien : une seule valeur hors bornes → 400 et rien n'est enregistré. Elle s'applique sans redémarrage (au plus 60 s) |
| RM-PARAM-05 | Chaque modification est journalisée (`SETTINGS_CHANGE`) avec l'auteur, la valeur avant et après, et un motif facultatif. Remettre la valeur par défaut supprime la valeur en base |

> Les valeurs modifiées sont stockées dans la table `app_settings` ; les valeurs par défaut viennent de `application.properties` (`app.booking.*`, `app.quota.*`, `app.registration.email-domains`).

---

## 7 sexies. Tableaux de bord et statistiques (RM-PERS, RM-STAT) — Sprint 5

| Règle | Description |
|---|---|
| RM-PERS-01 | Tableau de bord du jour pour le Personnel : demandes en attente (les plus proches de l'expiration d'abord), planning du jour, salles occupées maintenant, salles en maintenance, signalements ouverts et en cours (les plus anciens d'abord), équipements hors service. Rafraîchi toutes les 60 s |
| RM-PERS-02 | Validation groupée : le Personnel confirme ou refuse jusqu'à 50 demandes en une fois (motif commun obligatoire pour un refus). Chaque demande est traitée séparément : une demande déjà traitée ou en conflit n'empêche pas les autres, et le résultat de chacune est affiché. L'action est journalisée (`BOOKING_BULK_DECISION`) |
| RM-STAT-01 | Statistiques réservées à l'Admin, sur une période choisie (30 derniers jours par défaut, 366 jours au plus) |
| RM-STAT-02 | Utilisateurs par rôle (comptes et comptes actifs) |
| RM-STAT-03 | Taux d'occupation par salle et par bâtiment : heures réservées (réservations CONFIRMEE, comptées entre 8 h et 20 h) sur les heures d'ouverture des salles non désactivées |
| RM-STAT-04 | Heures de pointe (par heure) et jours les plus chargés |
| RM-STAT-05 | Parts des demandes étudiantes confirmées, refusées et expirées, calculées sur les demandes décidées de la période (en attente et annulées indiquées à part) |
| RM-STAT-06 | Les 5 salles les plus et les moins utilisées |
| RM-STAT-07 | Tableau de bord Admin : comptes (total, actifs, désactivés, verrouillés, en attente de confirmation, par rôle), réservations du jour, demandes en attente, signalements ouverts, échecs de connexion sur 24 h, verrouillages sur 7 jours et 10 dernières alertes de sécurité (7 jours) |

---

## 7 septies. Compte Admin : vérification email et compte principal (D6) — Sprint 5

| Règle | Description |
|---|---|
| RM-AUTH-16a | Un compte créé sur un domaine Admin doit confirmer son adresse : un lien valable 24 h, à usage unique, est envoyé par email. Avant confirmation, la connexion est refusée (403, journalisée) et l'écran propose de renvoyer le lien |
| RM-AUTH-16b | Seule l'empreinte SHA-256 du lien est stockée (`email_verification_tokens`) ; un nouvel envoi invalide les liens précédents. La demande de renvoi répond toujours de la même façon (anti-énumération) |
| RM-AUTH-16c | Au démarrage, le compte Admin principal est créé à partir de `APP_ADMIN_EMAIL` et `APP_ADMIN_PASSWORD` s'il n'existe pas (journalisé `MAIN_ADMIN_CREATED`). Un mot de passe trop faible empêche le démarrage. Sans ces variables, un avertissement est écrit si aucun Admin actif n'existe |
| RM-AUTH-16d | En production (`APP_DEMO_DATA=false`), aucun compte ni donnée de démonstration n'est créé |

---

## 7 octies. Création des comptes et version finale de l'interface

- **Création des comptes (RM-AUTH-03)** : l'écran Admin « Utilisateurs » propose « ➕ Ajouter un utilisateur » (prénom, nom, e-mail, rôle). Le domaine doit être accepté (RM-AUTH-02) ; le rôle est pré-sélectionné selon l'adresse (RM-AUTH-01) et peut être changé.
- **Mot de passe** : l'Admin ne le choisit ni ne le voit (RM-ADM-02). Le compte reçoit un mot de passe aléatoire inutilisable et l'utilisateur reçoit un lien d'activation (`/reset-password?token=…&invitation=1`, 72 h, usage unique) pour choisir le sien, selon la règle D8. Lien expiré : « Mot de passe oublié ? » ou « Envoyer un lien de réinitialisation » depuis la fiche.
- **D6** : un compte Admin créé par un Admin n'a pas de confirmation séparée : le lien d'activation, reçu sur l'adresse, vaut confirmation.
- **Plus d'inscription publique** : page `/register` et lien « S'inscrire » supprimés ; `POST /api/auth/register` supprimé (403).
- **Interface finale** : suppression des écrans et boutons de test (« Tester l'accès ÉTUDIANT/PROFESSEUR… », page `/dashboard` de test, routes `/api/*/test`) et des données fictives du tableau de bord Étudiant (cours du jour, notes, services non disponibles). `/dashboard` redirige vers le tableau de bord du rôle.
- Les comptes et données de démonstration créés au démarrage restent pilotés par `APP_DEMO_DATA` (désactivés en production).

---

## 8. Limites connues

### Blacklist JWT (RM-AUTH-07)

Résolu au Sprint 5 : en production, la liste noire est stockée dans Redis. Elle survit au redémarrage et elle est partagée entre plusieurs instances. Si Redis est momentanément injoignable, une copie locale prend le relais pour l'instance courante et l'erreur est écrite dans les logs. En développement et en test, la liste noire reste en mémoire (`APP_TOKEN_BLACKLIST_STORE=memory`).

### Base de données (D11)

MySQL est conservé. Les nouvelles colonnes (`decision_reason`, `decided_by`, `decided_at`) et la table `waitlist_entries` sont créées par `ddl-auto=update`.

Sprint 4 : tables `notifications` et `problem_reports` (avec `equipment_id` facultatif, `equipment_name` et `equipment_marked_broken`), colonnes `users.last_login_at` et `users.sessions_invalidated_at`, également créées par `ddl-auto=update`.

Sprint 5 : tables `app_settings` et `email_verification_tokens`, colonne `users.email_verification_pending`, créées par `ddl-auto=update`. Les tests tournent aussi sur un vrai MySQL 8.4 (Testcontainers, Docker requis ; ignorés sans Docker).

### Notifications

La cloche interroge le serveur toutes les 30 secondes (pas de WebSocket). Les notifications ne sont pas purgées automatiquement.

---

## 9. Endpoints API

Documentation interactive disponible après démarrage :
```
http://localhost:8083/swagger-ui.html
```

### Auth

| Méthode | Route | Accès | Description |
|---|---|---|---|
| POST | `/api/auth/login` | Public | Connexion — JWT (24 h pour le moment) ; 403 si adresse Admin non confirmée |
| POST | `/api/auth/logout` | Authentifié | Déconnexion + révocation JWT |
| POST | `/api/auth/forgot-password` | Public | Lien reset 30 min |
| POST | `/api/auth/reset-password` | Public | Réinitialisation avec token |
| POST | `/api/auth/verify-email` | Public | Confirmer l'adresse d'un compte Admin (Sprint 5) |
| POST | `/api/auth/resend-verification` | Public | Renvoyer le lien de confirmation (Sprint 5) |
| GET | `/api/auth/email-domains` | Public | Domaines acceptés et rôle donné (Sprint 5) |

### Salles

| Méthode | Route | Accès | Description |
|---|---|---|---|
| GET | `/api/rooms` | Authentifié | Liste paginée (filtrée selon rôle) |
| GET | `/api/rooms/available` | Authentifié | DISPONIBLE et non occupée maintenant |
| GET | `/api/rooms/stats` | Authentifié | Statistiques d'occupation |
| GET | `/api/rooms/search` | Authentifié | Recherche multi-critères |
| GET | `/api/rooms/export` | Authentifié | Export CSV |
| GET | `/api/rooms/{id}` | Authentifié | Détail (404 si invisible pour le rôle) |
| POST | `/api/rooms` | PERSONNEL | Créer |
| PUT | `/api/rooms/{id}` | PERSONNEL | Modifier |
| DELETE | `/api/rooms/{id}?confirmCancellation=true` | PERSONNEL | Désactiver (soft delete), confirmation si réservations futures |
| PATCH | `/api/rooms/{id}/status` | PERSONNEL | Changer statut |
| GET | `/api/rooms/{id}/status-history` | Authentifié | Historique |
| GET | `/api/rooms/{id}/equipments` | Authentifié | Équipements |
| POST | `/api/rooms/{id}/equipments` | PERSONNEL | Ajouter équipement |
| PUT | `/api/rooms/{id}/equipments/{eid}` | PERSONNEL | Modifier équipement |
| DELETE | `/api/rooms/{id}/equipments/{eid}` | PERSONNEL | Supprimer équipement |

### Bâtiments

| Méthode | Route | Accès | Description |
|---|---|---|---|
| GET | `/api/buildings` | Authentifié | Liste |
| GET | `/api/buildings/{id}` | Authentifié | Détail |
| POST | `/api/buildings` | PERSONNEL | Créer |
| PUT | `/api/buildings/{id}` | PERSONNEL | Modifier |
| DELETE | `/api/buildings/{id}` | PERSONNEL | Supprimer |

### Réservations

| Méthode | Route | Accès | Description |
|---|---|---|---|
| POST | `/api/bookings` | ETUDIANT/PROFESSEUR/PERSONNEL | Réserver |
| GET | `/api/bookings/my` | ETUDIANT/PROFESSEUR/PERSONNEL | Mes réservations |
| PUT | `/api/bookings/{id}` | Propriétaire | Modifier (EN_ATTENTE seulement) |
| PATCH | `/api/bookings/{id}/cancel` | Propriétaire | Annuler avant le début |
| GET | `/api/bookings/pending` | PERSONNEL | Demandes étudiantes à traiter |
| PATCH | `/api/bookings/{id}/approve` | PERSONNEL | Confirmer une demande |
| PATCH | `/api/bookings/{id}/reject` | PERSONNEL | Refuser avec motif |
| POST | `/api/bookings/bulk-decision` | PERSONNEL | Confirmer ou refuser jusqu'à 50 demandes (Sprint 5) |
| POST | `/api/bookings/waitlist` | ETUDIANT/PROFESSEUR/PERSONNEL | S'inscrire en liste d'attente |
| GET | `/api/bookings/waitlist/my` | ETUDIANT/PROFESSEUR/PERSONNEL | Mes inscriptions et mon rang |
| PATCH | `/api/bookings/waitlist/{id}/cancel` | Propriétaire | Quitter la liste d'attente |

### Notifications (Sprint 4)

| Méthode | Route | Accès | Description |
|---|---|---|---|
| GET | `/api/notifications?unreadOnly=&page=&size=` | Authentifié | Mes notifications, la plus récente d'abord |
| GET | `/api/notifications/unread-count` | Authentifié | Nombre de non lues (badge) |
| PATCH | `/api/notifications/{id}/read` | Destinataire | Marquer comme lue |
| PATCH | `/api/notifications/read-all` | Authentifié | Tout marquer comme lu |

### Signalements (Sprint 4)

| Méthode | Route | Accès | Description |
|---|---|---|---|
| POST | `/api/reports` | ETUDIANT/PROFESSEUR | Signaler un problème (`equipmentId` facultatif, RM-REP-07) |
| GET | `/api/reports/my` | ETUDIANT/PROFESSEUR | Mes signalements |
| GET | `/api/reports?status=&roomId=` | PERSONNEL | Signalements à traiter (sans statut : ouverts et en cours) |
| GET | `/api/reports/{id}` | Auteur ou PERSONNEL | Détail |
| PATCH | `/api/reports/{id}/status` | PERSONNEL | Changer le statut (+ commentaire) |
| POST | `/api/reports/{id}/maintenance` | PERSONNEL | Mettre la salle en maintenance (`confirmCancellation`) |
| POST | `/api/reports/{id}/equipment-out-of-order` | PERSONNEL | Marquer l'équipement visé en panne, sans bloquer la salle (RM-REP-08) |

### Administration (Sprint 4)

| Méthode | Route | Accès | Description |
|---|---|---|---|
| GET | `/api/admin/users?q=&role=&state=` | ADMIN | Liste des utilisateurs |
| POST | `/api/admin/users` | ADMIN | Ajouter un utilisateur (`firstName`, `lastName`, `email`, `role` facultatif) → 201 ; lien d'activation envoyé |
| GET | `/api/admin/users/{id}` | ADMIN | Fiche utilisateur |
| PATCH | `/api/admin/users/{id}/disable` | ADMIN | Désactiver (motif facultatif) |
| PATCH | `/api/admin/users/{id}/enable` | ADMIN | Réactiver |
| PATCH | `/api/admin/users/{id}/unlock` | ADMIN | Déverrouiller |
| POST | `/api/admin/users/{id}/reset-password-link` | ADMIN | Envoyer un lien de réinitialisation |
| GET | `/api/admin/roles` | ADMIN | Rôles disponibles |
| PATCH | `/api/admin/users/{id}/role` | ADMIN | Changer le rôle |
| GET | `/api/admin/audit-logs?eventType=&email=&outcome=&from=&to=` | ADMIN | Journal de sécurité |
| GET | `/api/admin/audit-logs/event-types` | ADMIN | Types d'événements |
| GET | `/api/admin/audit-logs/export` | ADMIN | Export CSV filtré |

### Personnel et Administration (Sprint 5)

| Méthode | Route | Accès | Description |
|---|---|---|---|
| GET | `/api/personnel/dashboard` | PERSONNEL | Tableau de bord du jour |
| GET | `/api/admin/settings` | ADMIN | Paramètres, valeurs par défaut et bornes |
| PUT | `/api/admin/settings` | ADMIN | Modifier des paramètres (`values`, `reason`) |
| GET | `/api/admin/stats?from=&to=` | ADMIN | Statistiques de la période |
| GET | `/api/admin/dashboard` | ADMIN | Tableau de bord Admin |
