// ============================================================
// SC-99 — Pipeline Jenkins : SmartCampus CI/CD
// ============================================================
pipeline {

    agent any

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
                    sh 'mvn test "-Dspring.profiles.active=test"'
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
                    sh 'mvn verify "-Dspring.profiles.active=test"'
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

        // ── 7. Déploiement (branche main uniquement) ────
        stage('Deploy') {
            when { branch 'main' }
            steps {
                echo "Déploiement de la version ${DOCKER_TAG} sur l'environnement de staging..."
                sh """
                    docker-compose down --remove-orphans || true
                    docker-compose up -d
                """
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
