# Platform parity

Android and TV live in this repository. The web player, browser extension and
Electron desktop app live in [Ciel-Desktop](https://github.com/diimhaze/Ciel-Desktop).

| Feature | Web / desktop | Android / TV |
| --- | --- | --- |
| Onboarding | Name, connection, downloads, playback, app lock, content, appearance and backup import. Saved data is prefilled. | Native onboarding, with remote navigation on TV. |
| Guest library | Local likes, follows, albums and playlists. | Device library, with native storage. |
| Radio and Replay | Listening-history radio and Replay from locally recorded or imported history. | Native listening history and radio. |
| Playlist Studio | Search, edit, lock, refill and save a private playlist. | Native Studio with additional catalogue providers. |
| Audio effects | Web Audio equalizer, spatial crossfeed, 8D and reverb. Windows supports WASAPI exclusive output. | Native audio processing and TV controls. |
| Motion background | Optional in Appearance, off by default and suppressed for reduced motion. | The app-wide motion background setting is intentionally absent. |
| NetEase | Electron supports anonymous search, playback and downloads when a stream is available. Browser access and account functions are unavailable. | Native provider and account integration. |
| Connected devices | Electron supports direct LAN pairing, playback control and opt-in local-library sync. | Native pairing and remote control. |
| App lock | Local PIN gate with retry delays. Browser storage can be modified by the device owner. | Device credential and biometrics, with account lock support. |
| Updates | Electron follows stable or opted-in nightly releases. The hosted web app updates on deployment. | Phone and TV use signed APKs and the selected update channel. |

Platform-specific actions appear where they can work. Direct LAN pairing needs
a reachable local network. Cross-network Link relay and downloaded-file sync
are not implemented on desktop. Browser APIs cannot provide Windows exclusive
audio, OS biometrics or system-tray controls.
