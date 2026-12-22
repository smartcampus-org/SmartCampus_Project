# TP 5 — Déployer SmartCampus sur Kubernetes

**Université Sultan My Slimane — ENSA Khouribga**

---

## 1. Qu'est-ce que Kubernetes ?

Kubernetes (aussi appelé **K8s**) est un système open-source d'**orchestration de conteneurs**. Il automatise le déploiement, la mise à l'échelle et la gestion des applications conteneurisées.

### Kubernetes vs Docker Compose

| Docker Compose | Kubernetes |
|---|---|
| Tourne sur une seule machine | Tourne sur un cluster de machines |
| Pas de haute disponibilité | Maintient automatiquement l'état désiré |
| Redémarrage manuel en cas de panne | Redémarre automatiquement les conteneurs |
| Scaling manuel | Scaling automatique possible |
| Adapté au développement | Adapté à la production |

### Concepts fondamentaux

- **Pod** : l'unité de base — une instance concrète d'un conteneur qui tourne
- **Deployment** : définit l'état désiré (combien de pods, quelle image...)
- **ReplicaSet** : maintient le nombre de pods demandé en permanence
- **Service** : expose les pods en interne ou en externe via un nom stable
- **ConfigMap** : stocke les variables de configuration non sensibles
- **Secret** : stocke les variables sensibles (mots de passe, tokens)
- **PersistentVolumeClaim** : réserve du stockage persistant pour les données
- **Replicas** : le nombre de copies identiques d'un pod souhaité

### Différence Pod vs Replica

> **Replica** = l'objectif (combien on veut), **Pod** = la réalité (ce qui tourne)

```
replicas: 3  →  Kubernetes crée 3 pods identiques
```

Si un pod plante, Kubernetes en recrée un automatiquement pour toujours atteindre le nombre de replicas demandé.

---

## 2. Architecture déployée

L'application SmartCampus est composée de 4 services :

```
┌─────────────────────────────────────────────────┐
│                   Kubernetes Cluster              │
│                                                   │
│  ┌──────────────┐    ┌──────────────────────┐    │
│  │   Frontend   │    │   Backend (x3 pods)   │    │
│  │  React/Nginx │───▶│    Spring Boot        │    │
│  │   2 replicas │    │    3 replicas         │    │
│  └──────────────┘    └──────────┬───────────┘    │
│                                 │                  │
│                    ┌────────────▼────────────┐    │
│                    │         MySQL            │    │
│                    │       1 replica          │    │
│                    │    + PersistentVolume    │    │
│                    └─────────────────────────┘    │
│                                                   │
│  ┌──────────────┐                                 │
│  │   MailHog    │                                 │
│  │   1 replica  │                                 │
│  └──────────────┘                                 │
└─────────────────────────────────────────────────┘
```

### Structure des manifestes k8s/

```
k8s/
├── configmap.yaml            → variables non sensibles
├── secret.yaml               → DB_PASSWORD + JWT_SECRET
├── deployment.yaml           → 3 pods Spring Boot
├── service.yaml              → backend port 80→8083
├── mysql-pvc.yaml            → stockage persistant 1Gi
├── mysql-deployment.yaml     → 1 pod MySQL
├── mysql-service.yaml        → MySQL port 3306
├── frontend-deployment.yaml  → 2 pods React/Nginx
├── frontend-service.yaml     → frontend port 80
├── mailhog-deployment.yaml   → 1 pod MailHog
└── mailhog-service.yaml      → SMTP 1025 + Web 8025
```

---

## 3. Prérequis vérifiés

Avant de commencer, on a vérifié les outils installés :

```powershell
docker --version    # Docker v28.5.1 ✅
kubectl version     # kubectl v1.34.1 ✅
minikube version    # Minikube v1.39.0 ✅
```

---

## Étape 1 — Préparer le cluster local

### Objectif
Démarrer Minikube et vérifier que le nœud est prêt.

### Différence Minikube vs kubectl

| Outil | Rôle |
|---|---|
| **Minikube** | Crée et gère un cluster Kubernetes local dans un conteneur Docker |
| **kubectl** | Outil en ligne de commande pour interagir avec le cluster |

### Commandes

```powershell
# Démarrer Minikube avec le driver Docker
& "C:\Program Files\Kubernetes\Minikube\minikube.exe" start --driver=docker

# Vérifier que le nœud est prêt
kubectl get nodes
```

### Résultat obtenu

```
NAME       STATUS   ROLES           AGE    VERSION
minikube   Ready    control-plane   3m1s   v1.37.0
```

✅ Le statut **Ready** confirme que le cluster est opérationnel.

---

## Étape 2 — Organiser les manifestes

### Objectif
Créer le dossier `k8s/` et y placer tous les fichiers YAML de configuration Kubernetes.

### Commande

```powershell
New-Item -ItemType Directory -Path "k8s" -Force
kubectl apply -f k8s/
```

### Rôle de chaque fichier

| Fichier | Rôle |
|---|---|
| `configmap.yaml` | Variables non sensibles injectées dans les pods |
| `secret.yaml` | Données sensibles (ne jamais commiter les vraies valeurs) |
| `deployment.yaml` | 3 pods Spring Boot avec sondes de santé |
| `service.yaml` | Expose le backend port 80→8083 |
| `mysql-pvc.yaml` | Réserve 1Gi de stockage persistant |
| `mysql-deployment.yaml` | 1 pod MySQL |
| `mysql-service.yaml` | Expose MySQL port 3306 en interne |
| `frontend-deployment.yaml` | 2 pods React/Nginx |
| `frontend-service.yaml` | Expose le frontend port 80 |
| `mailhog-deployment.yaml` | 1 pod MailHog |
| `mailhog-service.yaml` | Expose SMTP 1025 et Web 8025 |

---

## Étape 3 — Déployer trois répliques

### Objectif
Créer un Deployment `apps/v1` nommé `smartcampus` avec `replicas: 3`.

### Manifeste deployment.yaml

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: smartcampus
spec:
  replicas: 3
  selector:
    matchLabels:
      app: smartcampus
  template:
    metadata:
      labels:
        app: smartcampus
    spec:
      containers:
        - name: smartcampus
          image: smartcampus_project-app:latest
          imagePullPolicy: Never
          ports:
            - containerPort: 8083
          envFrom:
            - configMapRef:
                name: smartcampus-config
            - secretRef:
                name: smartcampus-secret
```

> **imagePullPolicy: Never** — l'image est locale, Minikube ne doit pas essayer de la télécharger depuis Docker Hub.

### Chargement des images locales dans Minikube

```powershell
minikube image load smartcampus_project-app:latest
minikube image load smartcampus_project-frontend:latest
# MySQL et MailHog viennent de Docker Hub, pas besoin de les charger
```

### Vérification

```powershell
kubectl get deployments,pods
```

```
NAME                         READY   UP-TO-DATE   AVAILABLE
deployment.apps/smartcampus  3/3     3            3

NAME                              READY   STATUS    RESTARTS
pod/smartcampus-xxx-aaa           1/1     Running   0
pod/smartcampus-xxx-bbb           1/1     Running   0
pod/smartcampus-xxx-ccc           1/1     Running   0
```

---

## Étape 4 — Exposer SmartCampus avec un Service

### Objectif
Créer un Service de type `ClusterIP` qui écoute sur le port 80 et transmet au port 8083 du conteneur.

### Manifeste service.yaml

```yaml
apiVersion: v1
kind: Service
metadata:
  name: smartcampus
spec:
  type: ClusterIP
  selector:
    app: smartcampus
  ports:
    - port: 80
      targetPort: 8083
```

> - `selector.app: smartcampus` → retrouve les Pods du backend
> - `port: 80` → port du Service
> - `targetPort: 8083` → port du conteneur
> - Le Service **n'expose pas directement** l'application à Internet

### Test avec port-forward

```powershell
kubectl port-forward svc/smartcampus 8084:80
```

Puis ouvrir : **http://localhost:8084/swagger-ui/index.html**

✅ L'interface Swagger confirme que le backend est accessible depuis Kubernetes.

---

## Étape 5 — Séparer configuration et secrets

### Objectif
Injecter les variables de configuration depuis ConfigMap et Secret dans le Deployment.

### Injection via envFrom

```yaml
envFrom:
  - configMapRef:
      name: smartcampus-config   # variables non sensibles
  - secretRef:
      name: smartcampus-secret   # variables sensibles
```

### Variables injectées

| Variable | Source | Valeur |
|---|---|---|
| `SPRING_DATASOURCE_URL` | ConfigMap | URL MySQL |
| `SPRING_DATASOURCE_USERNAME` | ConfigMap | root |
| `SPRING_MAIL_HOST` | ConfigMap | mailhog |
| `DB_PASSWORD` | Secret | mot de passe DB |
| `JWT_SECRET` | Secret | clé JWT |

> ⚠️ Une modification de variable d'environnement ne se propage pas automatiquement aux Pods déjà démarrés — il faut faire un `rollout restart`.

---

## Étape 6 — Ajouter les sondes de santé

### Objectif
Compléter le conteneur avec `readinessProbe` et `livenessProbe`.

### Différence entre les deux sondes

| Sonde | Rôle | Conséquence si échec |
|---|---|---|
| **readinessProbe** | Le Pod peut-il recevoir du trafic ? | Pod retiré du Service (READY = 0/1) |
| **livenessProbe** | Le conteneur est-il encore vivant ? | Kubernetes redémarre le conteneur |

### Sondes configurées (TCP socket)

```yaml
readinessProbe:
  tcpSocket:
    port: 8083
  initialDelaySeconds: 100
  periodSeconds: 10
  failureThreshold: 5

livenessProbe:
  tcpSocket:
    port: 8083
  initialDelaySeconds: 120
  periodSeconds: 15
  failureThreshold: 5
```

> **initialDelaySeconds: 100** car Spring Boot prend ~90 secondes à démarrer.
> On utilise une sonde TCP car Spring Actuator n'est pas dans les dépendances du projet.

### Vérification avec kubectl describe

```powershell
kubectl describe pod -l app=smartcampus
```

Résultat dans la section Events :
```
Liveness:   tcp-socket :8083 delay=120s timeout=1s period=15s
Readiness:  tcp-socket :8083 delay=100s timeout=1s period=10s
Warning  Unhealthy  Readiness probe failed: connection refused
```

### Réponse à la question de contrôle
> **Si /health renvoie 404, quelle conséquence ?**
> - La `readinessProbe` échoue → Pod passe à `Ready: False` → le Service arrête d'envoyer du trafic
> - Si la `livenessProbe` échoue → Kubernetes **redémarre le conteneur**

---

## Étape 7 — Mettre à l'échelle

### Objectif
Passer de 3 à 5 répliques, observer, puis revenir à 3.

### Commandes

```powershell
# Scale up : 3 → 5
kubectl scale deployment/smartcampus --replicas=5

# Observer l'état désiré vs état réel
kubectl get deployments,pods

# Scale down : 5 → 3
kubectl scale deployment/smartcampus --replicas=3
```

### Résultat observé

```
# Après scale up
deployment.apps/smartcampus   3/5   5   3   → 2 nouveaux pods en démarrage

# Après stabilisation
deployment.apps/smartcampus   5/5   5   5   → 5 pods Running ✅

# Après scale down
deployment.apps/smartcampus   3/3   3   3   → retour à 3 pods ✅
```

---

## Étape 8 — Mettre à jour et revenir en arrière

### Objectif
Déployer une nouvelle version (v2), vérifier le rollout, puis faire un rollback vers v1.

### Concepts

**Rollout** = mise à jour progressive des pods un par un sans interruption de service :
```
pod1-v1  pod2-v1  pod3-v1
       ↓ rollout
pod1-v2  pod2-v2  pod3-v2  ✅
```

**Rollback** = retour à la version précédente en cas de problème.

### Commandes

```powershell
# Créer les tags v1 et v2
docker tag smartcampus_project-app:latest smartcampus_project-app:v1
docker tag smartcampus_project-app:latest smartcampus_project-app:v2

# Charger dans Minikube
minikube image load smartcampus_project-app:v1
minikube image load smartcampus_project-app:v2

# Déployer v1 puis v2
kubectl set image deployment/smartcampus smartcampus=smartcampus_project-app:v1
kubectl annotate deployment/smartcampus kubernetes.io/change-cause="deploy version v1"
kubectl set image deployment/smartcampus smartcampus=smartcampus_project-app:v2
kubectl annotate deployment/smartcampus kubernetes.io/change-cause="deploy version v2"

# Suivre le rollout
kubectl rollout status deployment/smartcampus

# Voir l'historique
kubectl rollout history deployment/smartcampus

# Rollback vers v1
kubectl rollout undo deployment/smartcampus
```

### Résultats obtenus

```
# Rollout status
deployment "smartcampus" successfully rolled out ✅

# Historique après rollback
REVISION  CHANGE-CAUSE
7         deploy version v2
8         deploy version v1  ← révision actuelle ✅
```

---

## 4. Tableau de diagnostic

| Symptôme | Première piste | Commande |
|---|---|---|
| Pod Pending | Ressources insuffisantes | `kubectl describe pod <nom>` |
| ImagePullBackOff | Image non accessible par Minikube | `minikube image load <image>` |
| CrashLoopBackOff | Erreur au démarrage de l'app | `kubectl logs <nom>` |
| Pod non Ready | readinessProbe échoue | `kubectl describe pod <nom>` |
| Service inaccessible | Labels/sélecteur incorrects | Vérifier `selector` dans service.yaml |

---

## 5. Récapitulatif de toutes les commandes

```powershell
# Cluster
minikube start --driver=docker
minikube image load <image>:<tag>
minikube status
kubectl get nodes

# Déploiement
kubectl apply -f k8s/
kubectl get deployments,pods
kubectl get pods

# Debug
kubectl describe pod <nom>
kubectl describe pod -l app=smartcampus
kubectl logs <nom>
kubectl logs <nom> --previous

# Service
kubectl port-forward svc/smartcampus 8084:80

# Scaling
kubectl scale deployment/smartcampus --replicas=5

# Mise à jour & Rollback
kubectl set image deployment/smartcampus smartcampus=<image>:<tag>
kubectl rollout status deployment/smartcampus
kubectl rollout history deployment/smartcampus
kubectl rollout undo deployment/smartcampus
kubectl rollout restart deployment/smartcampus
kubectl annotate deployment/smartcampus kubernetes.io/change-cause="message"
```

---

## 6. Résumé final

| Étape | Description | Résultat |
|---|---|---|
| 1 | Cluster Minikube démarré | Node Ready ✅ |
| 2 | Manifestes k8s/ organisés | 11 fichiers YAML ✅ |
| 3 | 3 répliques backend déployées | 3/3 Running ✅ |
| 4 | Service exposé | Swagger accessible ✅ |
| 5 | ConfigMap + Secret injectés | Variables disponibles ✅ |
| 6 | Sondes readiness + liveness | TCP socket :8083 ✅ |
| 7 | Scale 3→5→3 | Scaling démontré ✅ |
| 8 | Rollout v2 + Rollback v1 | Révision 8 = v1 ✅ |
