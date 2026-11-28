# Deployment & Release Signing Guide

Follow these steps to deploy the Blik backend and configure automated signed Android APK + AAB releases in under 10 minutes.

## 1. One-Time Android Release Keystore Setup

Generate your upload/release keystore offline:

```bash
keytool -genkey -v -keystore blik-release.jks -keyalg RSA \
  -keysize 4096 -validity 10000 -alias upload

base64 -w0 blik-release.jks > blik-release.jks.b64
```

> **CRITICAL:** Back up `blik-release.jks` offline (encrypted USB or hardware vault). Losing this keystore permanently prevents shipping updates to existing installs of `app.blik.messenger`. Never commit `.jks` or `.b64` files to Git.

## 2. Configure GitHub Repository Secrets

Add these secrets under **Settings -> Secrets and variables -> Actions**:

### Android Release Signing
- `ANDROID_KEYSTORE_BASE64`: Contents of `blik-release.jks.b64`
- `STORE_PASSWORD` (or `ANDROID_KEYSTORE_PASSWORD`): Keystore password
- `KEY_PASSWORD` (or `ANDROID_KEY_PASSWORD`): Key alias password (`upload`)

### Optional Release Notifications
- `DISCORD_WEBHOOK_URL`: Discord webhook URL for release announcements
- `TELEGRAM_RELEASE_BOT_TOKEN` & `TELEGRAM_RELEASE_CHAT_ID`: Telegram bot release broadcast

### Backend Production Secrets (K8s / Terraform)
- `POSTGRES_URL`
- `JWT_ED25519_SEED`
- `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN`, `TWILIO_VERIFY_SERVICE_SID`
- `TENOR_API_KEY`
- `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`
- `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`

## 3. Local Backend Stack (Docker Compose)

```bash
cp backend/.env.example backend/.env
docker compose up -d --build
```

Verify health:

```bash
curl http://localhost:8080/healthz
```

## 4. Production Infrastructure (AWS + EKS + Helm)

1. Provision VPC, RDS Postgres 16, ElastiCache Redis 7, S3 encrypted media bucket, and EKS nodes:
   ```bash
   cd infra/terraform
   terraform init
   terraform plan -var="environment=prod"
   terraform apply -var="environment=prod"
   ```
2. Create Kubernetes secret `blik-backend-secrets` and deploy Helm chart:
   ```bash
   helm upgrade --install blik infra/helm/blik --namespace blik --create-namespace
   ```
