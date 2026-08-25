# Jenkins + HashiCorp Vault

The Vault pipeline uses AppRole authentication to get Docker registry credentials from HashiCorp Vault.

## Flow

```
Jenkins
  → AppRole
  → Vault
  → Registry credentials
  → Docker Push
```

## 1. Enable AppRole

```bash
vault auth enable approle
```

## 2. Create Policy

```hcl
path "secret/data/cicd/docker-registry" {
  capabilities = ["read"]
}
```

```bash
vault policy write jenkins-deploy jenkins-deploy.hcl
```

## 3. Create AppRole

```bash
vault write auth/approle/role/jenkins-deploy \
  token_policies="jenkins-deploy" \
  token_type="batch" \
  bind_secret_id=true \
  secret_id_ttl=24h \
  token_ttl=1h \
  token_max_ttl=4h
```

Get the credentials:

```bash
vault read auth/approle/role/jenkins-deploy/role-id

vault write -f auth/approle/role/jenkins-deploy/secret-id
```

Add the Role ID and Secret ID to Jenkins as:

```
vault-approle
```

## 4. Store Registry Credentials

```bash
vault kv put secret/cicd/docker-registry \
  username="docker-user" \
  password="docker-password" \
  registry="registry.example.com"
```

## 5. Jenkins

Configure:

```
Vault URL
    ↓
vault-approle
    ↓
dockerPipelineVault()
```

Example:

```groovy
dockerPipelineVault(
    image: 'registry.example.com/my-app',
    deployHost: 'deploy@server',
    vaultUrl: 'https://vault.example.com:8200'
)
```

**Never commit:**

- Secret IDs
- Vault tokens
- Passwords
- SSH keys

