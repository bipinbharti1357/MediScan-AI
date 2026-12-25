# Code structure

How the code is organised and where to make common changes. For features and build steps, see [README.md](README.md).

## Architecture

MVVM with Clean Architecture, in a single Gradle module (`app`). Layers are separated by package.

```
presentation ──► domain ◄── data
                   ▲
                   └─────── ml
```

- `domain` defines models, rules and repository interfaces. It doesn't depend on the Android framework.
- `data` and `ml` implement those interfaces.
- `presentation` uses the interfaces and use cases, never Room or ML Kit directly.
- `di` connects implementations to interfaces with Hilt.

## Project root

```
MediScanAI/
├── app/
│   ├── build.gradle.kts         App config and dependencies
│   ├── proguard-rules.pro       R8 keep rules (SQLCipher, LiteRT, ML Kit)
│   ├── schemas/                 Exported Room schemas, used by MigrationTest
│   └── src/
│       ├── main/                App code, resources, ML assets
│       ├── test/                Unit tests (run on the computer)
│       └── androidTest/         Device tests (need an emulator or phone)
├── gradle/libs.versions.toml    All library versions
├── tools/ml/                    Script that trains the report-type classifier
├── README.md
└── CODE_STRUCTURE.md
```

## Source files

All paths are under `app/src/main/java/com/example/mediscanai/`.

### Root and `core`

| File | Purpose |
|---|---|
| `MediScanApp.kt` | Application class, starts Hilt |
| `MainActivity.kt` | Single activity: theme, screenshot blocking, navigation host |
| `core/AppError.kt` | Every failure the app can explain, with its user message |
| `core/Dispatchers.kt` | Hilt qualifiers for the IO and Default dispatchers |

### `domain`: rules and models

| File | Purpose |
|---|---|
| `model/Report.kt` | Saved report, parameter, reference range, status, analysis, dashboard and trend models |
| `model/Person.kt` | A person reports belong to, and who is shown now |
| `model/Draft.kt` | The report being scanned: pages, OCR lines, extracted values, reasons to review |
| `model/Backup.kt` | Outcome of a restore |
| `model/Settings.kt` | App settings and their defaults |
| `model/Numbers.kt` | Parsing and formatting of lab numbers |
| `model/WordResult.kt` | Worded results (Negative, Reactive, 1+) and microscope counts (2-3) |
| `catalog/ParameterCatalog.kt` | Known lab tests: names, aliases, explanations. Holds no reference ranges |
| `catalog/MoreTests.kt` | Less common lab tests, added to the catalog |
| `catalog/SpecialistTests.kt` | Specialist lab tests, added to the catalog |
| `catalog/UrineAndInfectionTests.kt` | Urine and infection tests, and which tests may have a worded result |
| `parsing/RowAssembler.kt` | Rebuilds table rows from OCR line positions |
| `parsing/LabRowParser.kt` | Turns a row into test, value, unit, range and flag. Also accepts clear rows for tests not in the catalog |
| `parsing/UnitMatcher.kt` | Recognises units and fixes common OCR mistakes in them |
| `parsing/ReportDateParser.kt` | Finds the report date |
| `analysis/StatusEvaluator.kt` | Decides Normal, High, Low or No range |
| `analysis/SummaryGenerator.kt` | Interface for the report summary |
| `analysis/OnDeviceSummaryGenerator.kt` | Rule-based implementation of the summary |
| `analysis/ReportTypeResolver.kt` | Picks the report type from the tests found and the classifier's suggestion |
| `repository/Repositories.kt` | Interfaces: reports, people, backups, draft, OCR, classifier, settings |
| `usecase/ExtractReportUseCase.kt` | OCR → rows → parameters, with progress |
| `usecase/AnalyzeAndSaveReportUseCase.kt` | Evaluates reviewed values, builds the summary, saves |
| `usecase/PeopleUseCases.kt` | Everyone and the active person; choosing the active person |
| `usecase/ReportUseCases.kt` | Dashboard, search, single report, trend, delete one, delete all |

### `data`: storage and device access

| File | Purpose |
|---|---|
| `local/MediScanDatabase.kt` | Room database definition |
| `local/Entities.kt` | Tables and query result classes |
| `local/ReportDao.kt` | `PersonDao`, `ReportDao`, `ParameterDao` and `AnalysisDao` |
| `local/Converters.kt` | Room type converters |
| `local/Migrations.kt` | Database migrations |
| `document/DocumentDataSource.kt` | Imports PDFs and images as page images, enforces size and page limits |
| `document/DocumentFormat.kt` | Detects the file type from its content, not its name |
| `ocr/MlKitTextRecognition.kt` | Offline ML Kit text recognition |
| `repository/ReportRepositoryImpl.kt` | Saved reports and their pages |
| `repository/PeopleRepositoryImpl.kt` | People: add, rename, remove |
| `repository/StorageCalls.kt` | Turns storage failures into `AppError` |
| `repository/DraftRepositoryImpl.kt` | The current scan |
| `repository/Mappers.kt` | Entity ↔ domain model conversion |
| `repository/PageImages.kt` | Page image helper |
| `backup/BackupCrypto.kt` | Password-encrypted file container |
| `backup/BackupCodec.kt` | Reports and people as JSON |
| `backup/BackupRepositoryImpl.kt` | Writes and restores backup files |
| `security/KeyVault.kt` | Encryption keys protected by Android Keystore |
| `security/EncryptedPageStore.kt` | Encrypted page image files |
| `settings/SettingsRepositoryImpl.kt` | Settings in DataStore |

### `ml`: image preparation and classifier

| File | Purpose |
|---|---|
| `ImagePreprocessor.kt` | Rotates and enhances pages before OCR |
| `ModelManager.kt` | Loads the LiteRT model, vocabulary and labels; contains the inference engine |
| `TextFeatureExtractor.kt` | Turns text into model input |
| `LiteRtReportClassifier.kt` | Suggests the report type; returns nothing if the model can't run |

Model files are in `app/src/main/assets/ml/`.

### `di`

| File | Purpose |
|---|---|
| `AppModule.kt` | Provides the database, settings store, dispatchers and clock; binds interfaces to implementations |

### `presentation`: screens and ViewModels

| Package | Screens | ViewModel |
|---|---|---|
| `onboarding` | `OnboardingScreens.kt`: Splash, Onboarding | `MainViewModel` (in `presentation`) |
| `home` | `HomeScreen.kt`: Dashboard | `HomeViewModel` |
| `capture` | `UploadScreen.kt`, `CameraScreen.kt`, `PreviewScreen.kt` | `CaptureViewModel` |
| `capture` | `ProcessingScreen.kt`: OCR progress | `ProcessingViewModel` |
| `review` | `ReviewScreen.kt`: check and correct values | `ReviewViewModel`, `EditableParameter` |
| `report` | `AnalysisScreen.kt`: Analysis, Summary | `ReportViewModel` |
| `report` | `DetailsScreen.kt`: report details, pages, notes | `ReportViewModel` |
| `report` | `ParameterScreen.kt`: one test and its trend | `ParameterViewModel` |
| `history` | `HistoryScreen.kt`: search and delete | `HistoryViewModel` |
| `people` | `PeopleScreen.kt`: manage people, and the switcher in the top bar | `PeopleViewModel` |
| `backup` | `BackupScreen.kt`: save and restore a backup | `BackupViewModel` |
| `settings` | `SettingsScreen.kt`: Settings, Privacy and Disclaimer | `SettingsViewModel` |

Shared UI:

| File | Purpose |
|---|---|
| `navigation/Routes.kt` | Route names and builders |
| `navigation/MediScanNavHost.kt` | Navigation graph and bottom bar |
| `theme/Theme.kt` | Light and dark colours, status colours |
| `components/Common.kt` | Scaffold, cards, dialogs, loading and message states |
| `components/StatusUi.kt` | Status chip, parameter card, status breakdown |
| `components/TrendChart.kt` | Trend chart for one test |
| `components/PageImage.kt` | Page image loading and zoom |
| `components/DateFields.kt` | Date and date-range pickers |

## Main flow

```
Upload / Camera      DraftRepository.import() or addCapture()
      ▼
Preview              rotate or remove pages
      ▼
Processing           ExtractReportUseCase
                       ImagePreprocessor → MlKitTextRecognition → RowAssembler
                       → LabRowParser → ReportDateParser → ReportTypeResolver
      ▼
Review               user chooses the person, and confirms, edits or removes values
      ▼
Save                 AnalyzeAndSaveReportUseCase
                       StatusEvaluator → SummaryGenerator → ReportRepository
      ▼
Analysis             Summary, Parameter details
```

## Navigation

```
Splash ─► Onboarding (first launch) ─► Home
Bottom bar: Home | Reports | Settings ─► Privacy, Backup
Home, Reports, Settings or Review ─► People
Home ─► Upload or Camera ─► Preview ─► Processing ─► Review ─► Analysis
Analysis ─► Summary, Parameter
Home or Reports ─► Details ─► Analysis, Summary
```

## Database

Room with SQLCipher, file `mediscan.db`, schema version 4.

| Table | Entity | Contents |
|---|---|---|
| `people` | `PersonEntity` | Name. Always has at least one row, "Me" at first |
| `medical_reports` | `MedicalReportEntity` | Person, title, type, dates, source, page count, notes |
| `medical_parameters` | `MedicalParameterEntity` | One row per result: value, unit, range, lab flag, status |
| `report_analyses` | `ReportAnalysisEntity` | One summary per report |

Deleting a report also deletes its parameters and analysis.

## Tests

| File | Covers |
|---|---|
| `test/.../domain/LabRowParserTest.kt` | Reading results from rows |
| `test/.../domain/ParsingSupportTest.kt` | Parsing helpers |
| `test/.../domain/AnalysisTest.kt` | Status rules and summary |
| `test/.../data/DataTest.kt` | Data layer logic |
| `test/.../data/BackupTest.kt` | Backup encryption and contents |
| `test/.../ml/MlTest.kt` | ML helpers |
| `test/.../presentation/ViewModelTest.kt` | ViewModels |
| `test/.../Fakes.kt` | Fake repositories shared by the tests |
| `androidTest/.../OnDevicePipelineTest.kt` | PDF, OCR, encryption and classifier on a device |
| `androidTest/.../BackupRestoreTest.kt` | Backing up and restoring on a device |
| `androidTest/.../MigrationTest.kt` | Database migrations 1 → 2 → 3 → 4 |

## Where to change things

| To do this | Edit |
|---|---|
| Add a lab test | `ParameterCatalog.kt` or `MoreTests.kt`, then add a case to `LabRowParserTest` |
| Support a new result word | `WordResult.kt`, then add a case to `LabRowParserTest` |
| Support a new unit | `UnitMatcher.kt` |
| Change High/Low rules | `StatusEvaluator.kt`, `AnalysisTest` |
| Change summary wording | `OnDeviceSummaryGenerator.kt` |
| Use a different summary engine | Implement `SummaryGenerator`, bind it in `AppModule.kt` |
| Add a screen | New screen and ViewModel, `Routes.kt`, `MediScanNavHost.kt` |
| Change the database | `Entities.kt`, version in `MediScanDatabase.kt`, `Migrations.kt`, `MigrationTest`, `BackupCodec.kt` |
| Add a setting | `model/Settings.kt`, `SettingsRepositoryImpl.kt`, `SettingsScreen.kt` |
| Change colours | `Theme.kt` |
| Change file limits | `DocumentDataSource.kt` |
