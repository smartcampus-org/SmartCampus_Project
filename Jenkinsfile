// ============================================================
// SC-99 — Pipeline Jenkins : SmartCampus CI/CD
// ============================================================
pipeline {

    agent any

    options {
        // Deux déploiements simultanés se disputeraient l'état Terraform et les ports
        disableConcurrentBuilds()
    }

    parameters {
        booleanParam(name: 'DEPLOYER', defaultValue: false,
                     description: 'Déployer avec Terraform et Ansible, même hors de la branche main')
        booleanParam(name: 'DEPLOYER_K8S', defaultValue: false,
                     description: 'Déployer aussi les manifestes k8s/ sur Minikube')
    }

    environment {
        // Credentials Jenkins (configurer dans Jenkins > Manage Credentials)
        JWT_SECRET   = credentials('smartcampus-jwt-secret')
        DB_PASSWORD  = credentials('smartcampus-db-password')
        DOCKER_IMAGE = "smartcampus/app"
        DOCKER_TAG   = "${env.BUILD_NUMBER}"
    }

    tools {
        maven 'maven 3.10.0'   // Nom configuré dans Jenkins > Global Tool Configuration
    }

    stages {

        // ── 1. Récupération du code ──────────────────────
        stage('Checkout') {
            steps {
                checkout scm
                echo "Branche : ${env.BRANCH_NAME} | Build : ${env.BUILD_NUMBER}"
            }
        }

        // ── 2. Compilation ──────────────────────────────
        stage('Build') {
            steps {
                dir('backend') {
                    sh 'mvn clean compile -q'
                }
            }
        }

        // ── 3. Tests unitaires (SC-96) ──────────────────
        // Sprint 5 : MySqlContainerTest et RedisTokenBlacklistTest lancent un vrai
        // MySQL 8.4 et un vrai Redis 7.4 via Testcontainers. L'agent Jenkins doit
        // avoir accès à Docker (socket /var/run/docker.sock) ; sinon ces tests
        // sont ignorés (pas en échec) et un avertissement est affiché.
        stage('Docker Check') {
            steps {
                script {
                    if (sh(returnStatus: true, script: 'docker info > /dev/null 2>&1') != 0) {
                        echo "⚠️ Docker indisponible : les tests MySQL et Redis (Testcontainers) seront ignorés."
                    } else {
                        echo "Docker disponible : les tests MySQL et Redis seront exécutés."
                    }
                }
            }
        }

        stage('Unit Tests') {
            steps {
                dir('backend') {
                    // Pas de -Dspring.profiles.active=test : il imposerait H2 à MySqlContainerTest.
                    // Les autres tests activent déjà le profil avec @ActiveProfiles.
                    sh 'mvn test'
                }
            }
            post {
                always {
                    junit allowEmptyResults: true,
                          testResults: 'backend/target/surefire-reports/*.xml'
                }
            }
        }

        // ── 4. Tests d'intégration (SC-97) ──────────────
        stage('Integration Tests') {
            steps {
                dir('backend') {
                    sh 'mvn verify'
                }
            }
            post {
                always {
                    junit allowEmptyResults: true,
                          testResults: 'backend/target/failsafe-reports/*.xml'
                }
            }
        }

        // ── 4 bis. Build du frontend (Sprint 5) ─────────
        stage('Frontend Build') {
            when { expression { sh(returnStatus: true, script: 'command -v npm > /dev/null') == 0 } }
            steps {
                dir('frontend') {
                    sh 'npm ci'
                    sh 'npm run build'
                }
            }
        }

        // ── 5. Packaging ─────────────────────────────────
        stage('Package') {
            steps {
                dir('backend') {
                    sh 'mvn package -DskipTests -q'
                    archiveArtifacts artifacts: 'target/*.jar', fingerprint: true
                }
            }
        }

        // ── 6. Build image Docker (SC-98) ────────────────
        stage('Docker Build') {
            when {
                anyOf {
                    branch 'main'
                    branch 'develop'
                }
            }
            steps {
                sh "docker build -t ${DOCKER_IMAGE}:${DOCKER_TAG} ./backend"
                sh "docker tag ${DOCKER_IMAGE}:${DOCKER_TAG} ${DOCKER_IMAGE}:latest"
            }
        }

        // ── 7. Déploiement : Terraform crée les conteneurs, Ansible les configure ──
        // Automatique sur main ; ailleurs, cocher DEPLOYER au lancement.
        // Identifiants utilisés : smartcampus-ssh et vault-pass (voir infra/README.md)
        stage('Deploy') {
            when {
                anyOf {
                    branch 'main'
                    expression { params.DEPLOYER }
                }
            }
            environment {
                // Ansible refuse de démarrer si l'agent n'est pas en UTF-8
                LC_ALL = 'C.UTF-8'
                // Hors du workspace : cleanWs() effacerait l'état Terraform
                TF_ETAT = "${env.HOME}/.smartcampus-terraform"
            }
            stages {
                stage('Deploy Check') {
                    steps {
                        sh '''
                            manque=0
                            for outil in docker terraform ansible-playbook ansible-lint ssh ssh-keygen; do
                                command -v "$outil" > /dev/null || { echo "Outil absent du PATH de l'agent : $outil"; manque=1; }
                            done
                            [ "$manque" -eq 0 ]
                            docker info > /dev/null
                        '''
                    }
                }

                stage('Terraform') {
                    steps {
                        dir('infra/terraform') {
                            withCredentials([
                                sshUserPrivateKey(credentialsId: 'smartcampus-ssh', keyFileVariable: 'CLE_SSH'),
                                file(credentialsId: 'vault-pass', variable: 'ANSIBLE_VAULT_PASSWORD_FILE')
                            ]) {
                                // La clé publique des serveurs est tirée de l'identifiant Jenkins,
                                // le mot de passe MySQL du fichier chiffré par Ansible Vault.
                                sh '''
                                    ssh-keygen -y -f "$CLE_SSH" > noeud/cle.pub
                                    mkdir -p -m 700 "$TF_ETAT"
                                    terraform init -input=false -backend-config="path=$TF_ETAT/terraform.tfstate"
                                    set +x
                                    TF_VAR_db_password="$(ansible-vault view ../ansible/group_vars/all/vault.yml | sed -n 's/^vault_db_password: *"\\(.*\\)"$/\\1/p')"
                                    export TF_VAR_db_password
                                    set -x
                                    terraform apply -auto-approve -input=false
                                    mkdir -p ../ansible/inventaire
                                    terraform output -raw inventaire > ../ansible/inventaire/hosts.ini
                                '''
                            }
                        }
                    }
                }

                stage('Ansible') {
                    steps {
                        // Sans npm sur l'agent, le stage Frontend Build est sauté : on construit avec Docker
                        sh '''
                            if [ ! -d frontend/dist ]; then
                                docker build --target builder -t smartcampus-frontend-build ./frontend
                                conteneur="$(docker create smartcampus-frontend-build)"
                                docker cp "$conteneur:/app/dist" frontend/dist
                                docker rm "$conteneur"
                            fi
                        '''
                        dir('infra/ansible') {
                            withCredentials([
                                sshUserPrivateKey(credentialsId: 'smartcampus-ssh', keyFileVariable: 'ANSIBLE_PRIVATE_KEY_FILE'),
                                file(credentialsId: 'vault-pass', variable: 'ANSIBLE_VAULT_PASSWORD_FILE')
                            ]) {
                                sh 'ansible-playbook site.yml --syntax-check'
                                sh 'ansible-lint site.yml'
                                sh 'ansible-playbook site.yml'
                            }
                        }
                        echo "Application déployée : http://localhost:8081 | API : http://localhost:8083 | E-mails : http://localhost:8025"
                    }
                }
            }
        }

        // ── 8. Déploiement Kubernetes (Minikube), seulement si DEPLOYER_K8S est coché ──
        // Les fichiers de k8s/ ne sont pas modifiés : le tag de l'image est remplacé à la volée.
        stage('Kubernetes') {
            when {
                expression { params.DEPLOYER_K8S }
            }
            environment {
                // Toujours préciser le contexte : on ne déploie jamais sur un autre cluster
                KUBECTL = 'kubectl --context minikube --namespace default'
                IMAGE_BACK  = 'smartcampus_project-app'
                IMAGE_FRONT = 'smartcampus_project-frontend'
            }
            stages {
                stage('K8s Check') {
                    steps {
                        sh '''
                            manque=0
                            for outil in docker kubectl minikube; do
                                command -v "$outil" > /dev/null || { echo "Outil absent du PATH de l'agent : $outil"; manque=1; }
                            done
                            [ "$manque" -eq 0 ]
                            etat=0
                            minikube status || etat=$?
                            if [ "$etat" -eq 85 ] && docker container inspect minikube > /dev/null 2>&1; then
                                echo "Minikube a été créé par un autre utilisateur que $(id -un), qui exécute Jenkins (voir infra/README.md)"
                                exit 1
                            fi
                            [ "$etat" -eq 0 ] || minikube start --driver=docker
                            $KUBECTL wait --for=condition=Ready node --all --timeout=180s
                        '''
                    }
                }

                stage('K8s Images') {
                    steps {
                        // Un tag par build : Kubernetes voit une nouvelle version et peut revenir en arrière
                        sh '''
                            tag="build-$BUILD_NUMBER-$(git rev-parse --short HEAD)"
                            docker build -t "$IMAGE_BACK:$tag" ./backend
                            docker build -t "$IMAGE_FRONT:$tag" ./frontend
                            minikube image load "$IMAGE_BACK:$tag"
                            minikube image load "$IMAGE_FRONT:$tag"
                        '''
                    }
                }

                stage('K8s Deploy') {
                    options { timeout(time: 40, unit: 'MINUTES') }
                    steps {
                        // k8s/secret.yaml n'est pas appliqué : le Secret vient des identifiants Jenkins.
                        // S'il existe déjà, il est gardé, car MySQL conserve son premier mot de passe.
                        sh '''
                            set +x
                            if ! $KUBECTL get secret smartcampus-secret > /dev/null 2>&1; then
                                printf 'DB_PASSWORD=%s\\nJWT_SECRET=%s\\n' "$DB_PASSWORD" "$JWT_SECRET" |
                                    $KUBECTL create secret generic smartcampus-secret --from-env-file=/dev/stdin
                            fi
                            set -x

                            tag="build-$BUILD_NUMBER-$(git rev-parse --short HEAD)"

                            $KUBECTL apply -f k8s/configmap.yaml
                            for service in mysql mailhog frontend; do $KUBECTL apply -f "k8s/$service-service.yaml"; done
                            $KUBECTL apply -f k8s/service.yaml

                            $KUBECTL apply -f k8s/mysql-pvc.yaml -f k8s/mysql-deployment.yaml -f k8s/mailhog-deployment.yaml
                            $KUBECTL rollout status deployment/mysql --timeout=10m
                            $KUBECTL rollout status deployment/mailhog --timeout=5m

                            sed "s|$IMAGE_BACK:latest|$IMAGE_BACK:$tag|" k8s/deployment.yaml | $KUBECTL apply -f -
                            sed "s|$IMAGE_FRONT:latest|$IMAGE_FRONT:$tag|" k8s/frontend-deployment.yaml | $KUBECTL apply -f -

                            $KUBECTL annotate deployment/smartcampus deployment/frontend "kubernetes.io/change-cause=Jenkins $tag" --overwrite
                            for deploiement in smartcampus frontend; do
                                if ! $KUBECTL rollout status "deployment/$deploiement" --timeout=15m; then
                                    $KUBECTL get pods
                                    echo "Échec de $deploiement : retour à la version précédente, s'il y en a une"
                                    $KUBECTL rollout undo deployment/smartcampus || true
                                    $KUBECTL rollout undo deployment/frontend || true
                                    exit 1
                                fi
                            done
                        '''
                    }
                }

                stage('K8s Test') {
                    steps {
                        // Passe par l'API du cluster : aucun port à ouvrir sur l'agent
                        sh '''
                            proxy=/api/v1/namespaces/default/services
                            $KUBECTL get --raw "$proxy/smartcampus:http/proxy/api-docs" > /dev/null
                            $KUBECTL get --raw "$proxy/frontend:80/proxy/" > /dev/null
                            $KUBECTL get --raw "$proxy/frontend:80/proxy/api/auth/email-domains" > /dev/null
                            $KUBECTL get deployments,pods,services
                        '''
                        echo "Accès : kubectl --context minikube port-forward svc/frontend 8085:80, puis http://localhost:8085"
                    }
                }
            }
        }
    }

    post {
        success {
            echo "✅ Pipeline réussi — Build #${env.BUILD_NUMBER}"
        }
        failure {
            echo "❌ Pipeline échoué — Build #${env.BUILD_NUMBER}"
        }
        always {
            cleanWs()
        }
    }
}
