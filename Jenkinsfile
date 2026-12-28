pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '20'))
    }

    triggers {
        pollSCM('H/2 * * * *')
    }

    environment {
        IMAGE       = 'badrfenni/affiliatelink'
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
                    def branch = env.BRANCH_NAME ?: env.GIT_BRANCH ?: ''
                    branch = branch.replaceFirst(/^refs\/heads\//, '').replaceFirst(/^origin\//, '')
                    if (!branch || branch == 'HEAD') {
                        branch = sh(
                            script: "git for-each-ref --points-at HEAD --format='%(refname:short)' refs/remotes/origin | sed -n 's#^origin/##p' | head -n1",
                            returnStdout: true
                        ).trim()
                    }
                    env.BRANCH_NAME = branch ?: 'main'
                    env.GIT_BRANCH = "origin/${env.BRANCH_NAME}"
                    def sha = sh(script: 'git rev-parse --short=7 HEAD', returnStdout: true).trim()
                    env.TAG = "${env.BUILD_NUMBER}-${sha}"
                    echo "Branch: ${env.BRANCH_NAME}, tag: ${env.TAG}"
                }
            }
        }

        stage('Build & Tests') {
            steps {
                retry(2) {
                    sh 'chmod +x mvnw && ./mvnw -B clean verify'
                }
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: 'target/surefire-reports/*.xml,target/failsafe-reports/*.xml'
                }
            }
        }

        stage('Docker Image') {
            when {
                expression { env.BRANCH_NAME in ['main', 'develop', 'feature/production-ready'] }
            }
            steps {
                retry(2) {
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
        }

        stage('Publish Latest') {
            when { expression { env.BRANCH_NAME == 'main' } }
            steps {
                retry(2) {
                    sh '''
                        set -eu
                        docker tag "$IMAGE:$TAG" "$IMAGE:latest"
                        docker push "$IMAGE:latest"
                    '''
                }
            }
        }

        stage('Deploy') {
            when { expression { env.BRANCH_NAME == 'main' } }
            steps {
                sshagent(credentials: ['deploy-ssh-key']) {
                    sh '''#!/usr/bin/env bash
set -eu
SSH_OPTS="-o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null"
REMOTE="$VPS_USER@$VPS_HOST"

PREVIOUS=$(ssh $SSH_OPTS "$REMOTE" "cd '$COMPOSE_DIR' && cat .current_tag 2>/dev/null || echo latest")
echo "Current tag: $PREVIOUS -> deploying: $TAG"

ssh $SSH_OPTS "$REMOTE" "bash -s -- '$TAG' '$PREVIOUS' '$IMAGE'" <<'REMOTE_DEPLOY'
set -euo pipefail
cd /opt/affiliatelink-badr
TARGET="$1"
PREVIOUS="$2"
IMAGE_NAME="$3"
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
  IMAGE="$IMAGE_NAME" IMAGE_TAG="$1" $COMPOSE pull app
  IMAGE="$IMAGE_NAME" IMAGE_TAG="$1" $COMPOSE up -d --remove-orphans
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
            when { expression { env.BRANCH_NAME == 'main' } }
            steps {
                sshagent(credentials: ['deploy-ssh-key']) {
                    sh '''#!/usr/bin/env bash
set -eu
SSH_OPTS="-o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null"
ssh $SSH_OPTS "$VPS_USER@$VPS_HOST" "curl -fsS --retry 5 --retry-delay 5 '$HEALTH_URL' | grep -q UP"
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
