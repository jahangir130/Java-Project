# Morse Studio

A lightweight, offline Java desktop app for translating text to Morse code and back.

## Run on Windows

1. Install Java JDK 17 or newer.
2. Double-click `run.bat`.

The launcher compiles the app into the `out` folder and opens the desktop window. The SQLite JDBC driver and its logging libraries are included in `lib`, so the app works offline after the project has been downloaded.

## Local accounts and database

- On first launch, create the administrator account.
- Anyone can create a standard user account from the sign-in screen; the administrator can also create or remove local accounts from **Accounts**.
- Each account has its own saved translation history and playback settings.
- Passwords are stored as salted PBKDF2 hashes, not plain text.
- The SQLite database is stored in `%APPDATA%\MorseStudio\morse-studio.db` on Windows. No server is used, so accounts and history are local to each computer until a server is added. This desktop build does not share accounts between computers.
- Account deletion also deletes that account's history.

## Project layout

- `src/main/java/com/morsestudio/MorseStudio.java` — application entry point
- `ui/` — Swing window, theme, and reusable UI pieces
- `core/` — Morse alphabet and text/code conversion
- `model/` — translation direction and history record
- `history/` — recent translation storage
- `playback/` — audio, light, and playback speed handling
- `docs/DATABASE_SCHEMA.md` — local account and history schema, with server migration notes

## Features

- Live English-to-Morse and Morse-to-English translation, with preview work kept off the UI thread
- Letters, digits, and common punctuation
- Copy, save, and replay translations
- Persistent, user-specific history (latest 50 shown in the app)
- Admin and user roles with local sign-in and account management
- Adjustable playback sound, signal light, and speed; one audio device is reused for each message
- Full Morse code reference chart
- Unknown input is reported clearly instead of crashing
