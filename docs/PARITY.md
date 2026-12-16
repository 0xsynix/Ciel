# Feature parity

Checked on 2026-12-16 against the phone app, TV app, apps/web/desktop app and the two
donor snapshots the user named (`glass_symbols` for SF Symbols and screens,
`additional_snapshot/ciel-main`, "cielsource"). "Gap" means the feature exists
somewhere and is missing here.

| Feature | Phone | TV | Web / desktop | Source of the gap |
|---|---|---|---|---|
| SF Symbols for every glyph | Done (shared `Glyphs` table, filled with SF Symbols at startup) | Done (same table) | Own SVGs (desktop excluded by request) | glass_symbols |
| SF bounce on selection and touch | Tab bar, settings rows, player favorite/shuffle/repeat | Shares the phone tab and row code where TV uses it | CSS bounce on favorite | glass_symbols |
| Glass popups | Every dialog and sheet: blur behind the window plus glass tint and rim | Every TV dialog | CSS glass | request |
| Launch splash | Ported from cielsource | Ported from cielsource | None | cielsource |
| ciel.party links open the app | App Links for invites, songs, albums, playlists, artists | Same | Shares ciel.party links | cielsource / request |
| Signed-out Radio | Stations from this device's most played songs | Gap | Gap | request |
| Library writes without sign-in | Done: likes, playlists, saved albums/playlists and followed artists kept on the device and shown in Library | Likes and follows: done | Gap | request |
| Explore, Search, Library screens in the glass_symbols design | Gap | Gap | n/a | glass_symbols |
| Replay cards inside Library | Done: the Replay card row leads Library | Gap | Gap | request |
| Device pairing by QR or code, remote control, download sync, cross-network relay | Pairing (QR, code, LAN discovery), remote play/pause/skip and the link.ciel.party relay, library sync (additive; downloads fetched by each device's own downloader): done | Pairing screen, remote control and library sharing: done | Gap | cielsource |
| Audio Lab (8D, spatial, reverb) | Done | Spatial switch only | Unsupported: no DSP path | existing |
| NetEase account and source | Done | Done | Unsupported | existing |
| Liquid glass bars | Done | Gap: TV draws its own surfaces | CSS | existing |
