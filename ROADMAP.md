# Roadmap

Android app (Kotlin + Jetpack Compose) built from the design artifact
"Flashcards — Mobile UI (flat, line-based)", milestone by milestone.

## Done

- **M0** Project setup, theme and components
- **M1** Data layer: Room, FSRS scheduling
- **M2** Home screen, deck creation, debug sample deck
- **M3** Review screen with swipe grading and study queue
- **M4** Deck list with search and filters, day statistics
- **M5** Create and edit cards, image picker, Details
- **M6** Settings, prompt editor, reverse cards (per-deck option, separate schedule per direction)
- **M7** Claude AI with the user's own API key: translate, examples, details, chat, icons
  (four styles drawn in parallel, one auto-drawn per translated card); test the key and
  prompts. OpenAI/Custom stay shown but disabled.

## Next

- **M8** Import and export
  - Anki `.apkg` import/export
  - CSV import (agree on the exact format before building it)

## After M8

- Japanese furigana: readings above the kanji (Anki's `漢字[かんじ]` format, so it carries
  over with .apkg), shown after the card flips; for now Japanese cards keep the reading in
  kana in a separate field
- Design a name and logo for the app
- Statistics: more than the current week (e.g. browse earlier weeks, monthly/longer ranges)
