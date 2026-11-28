# Contributing to Blik

Thank you for helping build a fast, private messenger!

## Branch Protection & Workflow

- Target `main` via Pull Requests (direct pushes to `main` are blocked).
- Every PR requires:
  1. Passing `android-ci.yml` and `backend-ci.yml` checks.
  2. Up-to-date branch with `main`.
  3. Code owner review (`@blik-security` required for `core/crypto/`, `feature/auth/`, and `backend/internal/auth/`).

## Local Checks

```bash
# Android unit tests + debug APK
gradle :core:crypto:testDebugUnitTest :app:testDebugUnitTest assembleDebug

# Backend tests
cd backend && go test ./...
```

## Coding Style

- Follow `.editorconfig` (UTF-8, LF, 4-space Kotlin, 2-space YAML/MD, tabs for Go via `gofmt`).
- Never commit `.jks`, `.keystore`, `.env`, or API keys.
- Use Conventional Commits (`feat:`, `fix:`, `security:`, `docs:`, `chore:`) so release notes generate cleanly.
