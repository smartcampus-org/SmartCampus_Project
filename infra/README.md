# Infrastructure SmartCampus : Terraform + Ansible

Terraform crée les conteneurs de l'application, Ansible installe et configure le backend et le frontend, et le `Jenkinsfile` à la racine enchaîne les deux dans le stage `Deploy`.

| Conteneur | Créé par Terraform | Configuré par Ansible | Adresse |
|---|---|---|---|
| `smartcampus-infra-db` | MySQL 8.4 et son volume | non | interne (`db:3306`) |
| `smartcampus-infra-redis` | Redis 7.4 et son volume | non | interne (`redis:6379`) |
| `smartcampus-infra-mailhog` | MailHog | non | http://localhost:8025 |
| `smartcampus-infra-app` | serveur Ubuntu vierge | rôle `backend` : Java 21, JAR, secrets, service | http://localhost:8083 |
| `smartcampus-infra-web` | serveur Ubuntu vierge | rôle `frontend` : Nginx, site React, relais `/api` | http://localhost:8081 |

Les ports 8083 et 8025 sont aussi ceux de `docker-compose.yml` : ne pas lancer les deux en même temps. `k8s/` est indépendant.

```
infra/
├── terraform/
│   ├── main.tf                 réseau, volumes, images et conteneurs
│   ├── variables.tf            mot de passe MySQL
│   ├── outputs.tf, hosts.tftpl inventaire Ansible généré
│   └── noeud/                  image d'un serveur vierge avec SSH
└── ansible/
    ├── ansible.cfg, site.yml
    ├── group_vars/all/
    │   ├── vars.yml            lien vers les secrets
    │   └── vault.yml           secrets chiffrés
    └── roles/backend, roles/frontend
```

## Secrets

`vault.yml` contient `vault_db_password` (entre guillemets, lettres et chiffres) et `vault_jwt_secret` (base64, 32 octets au moins). C'est la seule source : Terraform y lit le mot de passe MySQL et Ansible y lit les deux.

Pour les voir ou les changer, depuis `infra/ansible` : `ansible-vault edit group_vars/all/vault.yml`. MySQL ne prend son mot de passe qu'à la création de son volume : après un changement, il faut aussi le modifier dans MySQL ou recréer la base.

`.vault_pass`, l'inventaire et l'état Terraform sont exclus par le `.gitignore` de la racine.

## Lancer à la main

Sous Linux, macOS ou WSL (dossier personnel, jamais `/mnt/c`), avec Docker, Terraform, Ansible et ansible-lint. Tout part de la racine du dépôt. Il faut `~/.ssh/smartcampus_infra` et `infra/ansible/.vault_pass`.

Sur une nouvelle machine, créer la clé, puis copier sa partie publique :

```bash
ssh-keygen -t ed25519 -f ~/.ssh/smartcampus_infra -N ""
cp ~/.ssh/smartcampus_infra.pub infra/terraform/noeud/cle.pub
```

1. Construire l'application avec Docker, sans Java ni Node sur le poste :

```bash
docker build --target builder -t smartcampus-backend-build ./backend
docker build --target builder -t smartcampus-frontend-build ./frontend
mkdir -p backend/target
c=$(docker create smartcampus-backend-build)
docker cp "$c:/app/target/smartcampus-0.0.1-SNAPSHOT.jar" backend/target/ && docker rm "$c"
rm -rf frontend/dist
c=$(docker create smartcampus-frontend-build)
docker cp "$c:/app/dist" frontend/dist && docker rm "$c"
```

2. Créer les conteneurs :

```bash
cd infra/ansible
export TF_VAR_db_password="$(ansible-vault view group_vars/all/vault.yml | sed -n 's/^vault_db_password: *"\(.*\)"$/\1/p')"
cd ../terraform
terraform init
terraform plan
terraform apply
mkdir -p ../ansible/inventaire
terraform output -raw inventaire > ../ansible/inventaire/hosts.ini
```

3. Déployer l'application :

```bash
cd ../ansible
ansible all -m ping
ansible-playbook site.yml --syntax-check
ansible-lint site.yml
ansible-playbook site.yml
ansible-playbook site.yml      # seconde exécution : changed=0 attendu
```

Après un redémarrage de Docker, relancer `ansible-playbook site.yml` : les serveurs `app` et `web` n'ont pas de démarrage de machine, c'est Ansible qui y relance les services.

`terraform destroy` supprime tout, **données MySQL comprises**.

## Lancer avec Jenkins

Le stage `Deploy` du `Jenkinsfile` racine se lance tout seul sur `main`. Sur une autre branche ou dans un job Pipeline simple, cocher `DEPLOYER` au lancement. Cette case n'apparaît qu'après un premier build.

Sur l'agent :

1. Installer Docker, Terraform, Ansible et ansible-lint dans le PATH de l'utilisateur qui lance Jenkins, en plus de Java 21 et de l'outil Maven déjà demandés. L'agent doit tourner sous Linux, macOS ou WSL, directement sur la machine qui héberge Docker, car l'inventaire pointe sur `127.0.0.1`.
2. Libérer les ports 2221, 2222, 8025, 8081 et 8083 : arrêter `docker-compose`, et faire `terraform destroy` si l'infrastructure y a déjà été créée à la main.
3. Créer une clé propre à cette machine : `ssh-keygen -t ed25519 -f ~/.ssh/smartcampus_jenkins -N ""`. Le pipeline en tire lui-même la clé publique.
4. Ajouter deux identifiants, en plus de `smartcampus-jwt-secret` et `smartcampus-db-password` déjà utilisés par le pipeline :

| ID | Type | Contenu |
|---|---|---|
| `smartcampus-ssh` | SSH Username with private key | utilisateur `deploy`, contenu de `~/.ssh/smartcampus_jenkins` |
| `vault-pass` | Secret file | le fichier `.vault_pass`, transmis par un canal privé, jamais par Git |

L'état Terraform est rangé dans `~/.smartcampus-terraform`, car `cleanWs()` vide le workspace après chaque build. Ne pas supprimer ce dossier tant que les conteneurs existent.

Chaque build reconstruit le JAR : Ansible redéploie donc le backend à chaque lancement. Les données MySQL sont conservées.

## Déployer aussi sur Kubernetes avec Jenkins

Le stage `Kubernetes` déploie les fichiers de `k8s/` sur Minikube. Il ne se lance que si `DEPLOYER_K8S` est coché, quelle que soit la branche, et ne dépend pas de `DEPLOYER`.

Il démarre Minikube s'il est arrêté, construit les deux images avec un tag propre au build, les charge dans Minikube, applique les manifestes, attend que les pods soient prêts, puis teste le site et l'API. Si les nouveaux pods ne démarrent pas, il revient à la version précédente et le build échoue.

Sur l'agent :

1. `docker`, `kubectl` et `minikube` doivent être dans le PATH de l'utilisateur qui lance Jenkins.
2. Minikube doit appartenir à ce même utilisateur. Sinon le pipeline s'arrête avec un message. Dans ce cas, lancer Jenkins avec le compte qui a créé Minikube, ou supprimer l'ancien cluster depuis ce compte (`minikube delete`, qui efface aussi ses données) et laisser le pipeline en créer un.
3. Aucun nouvel identifiant : le Secret `smartcampus-secret` est créé avec `smartcampus-db-password` et `smartcampus-jwt-secret`. S'il existe déjà dans le cluster, il est gardé tel quel.

Pour ouvrir le site, laisser cette commande tourner puis aller sur http://localhost:8085 :

```bash
kubectl --context minikube port-forward svc/frontend 8085:80
```

Au tout premier déploiement, un ou deux pods du backend peuvent redémarrer une fois : les trois pods créent les rôles en même temps dans la base vide. Kubernetes les relance et tout devient prêt.

Chaque build garde ses images (environ 360 Mo) dans Docker et dans Minikube. Pour les voir : `minikube image ls`. Pour en supprimer une : `minikube image rm <image:tag>` et `docker rmi <image:tag>`.

Minikube et les conteneurs Terraform peuvent tourner ensemble, car ils n'utilisent pas les mêmes ports. Si la mémoire manque, cocher une seule des deux cases.
