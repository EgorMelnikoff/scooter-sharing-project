pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '10', artifactNumToKeepStr: '5'))
        timeout(time: 30, unit: 'MINUTES')
    }

    parameters {
        booleanParam(name: 'SKIP_TESTS', defaultValue: true, description: 'Пропускать тесты Maven (-DskipTests)')
    }

    environment {
        COMPOSE_PROJECT_NAME = 'enterprise-scooters-lab10'
        MAVEN_USER_HOME = '/var/jenkins_home/.m2'
        MAVEN_OPTS = '-Xmx1024m -Dmaven.repo.local=/var/jenkins_home/.m2/repository'
        SOURCE_DIR = '/source/project'
        HOST_GATEWAY = 'host.docker.internal'
    }

    stages {
        stage('Checkout Local') {
            steps {
                sh '''
                    set -eu
                    if [ ! -f "$SOURCE_DIR/pom.xml" ] || [ ! -f "$SOURCE_DIR/compose.yaml" ]; then
                        echo "ERROR: В $SOURCE_DIR не найден корень проекта (pom.xml / compose.yaml)."
                        exit 1
                    fi
                    find "$WORKSPACE" -mindepth 1 -maxdepth 1 -exec rm -rf {} +
                    tar -C "$SOURCE_DIR" \
                        --exclude='./.git' \
                        --exclude='./.idea' \
                        --exclude='./runtime-logs' \
                        --exclude='.DS_Store' \
                        --exclude='./.env' \
                        --exclude='*.tar.gz' \
                        --exclude='target' \
                        --exclude='*/target' \
                        -cf - . | tar -xf - -C "$WORKSPACE"
                    chmod +x ./mvnw
                '''
            }
        }

        stage('Build') {
            steps {
                sh '''
                    set -eu
                    if [ "${SKIP_TESTS:-true}" = "true" ]; then
                        sh ./mvnw -B -ntp clean install -DskipTests
                    else
                        sh ./mvnw -B -ntp clean install
                    fi
                '''
            }
        }

        stage('Docker Build') {
            steps {
                sh 'docker compose build'
            }
        }

        stage('Deploy') {
            steps {
                sh 'docker compose up -d --remove-orphans'
            }
        }

        stage('Verify') {
            steps {
                sh '''
                    set -eu
                    wait_http() {
                        url="$1"
                        name="$2"
                        i=0
                        while [ "$i" -lt 90 ]; do
                            if curl -fsS -o /dev/null "$url"; then
                                echo "OK: $name ($url)"
                                return 0
                            fi
                            i=$((i + 1))
                            sleep 2
                        done
                        echo "ERROR: $name не готов за 180 секунд: $url"
                        return 1
                    }
                    wait_http "http://$HOST_GATEWAY:8085/realms/course/.well-known/openid-configuration" keycloak
                    wait_http "http://$HOST_GATEWAY:8081/readyz" audit-service
                    wait_http "http://$HOST_GATEWAY:8083/readyz" recommendation-service
                    wait_http "http://$HOST_GATEWAY:8080/readyz" scooter-service
                    wait_http "http://$HOST_GATEWAY:8088/readyz" gateway-service
                    wait_http "http://$HOST_GATEWAY:3000/api/health" grafana
                    docker compose ps
                '''
            }
        }
    }

    post {
        failure {
            sh 'docker compose ps || true'
            sh 'docker compose logs --tail=80 audit-service recommendation-service scooter-service gateway-service || true'
        }
        success {
            echo 'Стенд собран и запущен: приложение http://localhost:8088, Grafana http://localhost:3000'
        }
    }
}
