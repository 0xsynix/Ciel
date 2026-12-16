# Replay history and backup compatibility

## Desktop recording and storage

Android, Android TV, Desktop, and the web app record locally played tracks, measured listening time, Replay totals, and individual listening sessions. Monthly files keep the existing aggregate Replay data and a `history` list with one row per listening session: track metadata, start time, measured milliseconds, and whether it met the play threshold. Android TV uses the Android recorder; Desktop stores its monthly buckets in Electron's app data folder at `config/listening.json`; the browser uses IndexedDB. Android now retains all stored months instead of deleting history after three years. Chart aggregates still cap their displayed track/name rows, while session history retains up to 50,000 sessions per month.

Desktop keeps imported date-less totals separately at `config/listening-undated.json`; other devices' synced buckets remain in `config/listening-peers.json`. Desktop Settings shows the latest recorded sessions and exports them with the monthly Replay data.

Export creates a Ciel v1 JSON backup with the same dated `listening` buckets Android reads, including the optional per-session `history` field. Older builds ignore that field; current Android and Desktop builds retain it. When present, a top-level `undated` extension preserves older totals that cannot be placed in a calendar month. Android ignores that unknown extension and still imports the dated history. Import asks before replacing this computer's history.

## Supported imports

The seven supplied ZIPs are source-code snapshots, not exported listening backups. Their backup/history writers and schemas were reviewed individually; the table records the formats those sources can generate. Ciel Desktop recognizes the corresponding exported formats when they are selected directly or included in a supported ZIP backup. No runtime-generated backup samples were included in those source ZIPs.

| Supplied source archive | Source-generated history format | Import behavior |
|---|---|---|
| `Ciel-by-haze (1).zip` (canonical app) | Monthly Ciel Replay JSON and Drive gzip month files; transfer ZIPs can also contain `database/library.db` and service-history JSON | Imports dated monthly Replay or supported transfer archives. |
| `Ciel-by-Haze1.zip` | `ciel-transfer` ZIP with `manifest.json`, `database/library.db`, and optional `files/service_history_*.json` | Reads dated event/song rows and avoids double-counting service entries already mirrored into the database. |
| `Ciel-source (2).zip` | `Ciel_*.backup` ZIP with `ciel.db` and opaque `settings.preferences_pb` | Reads dated event/song rows and ignores opaque settings. |
| `Ciel-source (1).zip` | Room SQLite database with `playback_history` and related song metadata | Reads each dated play without inventing elapsed listening time. |
| `Ciel-by-haze.zip` | `library-cache.json` v1 with `playCounts` and `recentlyPlayed` | Keeps track names and lifetime counts as undated data. |
| `ciel-clean.zip` | Older Daze Replay `__legacy__` aggregate | Preserves aggregate counts as undated data. |
| `Ciel-source.zip` | `ciel.library` preference keys such as `count.*` and `recent.*` | Preserves lifetime counts and available track names as undated data. |

| Source data | Import handling |
|---|---|
| Ciel v1 JSON backup (`app: ciel`, `listening`) | Reads monthly Replay buckets, optional per-session history and safe typed settings. Credentials are not restored. |
| Ciel or Daze month JSON / gzip month files | Reads dated month buckets, including Drive `replay-<device>-YYYY-MM.json.gz` files. |
| Older Daze `__legacy__` Replay buckets | Preserves totals and plays in the undated section, without assigning a month. |
| `Ciel_*.backup` ZIP (`ciel.db` or `song.db`, `settings.preferences_pb`) | Reads each dated `event`/`song` row into session history; ignores opaque settings. |
| Ciel ZIPs (`ciel.db`, `app_database`, or `database/library.db` with `ciel-transfer` manifest) | Reads dated SQLite events into session history, or month-level play counts if event rows are absent. Transfer ZIP service-history rows already mirrored into the database are skipped. |
| Legacy ConvX / Metrolist `song.db` ZIPs | Reads dated `event`/`song` rows into session history when those tables and required columns exist. |
| Room SQLite `playback_history` databases | Reads dated plays and track metadata as individual history sessions. Track duration is not counted as listening time. Accepts direct `.db`/`.sqlite` files and ZIP backups. |
| `listening-profile-log.json` and `netease-listen-log.json` arrays | Reads `timestampMs` and measured `playedSec` into session history; does not copy user IDs, URIs, or other account fields. |
| `service_history_*.json` | Reads dated plays and safe track metadata into session history. It has no measured listening time, so imported play time remains unknown. |
| `library-cache.json` and legacy `ciel.library` preference counters | Keeps lifetime counts in the undated section; uses metadata from recently played, liked tracks, saved albums, and saved playlists when available. |

If an older source has only counts and no dates, Ciel keeps it out of monthly Replay statistics and does not invent per-session history. If a play record has a date but no elapsed time, Ciel keeps the dated session and track while leaving listening time at zero. Whole-track duration is never substituted for time listened. A SQLite `totalPlayTime` lifetime total is not assigned to a month unless the source contains dated event rows.

The Android export remains compatible with Android's JSON importer. Its `listening` field contains the shared monthly schema and optional session history; older Android readers skip unknown fields. Desktop-only undated data is an extra JSON field Android safely ignores. Google Drive month sync transfers dated Replay buckets, including session history. Browsers keep their own monthly buckets locally in IndexedDB; this does not sync automatically.
