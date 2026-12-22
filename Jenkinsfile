pipeline {
    agent any

    parameters {
        choice(name: 'ACTION', choices: ['BUILD_AND_DEPLOY', 'DEPLOY_EXISTING_VERSION'], description: 'Build new version or deploy/rollback to an existing stored build')
        string(name: 'EXISTING_TAG', defaultValue: '', description: 'Build tag to deploy when ACTION=DEPLOY_EXISTING_VERSION (e.g., v1.0.0-12)')
    }

    environment {
        REGISTRY = 'localhost:5000'
        IMAGE_NAME = 'opinion-poll'
        NEW_TAG = "v1.0.0-${BUILD_NUMBER}"
    }

    stages {
        stage('Test') {
            when { expression { params.ACTION == 'BUILD_AND_DEPLOY' } }
            steps {
                sh 'mvn test -B'
            }
        }

        stage('Build & Store WAR + Image') {
            when { expression { params.ACTION == 'BUILD_AND_DEPLOY' } }
            steps {
                script {
                    def tag = env.NEW_TAG
                    sh 'mvn package -DskipTests -B'
                    archiveArtifacts artifacts: 'target/*.war', fingerprint: true
                    sh "docker build -t ${REGISTRY}/${IMAGE_NAME}:${tag} -t ${REGISTRY}/${IMAGE_NAME}:latest ."
                    sh "docker push ${REGISTRY}/${IMAGE_NAME}:${tag}"
                    sh "docker push ${REGISTRY}/${IMAGE_NAME}:latest"
                }
            }
        }

        stage('Deploy Selected Build') {
            steps {
                script {
                    def deployTag = (params.ACTION == 'DEPLOY_EXISTING_VERSION' && params.EXISTING_TAG?.trim())
                        ? params.EXISTING_TAG.trim()
                        : env.NEW_TAG
                    echo "Deploying ${REGISTRY}/${IMAGE_NAME}:${deployTag}"
                    sh """
                        docker pull ${REGISTRY}/${IMAGE_NAME}:${deployTag}
                        docker rm -f opinion-poll-app || true
                        docker run -d --name opinion-poll-app -p 8080:8080 \
                          -e DB_URL="\${DB_URL}" \
                          -e DB_USERNAME="\${DB_USERNAME}" \
                          -e DB_PASSWORD="\${DB_PASSWORD}" \
                          -e WAHA_BASE_URL="\${WAHA_BASE_URL}" \
                          -e WAHA_API_KEY="\${WAHA_API_KEY}" \
                          -e APP_BASE_URL="\${APP_BASE_URL}" \
                          ${REGISTRY}/${IMAGE_NAME}:${deployTag}
                    """
                }
            }
        }
    }
}
