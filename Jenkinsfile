pipeline {
  agent any
  stages {
    stage('Checkout') {
      steps { checkout scm }
    }
    stage('Build Check') {
      steps {
        sh 'ls -la'
      }
    }
  }
}