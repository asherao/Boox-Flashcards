# Deck file format (v2)

The `.json` file produced by **Export** and read by **Import**. Any companion app (Android phone, Windows, scripts)
only needs to read and write this file to stay in sync. No server is involved.

```json
{
  "format": "handwriting-flashcards",
  "version": 2,
  "exportedAt": 1767225600000,
  "decks": [
    {
      "id": "b3c1…uuid",
      "name": "Spanish verbs",
      "createdAt": 1767225000000,
      "cards": [
        {
          "id": "9f2e…uuid",
          "front": { "aspect": 1.5, "strokes": [ { "p": [0.10, 0.20, 0.11, 0.22, 0.13, 0.25], "pr": [0.4, 0.6, 0.5], "w": 0.005, "c": -16777216 } ] },
          "back":  { "aspect": 1.5, "strokes": [] },
          "createdAt": 1767225000000,
          "updatedAt": 1767225000000,
          "dueDay": 20450,
          "intervalDays": 6,
          "ease": 2.5,
          "reps": 2,
          "lapses": 0
        }
      ]
    }
  ]
}
```

## Fields

| Field | Meaning |
|---|---|
| `format` | Must equal `handwriting-flashcards`. |
| `version` | Format version (integer). Readers must reject versions newer than they understand. |
| `exportedAt`, `createdAt`, `updatedAt` | Unix time in milliseconds (UTC). |
| `id` | UUID string, generated once and never changed. Stable across devices. |
| `dueDay` | Local calendar day the card is due, as days since 1970-01-01 (`LocalDate.toEpochDay()`). |
| `intervalDays`, `ease`, `reps`, `lapses` | Scheduler state (see `Scheduler.kt`). `ease` is within 1.3 to 3.0. |
| `aspect` | Side width ÷ height. |
| `strokes[].p` | Flat `[x0, y0, x1, y1, …]`. Both axes are fractions of the **card width**, so `y` of the bottom edge is `1 / aspect`. |
| `strokes[].pr` | Normalized pen pressure 0..1 per point (v2; omitted/empty in v1 files). Rendered width scales with pressure. |
| `strokes[].w` | Base stroke width as a fraction of card width (v2; default 0.005). |
| `strokes[].c` | Stroke color as a signed ARGB integer (v2; default black, -16777216). |

## Merge rules

- Decks and cards are matched by `id`.
- An incoming card replaces the local one only if its `updatedAt` is strictly newer.
- Deck names are not overwritten once a deck exists locally.
- Unknown extra fields must be ignored (forward compatibility).
- Deletions are not propagated yet (there are no tombstones). See the roadmap.
