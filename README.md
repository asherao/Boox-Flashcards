# Handwriting Flashcards

Write flashcards by hand with a stylus, then study them with spaced repetition. Built first for e-ink tablets
(Onyx Boox), and works on any Android 8.0+ device. Fully offline, no accounts, no tracking.

> **Status: pre-release (v0.4.0).** No release APK has been published yet. v0.1.1 passed CI and was
> hardware-tested on a Boox device with all features working; v0.2.0 added the Boox raw-ink path
> (pen response confirmed great on device).
> Releases will appear under *GitHub Releases* as `handwriting-flashcards-v<version>-release.apk`.

## Features (v0.4.0)

- Decks and cards; each card has a handwritten front and back.
- Study sessions with four grades (Again / Hard / Good / Easy). Each button shows the next interval.
- Interface designed for e-ink: black and white, large touch targets, no animations, paged lists instead of scrolling.
- Stylus-first drawing with undo, confirm-to-clear, and stylus-end eraser; finger drawing is opt-in.
- On Boox devices, the editor uses the Onyx raw-ink path for native low-latency pen feel, armed by
  pen hover over the card (or the Write button), with automatic fallback to the standard canvas if it
  cannot start. Toggle and diagnostics are in Settings.
- Card rows flip front/back on tap, with an Edit button to open the editor.
- Pen pressure shapes stroke width; pen width presets (S/M/L) and ink colors (black/blue/red/green)
  in the editor. Settings has Light/Hard press calibration pads with readouts. Deck format v2 carries
  pressure/width/color; v1 files still import.
- Study page turns request a quality e-ink refresh on Boox to clear ghosting.
- Decks can be renamed from the card list.
- Import and export as a documented JSON file, for backups and for companion apps.
- No network permission. Your cards never leave the device unless you export them.

## Install

1. Download the latest APK from the Releases page.
2. On the device, allow installing from your file manager or browser when prompted.
3. Open the APK and install.

Tip for Boox devices: in the system's per-app refresh settings, pick a fast or balanced refresh mode for this app
to make writing feel more responsive. Exact menu names vary by firmware.

## Design and feature decisions

These are the choices made on behalf of the project, and why.

**Native Android (Kotlin and Jetpack Compose), not cross-platform.** Stylus latency and pressure handling are the
heart of this app, and Boox devices are Android. The data and scheduling logic is plain Kotlin, so it can be shared
with other platforms later.

**Compose foundation only, with no Material library.** Material's ripples and transitions cause ghosting on e-ink.
Writing a few small components (`EButton`, `EField`, `TopBar`, `Paged`) means no animation or ripple can sneak in, and
the dependency list stays short.

**Pure black on white, thick borders, 56 dp minimum targets.** Gray fills dither badly on e-ink and thin lines
vanish. Borders and inversion (white on black) show state instead of shadows or color.

**Page buttons instead of scrolling lists.** Scrolling on e-ink is slow and smeary. Lists show a fixed page of rows
with Prev / Next.

**No dialogs; destructive actions need a second tap.** The button changes to "Confirm" or "Tap again to delete".
Dialogs add full-screen refreshes and fiddly touch targets.

**Stylus-only drawing by default.** This gives palm rejection without needing device-specific APIs. A "Finger" toggle
exists for phones and for devices without a stylus.

**Ink is stored as vector strokes, not images.** Points are normalized to the card width, so a card renders
identically as a large editor canvas, a small thumbnail, or on a different screen. It also keeps files small and
leaves the door open for handwriting recognition and search later.

**SM-2 style scheduler with four grades, not FSRS (yet).** SM-2 is simple, well understood, and unit-tested here. FSRS
gives better schedules but needs per-user parameter tuning to shine. The scheduler is an isolated object, so swapping
it is a contained change. Intervals are whole days and "Again" returns the card tomorrow, with no same-day relearning
queue. That keeps sessions short and the e-ink screen calm. Showing the next interval on each button makes grading
more deliberate.

**Local-first with UUIDs and `updatedAt` timestamps.** Every deck and card has a stable UUID and a modification time,
and import merges by "newest wins". Any device can sync with any other by exchanging one file, without a server or an
account. See [docs/DECK_FORMAT.md](docs/DECK_FORMAT.md).

**No `INTERNET` permission and `allowBackup=false`.** Privacy is enforced by the platform, not just promised.
Export is the supported backup path.

**Handwriting-recognition search is deferred.** The usual on-device option (ML Kit) depends on Google Play services
and a model download, and many Boox devices ship without Play services. A pluggable recognizer is planned, so the
core app stays free of that dependency.

**Vendor SDK only at the edge.** The Onyx pen SDK gives native low-latency ink on Boox, so it is used in the
editor only, behind runtime device detection with a standard-canvas fallback. The `core` package and data
layer stay vendor-free, and the app still builds and runs on any Android 8.0+ device.

**The activity handles configuration changes itself.** Rotating the screen mid-card does not recreate the screen and
lose unsaved ink.

**English only in v0.4.x.** UI strings are inline for now. Moving them to resources for translation is on the roadmap.

## Companion apps

The app was structured so companions are straightforward:

- **Android phone.** The same app runs on phones (finger drawing toggle included). Moving decks between devices uses
  Export and Import today. A later version will add an adaptive layout and a phone-friendly default for finger input.
- **Windows.** The `core` package (`Ink`, `Scheduler`, `DeckFile`) has no Android imports. The plan is to extract it into a
  shared Kotlin module and build a Compose Multiplatform desktop app on top of it, using the same deck file.
- Third-party tools can read and write the file format directly. It is versioned and documented.

## Project layout

```
app/src/main/java/app/handwritingflashcards/
  core/    pure Kotlin: Ink model, Scheduler (SM-2), DeckFile (interchange format)
  data/    Room database, DAO, Repository (import/export merge logic)
  ui/      e-ink components, InkCanvas, screens
  MainViewModel.kt, MainActivity.kt
app/src/test/                   unit tests (scheduler, deck-file validation)
docs/DECK_FORMAT.md             file format spec
.github/workflows/build-apk.yaml manual or tag-triggered APK build
```

## Building from source

Requirements: JDK 17, Android SDK platform 34. The Gradle wrapper is not committed yet, so generate it once with
`gradle wrapper --gradle-version 8.9`, or open the project in Android Studio.

```
./gradlew testDebugUnitTest      # run unit tests
./gradlew assembleDebug          # debug APK for testing
./gradlew assembleRelease        # release APK
```

Debug builds use a shared debug key committed as `app/debug.keystore.b64`, so test builds from CI and
local builds share one signature and install over each other. It is a debug key only; never sign a
release with it.

### Signing a release

Create a keystore once and keep it private (it is git-ignored). Losing it means users cannot update in place.

```
keytool -genkeypair -v -keystore release.jks -alias release -keyalg RSA -keysize 4096 -validity 10000
```

Create `keystore.properties` in the project root (also git-ignored):

```
storeFile=release.jks
storePassword=...
keyAlias=release
keyPassword=...
```

Without it, `assembleRelease` produces an unsigned APK, which Android will not install.

## Versioning and releasing

- Version is `MAJOR.MINOR.PATCH` ([SemVer](https://semver.org/)), set in one place: `APP_VERSION_NAME` in `gradle.properties`.
  `versionCode` is derived (`MAJOR*10000 + MINOR*100 + PATCH`), so it always increases with the version.
- Every release gets a new version number, a `CHANGELOG.md` entry, and an APK named
  `handwriting-flashcards-v<version>-release.apk` attached to a GitHub Release.
- Steps: bump `APP_VERSION_NAME` → update `CHANGELOG.md` → run tests → `assembleRelease` → tag `v<version>` → upload the APK.
- The included GitHub Actions workflow runs only on manual dispatch or a `v*` tag, never on ordinary pushes.

## Roadmap

- Handwriting recognition and search over decks
- Deletion sync (tombstones) in the file format
- FSRS as an alternative scheduler
- Translatable strings, adaptive phone layout
- Shared `core` module and Windows companion
- Anki deck export

## Privacy

The app collects nothing and has no network access. All data stays in the app's private storage until you export it.

## About this code

Designed and written with an AI assistant from the author's specs and test reports, directed by the author.
No warranty; see the license.

## License

[MIT](LICENSE)
