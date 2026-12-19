# Changelog

All notable changes are documented here. Format based on [Keep a Changelog](https://keepachangelog.com/),
versioning follows [Semantic Versioning](https://semver.org/).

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
