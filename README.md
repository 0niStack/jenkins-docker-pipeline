# Jenkins Shared Library

Reusable Jenkins pipelines for Docker Compose CI/CD.

## What it does

```text
Checkout → Build → Push → SSH → Update .env → Compose Pull → Compose Deploy
```

Supports:

* Docker build
* Docker registry push
* SSH deployment
* Docker Compose deployment
* Jenkins Credentials
* HashiCorp Vault

## Structure

```text
jenkins-shared-library/
├── vars/
│   ├── dockerPipeline.groovy
│   └── dockerPipelineVault.groovy
├── README.md
├── LICENSE
└── .gitignore
```

---

## Normal Pipeline

Uses Jenkins Credentials for the Docker registry.

```groovy
@Library('jenkins-shared-library@v1.0.0') _

dockerPipeline(
    image: 'registry.example.com/customer-api',
    registry: 'registry.example.com',
    deployHost: 'deploy@prod-server-01',
    composeDir: '/opt/customer-api',
    envFile: '.env'
)
```

Required Jenkins credentials:

```text
production-ssh
docker-registry
```

---

## Vault Pipeline

Uses HashiCorp Vault for Docker registry credentials.

```groovy
@Library('jenkins-shared-library@v1.0.0') _

dockerPipelineVault(
    image: 'registry.example.com/customer-api',
    deployHost: 'deploy@prod-server-01',
    vaultUrl: 'https://vault.example.com:8200',
    registryPath: 'secret/cicd/docker-registry',
    composeDir: '/opt/customer-api',
    envFile: '.env'
)
```

Required Jenkins credentials:

```text
production-ssh
vault-approle
```

---

## Deployment Server

The deployment server should contain:

```text
/opt/customer-api/
├── docker-compose.yml
├── .env
└── .env-default
```

### `.env-default`

Use this as the default/template configuration:

```env
IMAGE=registry.example.com/customer-api:latest
HOST_PORT=8080
CONTAINER_PORT=8080
```

### `.env`

The server-specific environment:

```env
IMAGE=registry.example.com/customer-api:1
HOST_PORT=8080
CONTAINER_PORT=8080
```

Jenkins updates only the `IMAGE` value:

```env
IMAGE=registry.example.com/customer-api:42
```

`.env-default` is not modified by Jenkins.

---

## Docker Compose

Example:

```yaml
services:

  app:
    image: ${IMAGE}

    container_name: customer-api

    ports:
      - "${HOST_PORT}:${CONTAINER_PORT}"

    restart: unless-stopped
```

Jenkins runs:

```bash
docker compose --env-file .env pull
docker compose --env-file .env up -d
```

---

## Vault

Example Vault structure:

```text
secret/
└── cicd/
    └── docker-registry
```

The secret should contain:

```text
username
password
registry
```

Example:

```bash
vault kv put secret/cicd/docker-registry \
    username="docker-user" \
    password="change-me" \
    registry="registry.example.com"
```

---

## Vault Policy

Example policy:

```hcl
path "secret/data/cicd/docker-registry" {
  capabilities = ["read"]
}
```

Apply it:

```bash
vault policy write jenkins-deploy jenkins-deploy.hcl
```

---

## AppRole

Enable AppRole:

```bash
vault auth enable approle
```

Create the Jenkins role:

```bash
vault write auth/approle/role/jenkins-deploy \
    token_policies="jenkins-deploy" \
    token_type="batch" \
    bind_secret_id=true
```

Get the Role ID:

```bash
vault read auth/approle/role/jenkins-deploy/role-id
```

Generate a Secret ID:

```bash
vault write -f auth/approle/role/jenkins-deploy/secret-id
```

Add the Role ID and Secret ID to Jenkins as:

```text
vault-approle
```

Do not commit the Secret ID or Vault token to Git.

---

## Jenkins Configuration

Add this repository as a Global Shared Library:

```text
Manage Jenkins
→ System
→ Global Trusted Pipeline Libraries
```

Configure:

```text
Name:
jenkins-shared-library

Default version:
v1.0.0

SCM:
Git

Repository:
https://github.com/your-org/jenkins-shared-library.git
```

Recommended Jenkins credentials:

```text
production-ssh
docker-registry
vault-approle
```

Use only the credentials required by the selected pipeline.

---

## Versioning

Use Git tags:

```text
v1.0.0
v1.1.0
v1.2.0
```

Pin the version in application repositories:

```groovy
@Library('jenkins-shared-library@v1.0.0') _
```

Avoid using `main` for production pipelines.

---

## Security

Never commit:

* Passwords
* API keys
* Vault tokens
* Vault Secret IDs
* SSH private keys
* Registry credentials
* Production secrets

Use Jenkins Credentials or HashiCorp Vault.

Keep `.env` on the deployment server and do not commit it if it contains secrets.

## Requirements

Jenkins agents:

* Docker
* Git
* SSH client

Jenkins plugins:

* SSH Agent
* Credentials Binding
* HashiCorp Vault
* HashiCorp Vault Pipeline

Deployment server:

* Docker
* Docker Compose
* SSH access

