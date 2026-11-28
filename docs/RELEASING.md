# Release Checklist

Use this checklist before cutting a new Blik release (`vX.Y.Z`):

1. Ensure `VERSION_CODE` increments monotonically (automated via git commit count in `android-release.yml` or explicit `workflow_dispatch`).
2. Update `docs/CHANGELOG.md` (move `[Unreleased]` entries under `[X.Y.Z]`).
3. Verify `SECURITY.md` vulnerability contacts and PGP fingerprint are current.
4. Run full local Android verification:
   ```bash
   gradle testDebugUnitTest lintDebug
   ```
5. Verify signed release build locally with your offline keystore:
   ```bash
   KEYSTORE_PATH=blik-release.jks STORE_PASSWORD=... KEY_PASSWORD=... gradle assembleRelease bundleRelease
   ```
6. Commit changelog, create annotated SemVer tag, and push:
   ```bash
   git tag -a vX.Y.Z -m "Blik vX.Y.Z"
   git push origin main --tags
   ```
7. Wait for `.github/workflows/android-release.yml` to publish `blik-X.Y.Z-universal.apk`, `blik-X.Y.Z.aab`, and `SHA256SUMS.txt` to GitHub Releases.
8. Download the published APK on a clean Android device and smoke test:
   - Onboarding -> Phone (`+7`) -> OTP -> Profile + `bID_` -> Chats (`Blink Alerts`)
   - Text / Voice / Sticker / File messages & Blink reaction
   - Voice / Video call initiation
   - Theme, launcher icon, and language persistence across cold start
   - Panic Triple-Tap wipe -> returns to fresh onboarding
9. Verify `sha256sum -c SHA256SUMS.txt` matches downloaded artifacts.
10. Announce release in **Blink Alerts** and community channels.
