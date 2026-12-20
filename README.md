# CreatorPulse Pro — AI YouTube Channel Video Studio & Compliance Platform

**Last Updated:** `12/19/2026`  
**Application ID:** `com.aistudio.creatorpulse.kxpvqm` (`namespace = "com.example"`)  
**Runtime Toolchain:** OpenJDK `21.0.13.1` (Java 17 bytecode target) · Kotlin `2.4.21` · Gradle `9.3.1` · AGP `9.1.1` · Android SDK `minSdk 24` / `compileSdk 37` / `targetSdk 37`  
**Core Libraries:** Jetpack Compose BOM `2026.06.01` · Firebase BoM `35.1.0` · Jetpack Media3 `1.11.1` · Google Play Billing `9.2.1` · Maps Compose `10.0.0` · AndroidX ExifInterface `1.4.2` · CycloneDX BOM `3.6.1`

---

## Project Architecture Map

```text
.
├── .env.example                                  # Optional MAPS_API_KEY placeholder (no GEMINI_API_KEY)
├── SECURITY.md                                   # EU Cyber Resilience Act 24h triage & disclosure SLA
├── build.gradle.kts                              # Root Gradle plugin declarations
├── firestore.rules                               # Zero-trust UID-scoped Firestore rules (7 collections)
├── firestore.test.js                             # @firebase/rules-unit-testing suite (5/5 passing)
├── firebase-blueprint.json                       # Canonical Firestore entity & collection schema
├── firebase.json                                 # Single-DB Firestore emulator binding (port 8085)
├── gradle/libs.versions.toml                     # Version catalog for all Android & Firebase deps
├── metadata.json                                 # AI Studio platform identity metadata
├── settings.gradle.kts                           # Project name ("CreatorPulse Pro") & repositories
└── app/
    ├── build.gradle.kts                          # App module config, R8 release shrinking, Secrets plugin
    ├── google-services.json                      # Provisioned Firebase Android client & OAuth config
    ├── proguard-rules.pro                        # @Keep & Firestore model serialization rules
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml               # allowBackup=false, FileProvider, INTERNET/RECORD_AUDIO
        │   ├── res/                              # Adaptive launcher icon, studio hero banner, bundled TTFs
        │   └── java/com/example/
        │       ├── MainActivity.kt               # App Check init first, CredentialManager gate, adaptive shell
        │       ├── ai/
        │       │   └── GeminiStudioRepository.kt # Storyboards, TTS WAVs, Nano Banana images, Live & Neon
        │       ├── audio/
        │       │   └── LoudnessMasterDsp.kt      # Two-pass ITU-R BS.1770 (-14.0 LUFS / -1.0 dBTP) DSP
        │       ├── auth/
        │       │   ├── AppCheckInit.kt           # Debug Intent token (.commit()) & Release reCAPTCHA
        │       │   └── GoogleAuthHelper.kt       # Credential Manager Google Sign-In & AuthScreen
        │       ├── billing/
        │       │   └── PlayBillingRepository.kt  # Play Billing 9.2.1 + BuildConfig.DEBUG-gated preview
        │       ├── compliance/
        │       │   └── ComplianceEngine.kt       # YPP gate, SSRF validator, USD estimator, C2PA, <=2MB JPEG
        │       ├── data/
        │       │   ├── FirestoreErrorHandler.kt  # Structured JSON error logger for Firestore ops
        │       │   ├── StudioModels.kt           # @Keep Firestore entities & domain state models
        │       │   ├── StudioPreferencesStore.kt # DataStore prefs + debug-only tier preview key
        │       │   └── StudioRepository.kt       # UID-scoped Firestore flows, DPDP export & erasure
        │       ├── media/
        │       │   └── Media3ExportEngine.kt     # MediaCodecList scan, 4K120/4K60 Transformer, MediaExtractor
        │       ├── network/
        │       │   └── CompanionBackendContract.kt # SSRF-validated OkHttp client for YouTube upload APIs
        │       └── ui/
        │           ├── StudioViewModel.kt        # UID-keyed state orchestration across studio decks
        │           ├── components/StudioComponents.kt # Safe-zone overlay, Live Voice Orb, metric cards
        │           ├── screens/
        │           │   ├── PipelineStudioScreen.kt
        │           │   ├── RenderDeckScreen.kt
        │           │   ├── LiveLabAndScoutScreen.kt
        │           │   └── ComplianceAndBillingScreen.kt
        │           └── theme/{Color,Theme,Type}.kt
        └── test/java/com/example/
            ├── ExampleRobolectricTest.kt
            ├── ExampleUnitTest.kt
            ├── StudioCoreUnitTests.kt            # YPP, SSRF, ITU-R BS.1770 LUFS, Billing & USD tests
            └── ThumbnailProvenanceRobolectricTest.kt # <=2MB JPEG & EXIF Art. 50 provenance test
```

---

## Tech Stack & Agent Coding Constraints

- **Media & Frame-Rate Rules (`Media3ExportEngine.kt`, `LoudnessMasterDsp.kt`):**
  - Dual-output SDR pipeline: **Native 4K @ 120 FPS** (`3840×2160`, HEVC, 68 Mbps, 0.5s closed GOP) and **YouTube Delivery 4K @ 60 FPS** (`FrameDropEffect.createSimpleFrameDropEffect(120f, 60f)` clean 2:1 integer decimation, H.264, 58 Mbps SDR) plus `1080×1920 @ 60 FPS` Shorts.
  - Enforce `Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL` (8-bit SDR BT.709) and inspect `MediaCodecList` beforehand so hardware encoder ceilings are reported truthfully.
  - Master all voiceover/BGM mixes to **`-14.0 LUFS` integrated / `<= -1.0 dBTP` true peak** using two-pass ITU-R BS.1770 K-weighted DSP at 48 kHz stereo.
  - Never mark an MP4 export verified without passing `MediaExtractor` + `MediaFormat` inspection.
- **Firebase AI Logic & App Check (`GeminiStudioRepository.kt`, `AppCheckInit.kt`):**
  - Call `configureAppCheck(this, intent)` as the first statement in `MainActivity.onCreate()` after `super.onCreate(savedInstanceState)` (with synchronous `.commit()` in debug).
  - General & storyboard JSON uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with automatic failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`); Deep Strategy uses `gemini-4-carbon` (`ThinkingLevel.HIGH`); TTS uses `gemini-3.8-flash-tts`; Images/4K Thumbnails use `gemini-nano-banana-2.1` / `gemini-3-pro-image` (never pass `ThinkingLevel.LOW` to `gemini-nano-banana-2.1`); Multimodal clip analysis uses `gemini-4-neon`; Live Voice uses `gemini-4-live` gated by `RECORD_AUDIO` and DPDP consent.
  - Never add `GEMINI_API_KEY` or mock AI/Canvas fallback outputs.
- **Firestore & Auth (`StudioRepository.kt`, `GoogleAuthHelper.kt`, `firestore.rules`):**
  - Always obtain Firestore via `FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))` (never parameterless `getInstance()` or `Firebase.firestore`).
  - Authenticate exclusively with Jetpack `CredentialManager` (`GetSignInWithGoogleOption` / `GetGoogleIdOption`); never use `signInAnonymously()`.
  - Models use `@Keep`, `@IgnoreExtraProperties`, `@DocumentId` (never include `"id"` in write maps), `FieldValue.serverTimestamp()`, and `ServerTimestampBehavior.ESTIMATE`.
- **Compliance, Security & Protected Files:**
  - Validate any external companion URL via `ComplianceEngine.validateExternalEndpointUrl()` (HTTPS only, SSRF DNS/IP blocking for loopback, RFC1918, link-local `169.254/16`, ULA).
  - Keep debug billing entitlement overrides strictly gated behind `BuildConfig.DEBUG`.
  - Use Android Photo Picker (`PickVisualMedia`) for media selection; never request `READ_EXTERNAL_STORAGE` or `READ_MEDIA_*`.
  - **Do NOT modify** `signingConfigs` in `app/build.gradle.kts`, `debug.keystore*`, or `app/google-services.json`.

---

## Zero-Friction Setup & CLI Commands

```bash
# 1. Run JVM unit tests + Robolectric tests
./gradlew :app:testDebugUnitTest

# 2. Run Android Lint (debug)
./gradlew :app:lintDebug

# 3. Compile release Kotlin sources (with R8 verification via assembleRelease when keystore is supplied)
./gradlew :app:compileReleaseKotlin

# 4. Build Debug APK
./gradlew :app:assembleDebug

# 5. Generate CycloneDX Software Bill of Materials (app/build/reports/cyclonedx/bom.json & bom.xml)
./gradlew :app:cyclonedxBom

# 6. Build signed Release APK (requires release keystore env vars or my-upload-key.jks)
./gradlew :app:assembleRelease

# 7. Run Firestore Security Rules unit tests against local emulator (port 8085)
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

---

## Environment & Build Variables

| Variable | Required | Description | Example / Dummy Format |
| :--- | :--- | :--- | :--- |
| `MAPS_API_KEY` | Optional | Google Maps Android SDK key injected via Secrets plugin (`.env` / AI Studio Secrets). When unset or left as placeholder, Location Scout uses Search-grounded cards + external Maps intents. | `MY_MAPS_API_KEY` |
| `KEYSTORE_PATH` | Release Only | Path to Android release upload keystore used by `signingConfigs.release` in `app/build.gradle.kts`. | `/path/to/my-upload-key.jks` |
| `STORE_PASSWORD` | Release Only | Keystore password for release signing. | `change_me_store_password` |
| `KEY_PASSWORD` | Release Only | Upload key alias password for release signing. | `change_me_key_password` |
| `FIRESTORE_EMULATOR_HOST` | Testing Only | Host/port for local Firestore Rules unit test runner (`firestore.test.js`). | `127.0.0.1:8085` |
