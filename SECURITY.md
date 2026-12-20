# Security & Vulnerability Disclosure Policy (CreatorPulse Pro)

In accordance with the **EU Cyber Resilience Act (CRA)** active vulnerability reporting obligations (effective September 11, 2026), **CreatorPulse Pro** maintains an explicit **24-hour triage SLA** for active or exploited vulnerabilities affecting the Android application, media export pipeline, authentication, or compliance storage.

## Reporting a Vulnerability
- **Triage SLA:** Initial acknowledgment and severity triage within **24 hours** of report receipt.
- **Remediation Target:** Critical/High security issues patched and re-released with updated CycloneDX SBOM attestation (`./gradlew cyclonedxBom`).
- **Scope:**
  - SSRF URL validation bypasses in asset/webhook inspection
  - Firestore security rule bypasses or cross-tenant leaks
  - Play Billing entitlement spoofing outside `BuildConfig.DEBUG`
  - Unintended PII/biometric leakage in exports, backups, or crash logs
  - Embedded provenance (MP4 metadata / JPEG EXIF / C2PA JSON) tampering

## Release Integrity Controls
- `android:allowBackup="false"` and scoped `data_extraction_rules.xml` / `backup_rules.xml`
- R8 code shrinking and obfuscation enabled on `release` builds
- Software Bill of Materials (SBOM) generated via CycloneDX Gradle plugin (`./gradlew cyclonedxBom`)
