# Local account database schema

Morse Studio uses SQLite on each computer. The database file lives at `%APPDATA%\MorseStudio\morse-studio.db` on Windows. The same logical relationships can be migrated to MySQL when a server and API are added.

```mermaid
erDiagram
    USERS ||--|| USER_SETTINGS : has
    USERS ||--o{ TRANSLATIONS : saves
    USERS {
        INTEGER id PK
        TEXT username UK
        BLOB password_salt
        BLOB password_hash
        TEXT role
        TEXT created_at
    }
    USER_SETTINGS {
        INTEGER user_id PK, FK
        INTEGER sound_enabled
        INTEGER light_enabled
        INTEGER speed
    }
    TRANSLATIONS {
        INTEGER id PK
        INTEGER user_id FK
        TEXT input
        TEXT output
        TEXT direction
        TEXT created_at
    }
```

## Tables

### `users`

- `id`: local account key.
- `username`: unique, case-insensitive username.
- `password_salt` and `password_hash`: salted PBKDF2-HMAC-SHA256 credentials; never store a plain-text password.
- `role`: `ADMIN` or `USER`. First-run setup creates the first administrator. Public sign-up always creates a `USER` account.
- `created_at`: UTC timestamp in ISO-8601 format.

### `user_settings`

One row per user. `sound_enabled` and `light_enabled` are 0/1 values; `speed` is 1 (slow), 2 (steady), or 3 (fast). Deleting an account also removes its settings.

### `translations`

Each saved translation belongs to one user. Direction is `TEXT_TO_MORSE` or `MORSE_TO_TEXT`; timestamps are stored in UTC. The UI shows the latest 50 rows, while the database keeps the saved history until that user clears it or the account is removed.

## Access rules

- Users can read and clear only their own history and change only their own playback settings.
- Admins can create and remove accounts, but the UI does not expose other users' translation contents.
- The current desktop build is local-only. Accounts are not shared between computers. A future XAMPP/MySQL deployment needs an API between the desktop UI and server; the SQLite file should not be shared directly over a network.
