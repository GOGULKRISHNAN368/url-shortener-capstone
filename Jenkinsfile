pipeline {
    agent { label 'windows' }
    options { disableConcurrentBuilds() }
    parameters {
        choice(name: 'COMPONENT', choices: ['link', 'redirect', 'analytics', 'web'], description: 'Independent build target')
    }
    stages {
        stage('Frontend') {
            when { expression { params.COMPONENT == 'web' } }
            steps {
                dir('Frontend') {
                    bat 'npm.cmd ci'
                    bat 'npm.cmd run lint'
                    bat 'npm.cmd run build'
                    archiveArtifacts artifacts: 'dist/**', fingerprint: true
                }
            }
        }
        stage('Service tests and image') {
            when { expression { params.COMPONENT != 'web' } }
            steps {
                dir("Backend/${params.COMPONENT}-service") {
                    bat 'mvn.cmd -B verify'
                    junit 'target/surefire-reports/*.xml'
                    bat "docker build -t shortly-${params.COMPONENT}:%GIT_COMMIT% ."
                }
            }
        }
        stage('Offline infrastructure checks') {
            steps {
                dir('infrastructure/aws') {
                    bat 'terraform fmt -check -recursive'
                    bat 'terraform init -backend=false -input=false'
                    bat 'terraform validate'
                    bat 'terraform test'
                }
            }
        }
    }
}
