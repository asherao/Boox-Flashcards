# Changelog

All notable changes are documented here. Format based on [Keep a Changelog](https://keepachangelog.com/),
versioning follows [Semantic Versioning](https://semver.org/).

## [0.4.0] - Unreleased

### Added
- Pen pressure: strokes store normalized pressure per point and render with pressure-shaped width,
  on both the Boox raw-ink path and the standard canvas.
- Pen width presets (S/M/L) and ink colors (black/blue/red/green) in the editor.
- Deck format v2 (pressure/width/color per stroke); v1 files still import, old strokes render as before.
- Pressure calibration in Settings: Light press / Hard press pads capture your limits with a readout;
  stroke width maps between them.

## [0.3.0] - Unreleased

### Added
- Pen-hover auto-arm: raw ink arms while the stylus hovers over the card and disarms when it leaves,
  so editor controls (Undo, Clear, Front/Back) stay pen-tappable. Write button remains as fallback.
  Settings diagnostics now report hover events and arm count.
- Card rows flip front/back on tap; Edit button on each row opens the editor.
- Export reminder after creating the first deck.

### Changed
- Test builds are release-like (minified, optimized, not debuggable) and signed with a shared debug
  key, so they install faster and over each other.

## [0.2.0] - Unreleased

### Added
- Boox raw ink: on Onyx devices the card editor uses the Onyx pen SDK raw-drawing path (fast scribble
  refresh scoped to the canvas) for native low-latency ink, committing the same vector strokes as before.
  Automatic fallback to the standard canvas if raw ink cannot start, or on non-Boox devices.
- Settings screen: raw-ink toggle (on by default), Boox detection, and raw-ink diagnostics
  (armed state, committed strokes, canvas size).
- Study page turns and answer reveals request a quality e-ink refresh on Boox to clear ghosting.

## [0.1.1] - Unreleased

### Added
- Deck rename from the card list.
- Stylus-end eraser (removes whole strokes it touches).

### Fixed
- Added `.gitignore` so signing secrets (`keystore.properties`, `*.jks`) cannot be committed by accident.
- Import validation: duplicate/blank ids, invalid scheduler state, bad ink aspect/strokes, and oversized files are rejected instead of crashing or corrupting state.
- Ink points are thinned and clamped to the card, bounding file size and e-ink redraw cost.
- Double-tap guards on Save and grading; unsaved-ink discard and clear now need a confirming second tap.
- Study queue load race, midnight due-count rollover, and landscape/small-screen layout overflow in lists, editor, and study.
- Scheduler: failing a new card is no longer a lapse, and intervals are capped at 10 years.
- CI refuses to produce an unsigned release APK when signing secrets are missing.

## [0.1.0] - Unreleased

### Added
- Decks and cards with handwritten (stylus) front and back sides, stored as vector ink.
- Spaced-repetition study sessions with four grades and interval previews.
- E-ink-first interface: black and white, no animations, no ripples, paged lists.
- JSON import/export (`handwriting-flashcards` format v1) as backup and as the interchange format for companion apps.
- Fully offline: the app declares no network permission.
