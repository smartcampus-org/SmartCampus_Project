# Manifestes Kubernetes — TP5

Dossier reconstruit d'après `docs/TP5-Kubernetes.md`. Voir ce document pour le
détail des étapes, des concepts (Pod, Deployment, Service, ConfigMap, Secret,
PVC) et des résultats obtenus.

## Contenu

| Fichier | Rôle |
|---|---|
| `configmap.yaml` | Variables non sensibles injectées dans les pods backend |
| `secret.yaml` | `DB_PASSWORD` + `JWT_SECRET` (base64) |
| `deployment.yaml` | 3 pods Spring Boot avec sondes readiness/liveness TCP :8083 |
| `service.yaml` | Backend ClusterIP avec deux ports : 80→8083 (port-forward TP) et 8083→8083 (proxy nginx du frontend) + alias DNS `api` (8083) |
| `mysql-pvc.yaml` | Stockage persistant 1Gi |
| `mysql-deployment.yaml` | 1 pod MySQL 8.4 + montage du PVC |
| `mysql-service.yaml` | MySQL interne port 3306 |
| `frontend-deployment.yaml` | 2 pods React/Nginx |
| `frontend-service.yaml` | Frontend ClusterIP port 80 |
| `mailhog-deployment.yaml` | 1 pod MailHog |
| `mailhog-service.yaml` | SMTP 1025 + Web 8025 |

## Déploiement

```powershell
# 1. Démarrer le cluster local
minikube start --driver=docker

# 2. Construire les images locales (depuis docker-compose.yml)
docker compose build          # produit smartcampus_project-app / smartcampus_project-frontend

# 3. Charger les images dans Minikube (indispensable : imagePullPolicy: Never)
minikube image load smartcampus_project-app:latest
minikube image load smartcampus_project-frontend:latest

# 4. Appliquer tous les manifestes
kubectl apply -f k8s/

# 5. Vérifier
kubectl get deployments,pods,svc
```

## Accès local (port-forward)

```powershell
kubectl port-forward svc/smartcampus 8084:80   # backend -> http://localhost:8084/swagger-ui/index.html
kubectl port-forward svc/frontend   8085:80   # frontend -> http://localhost:8085
kubectl port-forward svc/mailhog    8026:8025 # emails -> http://localhost:8026
```

## Scaling / Rollout (TP5, étapes 7 et 8)

```powershell
kubectl scale deployment/smartcampus --replicas=5
kubectl set image deployment/smartcampus smartcampus=smartcampus_project-app:v2
kubectl rollout status deployment/smartcampus
kubectl rollout history deployment/smartcampus
kubectl rollout undo deployment/smartcampus
kubectl rollout restart deployment/smartcampus   # après modification du ConfigMap/Secret
```

## Notes

- Le Secret contient les valeurs du `.env` local encodées en base64 : à remplacer
  par des valeurs dédiées pour tout environnement partagé.
- `APP_TOKEN_BLACKLIST_STORE=memory` : Redis (présent dans docker-compose) n'est
  pas déployé dans ce cluster k8s.
