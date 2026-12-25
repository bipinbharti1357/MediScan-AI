# MediScan AI – Medical Report Analyzer

Android app that reads lab reports (PDF, photo, camera) on the device, compares each result with the
range printed by the laboratory, and explains it in plain language. It does not diagnose.

See [CODE_STRUCTURE.md](CODE_STRUCTURE.md) for the package layout, main flow and where to change things.

## Features

- Add reports from a PDF, gallery images or the camera (up to 20 pages, 20 MB per file)
- Offline text recognition, with page rotation and image enhancement
- Review screen to correct every extracted value before it is saved
- 242 known lab tests with explanations: blood count, blood sugar, lipids, kidney, liver, thyroid, heart, electrolytes,
  minerals, iron, vitamins, hormones, inflammation, clotting, enzymes, tumor markers, urine and infections
- Worded results such as Negative, Reactive, Nil or 1+, and microscope counts such as 2-3 /hpf
- Other tests are picked up from the report table under their printed name, and must be confirmed by the user
- The laboratory's minimum and maximum shown for every result that has a range
- Normal, High or Low status based on the laboratory's own range
- Plain-language summary with questions to ask a doctor
- Separate reports, dashboard and trends for each family member
- Dashboard, searchable history, trend charts and personal notes
- Password-encrypted backup to a file, and restore on another phone
- Encrypted storage, screenshot blocking, light and dark themes

## Tech stack

Kotlin, Jetpack Compose (Material 3), MVVM + Clean Architecture, Hilt, Coroutines and Flow, Room + SQLCipher,
DataStore, CameraX, ML Kit Text Recognition, LiteRT, Android PdfRenderer.

## Build

Android Studio with AGP 9.2 support, JDK 17+, SDK 36.1. Min SDK 27.

```
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest            # parser, analysis, ViewModels
./gradlew :app:connectedDebugAndroidTest    # OCR, PDF, encryption, LiteRT, migration (needs a device)
```

For faster local builds add `-Pandroid.injected.build.abi=x86_64` (or `arm64-v8a`). Release builds
include native libraries for every ABI, so ship an App Bundle (`bundleRelease`), not a universal APK.

## How it works

Flow: import → page images → OCR → `RowAssembler` (rebuilds table rows) → `LabRowParser` → user review →
`StatusEvaluator` + `SummaryGenerator` → encrypted database.

## Test the release build too

R8 removes code it thinks is unused, so a release build can fail where debug works. ML Kit's constructors were
once removed this way and every scan failed; `app/proguard-rules.pro` now keeps them. After updating libraries,
scan a report in a release build. APKs built with `-Pandroid.injected.build.abi` are test-only: install them with
`adb install -t`, and never publish them.

## Rules the code follows

- **No built-in reference ranges.** Status comes from the report's range, else the lab's H/L mark, else "No range".
- **"Positive" is not judged by itself.** A worded result is Normal or Abnormal only when the report prints the
  expected result. A result that differs from it must be confirmed by the user.
- **Ambiguous text is never guessed.** The parser attaches a `ReviewReason` and the user must confirm, edit or
  remove the result before analysis. Ranges that depend on sex or age are not chosen automatically.
- **ML has no say in medical results.** The LiteRT model only suggests the report category.
- **Nothing leaves the device.** The manifest removes the INTERNET permission and ML Kit's telemetry upload.
- **People are never mixed.** Every report belongs to one person, chosen on the review screen. Someone who still has
  reports can't be removed.
- **Restoring only adds.** It never removes or changes saved reports, and a failed restore changes nothing.
- **Encrypted at rest.** Random keys wrapped by Android Keystore protect the database (SQLCipher) and page images
  (AES-GCM). Android's own backups are off. Pages of an unsaved scan are plain files in the app's private cache until saved,
  discarded, or replaced.

## The classifier

`tools/ml/train_report_classifier.py` regenerates the model in `app/src/main/assets/ml`. It is trained on
**synthetic** text; evaluate it on real, consented, de-identified reports before trusting its accuracy.
To add a report type, add it to `PANELS` and `HELD_OUT` in the script and to `ReportType` in `Report.kt`, then rerun
the script. Never edit `report_type_labels.txt` by hand: its lines must match the model's outputs.
LiteRT has no 32-bit x86 library, so on those emulators the app runs without the suggestion.

## The summary

`OnDeviceSummaryGenerator` is rule-based, not a language model. To use an LLM, bind another `SummaryGenerator`
in `BindingsModule`. A cloud model would need the INTERNET permission back, explicit user consent per upload,
and changes to the privacy texts.

## Backups

A `.mediscan` file is encrypted with a key made from the user's password (PBKDF2-SHA256, AES-256-GCM in chunks). A
forgotten password can't be recovered. Backups already made must stay readable, so when a field is added to the
database, add it to `BackupCodec` with a default for older files, and extend `BackupTest`.

## Database changes

Raise the version in `MediScanDatabase`, add a migration in `Migrations.kt`, extend `MigrationTest`, and commit
the new file in `app/schemas`.

## Before publishing

- Have a clinician review `ParameterCatalog` and the summary texts.
- Change `applicationId` from `com.example.mediscanai` (Google Play rejects `com.example`), replace the default launcher icon, and set up signing.
- Check local medical-device and health-data rules for the countries you target.
