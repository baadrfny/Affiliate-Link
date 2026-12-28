pipeline {
    agent any

    tools { jdk 'jdk17' }

    options {
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '20'))
    }

    environment {
        IMAGE       = 'baadrfny/affiliatelink'
        DOMAIN      = 'affiliatelinko.duckdns.org'
        VPS_HOST    = '169.58.143.139'
        VPS_USER    = 'deploy'
        COMPOSE_DIR = '/opt/affiliatelink-badr'
        HEALTH_URL  = 'http://127.0.0.1:8082/actuator/health'
    }

    stages {
        stage('Version') {
            steps {
                script {
                    def sha = sh(script: 'git rev-parse --short=7 HEAD', returnStdout: true).trim()
                    env.TAG = "${env.BUILD_NUMBER}-${sha}"
                }
            }
        }

        stage('Build & Tests') {
            steps {
                sh 'chmod +x mvnw && ./mvnw -B clean verify'
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: 'target/surefire-reports/*.xml'
                }
            }
        }

        stage('Docker Image') {
            when {
                anyOf {
                    branch 'main'
                    branch 'develop'
                    branch 'feature/production-ready'
                }
            }
            steps {
                withCredentials([usernamePassword(
                    credentialsId: 'dockerhub',
                    usernameVariable: 'DOCKERHUB_USER',
                    passwordVariable: 'DOCKERHUB_TOKEN'
                )]) {
                    sh '''
                        set -eu
                        echo "$DOCKERHUB_TOKEN" | docker login -u "$DOCKERHUB_USER" --password-stdin
                        docker build -t "$IMAGE:$TAG" .
                        docker push "$IMAGE:$TAG"
                    '''
                }
            }
        }

        stage('Publish Latest') {
            when { branch 'main' }
            steps {
                sh '''
                    set -eu
                    docker tag "$IMAGE:$TAG" "$IMAGE:latest"
                    docker push "$IMAGE:latest"
                '''
            }
        }

        stage('Deploy') {
            when { branch 'main' }
            steps {
                sshagent(credentials: ['deploy-ssh-key']) {
                    sh '''#!/usr/bin/env bash
set -euo pipefail
SSH_OPTS="-o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null"
REMOTE="$VPS_USER@$VPS_HOST"

PREVIOUS=$(ssh $SSH_OPTS "$REMOTE" "cd '$COMPOSE_DIR' && cat .current_tag 2>/dev/null || echo latest")
echo "Current tag: $PREVIOUS -> deploying: $TAG"

ssh $SSH_OPTS "$REMOTE" "bash -s -- '$TAG' '$PREVIOUS'" <<'REMOTE_DEPLOY'
set -euo pipefail
cd /opt/affiliatelink-badr
TARGET="$1"
PREVIOUS="$2"
COMPOSE="docker compose -p affiliatelink-badr -f compose.prod.yaml"
HEALTH_URL="http://127.0.0.1:8082/actuator/health"

healthy() {
  for i in $(seq 1 24); do
    cid=$($COMPOSE ps -q app 2>/dev/null || true)
    if [ -n "$cid" ]; then
      status=$(docker inspect -f '{{.State.Health.Status}}' "$cid" 2>/dev/null || echo starting)
    else
      status=starting
    fi
    if [ "$status" = "healthy" ] && curl -fsS "$HEALTH_URL" | grep -q '"UP"'; then
      return 0
    fi
    sleep 5
  done
  return 1
}

deploy() {
  IMAGE_TAG="$1" $COMPOSE pull app
  IMAGE_TAG="$1" $COMPOSE up -d --remove-orphans
}

deploy "$TARGET"
if healthy; then
  printf '%s\n' "$TARGET" > .current_tag
  echo "Deployed $TARGET"
else
  echo "Smoke test failed for $TARGET, rolling back to $PREVIOUS" >&2
  deploy "$PREVIOUS"
  healthy || echo "WARNING: rollback target $PREVIOUS is not healthy either" >&2
  exit 1
fi
REMOTE_DEPLOY
                    '''
                }
            }
        }

        stage('Smoke Test') {
            when { branch 'main' }
            steps {
                sshagent(credentials: ['deploy-ssh-key']) {
                    sh '''#!/usr/bin/env bash
set -euo pipefail
SSH_OPTS="-o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null"
ssh $SSH_OPTS "$VPS_USER@$VPS_HOST" "curl -fsS --retry 5 --retry-delay 5 '$HEALTH_URL' | grep -q '\\"UP\\"'"
                    '''
                }
            }
        }
    }

    post {
        always {
            sh 'if command -v docker >/dev/null 2>&1; then docker logout || true; fi'
        }
    }
}
