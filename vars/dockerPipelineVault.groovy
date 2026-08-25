def call(Map config = [:]) {

    String image = required(config, 'image')
    String deployHost = required(config, 'deployHost')
    String vaultUrl = required(config, 'vaultUrl')

    String composeDir = config.get(
        'composeDir',
        '/opt/app'
    )

    String envFile = config.get(
        'envFile',
        '.env'
    )

    String registryPath = config.get(
        'registryPath',
        'secret/cicd/docker-registry'
    )

    String vaultCredential = config.get(
        'vaultCredential',
        'vault-approle'
    )

    String sshCredential = config.get(
        'sshCredential',
        'production-ssh'
    )

    String registry = config.get(
        'registry',
        ''
    )

    pipeline {

        agent any

        environment {
            IMAGE_TAG = "${image}:${BUILD_NUMBER}"
        }

        stages {

            stage('Checkout') {
                steps {
                    echo 'Checking out source code'

                    checkout scm
                }
            }

            stage('Docker Build') {
                steps {
                    echo "Building ${IMAGE_TAG}"

                    sh '''
                        set -e

                        docker build \
                            -t "$IMAGE_TAG" \
                            .
                    '''
                }
            }

            stage('Docker Push') {
                steps {

                    withVault(
                        configuration: [
                            vaultUrl: vaultUrl,
                            vaultCredentialId: vaultCredential,
                            engineVersion: 2
                        ],

                        vaultSecrets: [[
                            path: registryPath,

                            secretValues: [
                                [
                                    envVar: 'REGISTRY_USER',
                                    vaultKey: 'username'
                                ],
                                [
                                    envVar: 'REGISTRY_PASSWORD',
                                    vaultKey: 'password'
                                ],
                                [
                                    envVar: 'VAULT_REGISTRY',
                                    vaultKey: 'registry'
                                ]
                            ]
                        ]]
                    ) {

                        script {

                            if (!registry) {
                                registry = env.VAULT_REGISTRY
                            }

                            if (!registry) {
                                error(
                                    'Docker registry is missing'
                                )
                            }
                        }

                        sh """
                            set +x

                            echo "\$REGISTRY_PASSWORD" | docker login \
                                "${registry}" \
                                --username "\$REGISTRY_USER" \
                                --password-stdin

                            docker push "\$IMAGE_TAG"

                            docker logout "${registry}" || true
                        """
                    }
                }
            }

            stage('Deploy') {
                steps {

                    echo "Deploying ${IMAGE_TAG}"

                    sshagent([sshCredential]) {

                        sh """
                            set -e

                            ssh \
                                -o StrictHostKeyChecking=no \
                                ${deployHost} '
                                    set -e

                                    cd ${composeDir}

                                    if [ ! -f "${envFile}" ]; then
                                        touch "${envFile}"
                                    fi

                                    if grep -q "^IMAGE=" "${envFile}"; then
                                        sed -i "s|^IMAGE=.*|IMAGE=${IMAGE_TAG}|" "${envFile}"
                                    else
                                        echo "IMAGE=${IMAGE_TAG}" >> "${envFile}"
                                    fi

                                    docker compose \
                                        --env-file "${envFile}" \
                                        pull

                                    docker compose \
                                        --env-file "${envFile}" \
                                        up -d

                                    docker image prune -f
                                '
                        """
                    }
                }
            }
        }

        post {

            success {
                echo "Deployment successful: ${IMAGE_TAG}"
            }

            failure {
                echo "Deployment failed: ${IMAGE_TAG}"
            }

            always {
                sh '''
                    docker image rm "$IMAGE_TAG" || true
                '''
            }
        }
    }
}


private String required(
    Map config,
    String name
) {

    if (!config[name]) {
        error("Missing required configuration: ${name}")
    }

    return config[name].toString()
}
