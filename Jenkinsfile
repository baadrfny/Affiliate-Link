pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '20'))
    }

    environment {
        IMAGE       = 'baadrfny/affiliatelink'
        APP_URL     = 'http://localhost:8080'
        COMPOSE_DIR = '/home/deploy/affiliatelink'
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
                sh './mvnw -B clean verify'
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: 'target/surefire-reports/*.xml'
                    jacoco(
                        execPattern: 'target/jacoco.exec',
                        classPattern: 'target/classes',
                        sourcePattern: 'src/main/java',
                        exclusionPattern: '**/*Test*'
                    )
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
                    sh '''
                        set -eu
                        ssh -o StrictHostKeyChecking=no deploy@your-vps-host \
                            "cd $COMPOSE_DIR && IMAGE_TAG=$TAG docker compose pull && IMAGE_TAG=$TAG docker compose up -d --remove-orphans"
                    '''
                }
            }
        }

        stage('Smoke Test') {
            when { branch 'main' }
            steps {
                sh '''
                    set -eu
                    curl -fsS --retry 5 --retry-delay 5 "$APP_URL/actuator/health" | grep -q '"UP"'
                '''
            }
        }
    }

    post {
        always {
            sh 'docker logout || true'
        }
    }
}