# Customization inventory

Every stored setting in the Android phone and TV apps, which section a customization profile puts it in, and which settings never leave the device. Generated from `AppSettings.kt` and `TvSettings.kt` on 2026-12-15, then checked by hand; the schema task keeps it current.

**Profile** settings travel in customization profiles (file export/import and Ciel account sync; Drive backup is separate and still backs up the settings file as a whole). **Excluded** ones never do: secrets (tokens, keys, passwords, PINs), account and connection details that belong to one device or person (server addresses, usernames, folder grants), and internal state (onboarding, last screen, seen flags).

Platform, Type, Default and Range come from `CustomizationSchema`: Platform is where a profile applies the key, Range is the clamp applied on import. `DocMirrorTest` keeps these columns and the section counts equal to the schema. "UI" says where a person can change it now.

## Appearance (38)

| Key | Platform | Type | Default | Range / options | UI |
|---|---|---|---|---|---|
| `theme_mode` | phone, web | choice | `DARK` | SYSTEM, LIGHT, DARK | phone, web |
| `app_font` | phone | choice | `DEFAULT` | DEFAULT, LEGACY | phone |
| `hide_volume_bar` | phone | bool | `false` |  | phone |
| `hide_player_handle` | phone | bool | `false` |  | phone |
| `hide_status_bar_in_player` | phone | bool | `false` |  | phone |
| `hide_song_status` | phone | bool | `false` |  | phone |
| `square_video_thumbnails` | phone | bool | `false` |  | phone |
| `canvas_order` | phone | text | `COMMUNITY,APPLE,TIDAL,SPOTIFY` | up to 64 characters | elsewhere in app |
| `home_studio_button` | phone | bool | `true` |  | phone |
| `home_recognition_button` | phone | bool | `false` |  | phone |
| `search_popup` | phone | bool | `true` |  | phone |
| `reduce_dynamic_blur` | phone, TV | bool | `false` |  | phone, TV |
| `disable_blend_effects` | phone | bool | `false` |  | phone |
| `liquid_glass` | phone | bool | `true` |  | phone |
| `glass_performance` | phone | bool | `true` |  | phone |
| `glass_blur_dp` | phone | float | `4.0` | 0–40 | phone |
| `glass_lens_height` | phone | float | `0.5` | 0–1 | phone |
| `glass_lens_amount` | phone | float | `0.5` | 0–1 | phone |
| `glass_vibrancy` | phone | float | `1.0` | 0–3 | phone |
| `glass_surface_opacity` | phone | float | `0.4` | 0–1 | phone |
| `glass_highlight_opacity` | phone | float | `1.0` | 0–1 | phone |
| `glass_chromatic_aberration` | phone | bool | `true` |  | phone |
| `glass_depth_effect` | phone | bool | `true` |  | phone |
| `progressive_blur` | phone | bool | `false` |  | phone |
| `animated_canvas` | phone, TV, web | bool | `true` |  | phone, TV, web |
| `disable_artist_video` | phone | bool | `false` |  | phone |
| `canvas_over_cellular` | phone | bool | `false` |  | phone |
| `disable_spotify_canvas` | phone | bool | `false` |  | elsewhere in app |
| `spotify_canvas_auto_hide` | phone | bool | `true` |  | elsewhere in app |
| `full_bleed_artwork` | phone | bool | `true` |  | phone |
| `full_bleed_detail_artwork` | phone | bool | `false` |  | phone |
| `show_total_duration` | phone | bool | `false` |  | phone |
| `player_theme` | phone | choice | `DEFAULT` | DEFAULT, LEGACY, SIMPLE | phone |
| `tv_theme` | TV | choice | `dynamic_artwork` | dynamic_artwork, midnight, pure_black | TV |
| `tv_ui_scale` | TV | float | `1.0` | 0.8–1.4 | TV |
| `tv_liquid_glass` | TV | bool | `true` |  | TV |
| `tv_blur_intensity` | TV | float | `0.85` | 0–1 | TV |
| `tv_player_style` | TV | choice | `DEFAULT` | DEFAULT, AMOLED | TV |

## Layout (20)

| Key | Platform | Type | Default | Range / options | UI |
|---|---|---|---|---|---|
| `show_nerd_stats` | phone, TV, web | bool | `false` |  | phone, TV, web |
| `show_best_part` | phone | bool | `true` |  | phone |
| `show_listen_together_button` | phone | bool | `false` |  | phone |
| `show_queue_history` | phone | bool | `false` |  | phone |
| `swipe_to_play_next` | phone | bool | `false` |  | phone |
| `hide_recents` | phone | bool | `false` |  | phone |
| `hide_home_videos` | phone | bool | `false` |  | phone |
| `hide_top_picks` | phone | bool | `false` |  | phone |
| `home_speed_dial` | phone | bool | `false` |  | phone |
| `netease_features` | phone, TV | bool | `false` |  | phone, TV |
| `karaoke_feature` | phone | bool | `false` |  | phone |
| `hide_home_chips` | phone | bool | `false` |  | phone |
| `home_layout` | phone | text | `""` | up to 8000 characters | elsewhere in app |
| `hide_home_moods` | phone | bool | `false` |  | phone |
| `show_cache_folder` | phone | bool | `false` |  | phone |
| `local_music_sort` | phone | choice | `TITLE_ASC` | TITLE_ASC, TITLE_DESC, DATE_ADDED, DATE_MODIFIED | elsewhere in app |
| `downloaded_music_sort` | phone | choice | `TITLE_ASC` | TITLE_ASC, TITLE_DESC, DATE_ADDED, DATE_MODIFIED | elsewhere in app |
| `library_sort` | phone | choice | `DEFAULT` | DEFAULT, TITLE_ASC, TITLE_DESC | elsewhere in app |
| `local_music_view_type` | phone | choice | `LIST` | LIST, GRID | elsewhere in app |
| `downloaded_music_view_type` | phone | choice | `LIST` | LIST, GRID | elsewhere in app |

## Icons/motion (8)

| Key | Platform | Type | Default | Range / options | UI |
|---|---|---|---|---|---|
| `haptic_feedback_enabled` | phone | bool | `true` |  | phone |
| `automix_art_transition` | phone | bool | `false` |  | phone |
| `automix_mini_art_transition` | phone | bool | `false` |  | phone |
| `keep_screen_on` | phone | bool | `false` |  | phone |
| `reduce_animation` | phone, TV | bool | `false` |  | phone, TV |
| `high_performance_mode` | phone | bool | `false` |  | phone |
| `performance_refresh_rate` | phone | int | `120` | 50–240 | phone |
| `tv_refresh_rate` | TV | choice | `SYSTEM_AUTO` | SYSTEM_AUTO, SMOOTH_60, ULTRA_120 | TV |

## Audio (59)

| Key | Platform | Type | Default | Range / options | UI |
|---|---|---|---|---|---|
| `audio_quality_wifi` | phone | choice | `LOSSLESS` | LOW, MEDIUM, HIGH, LOSSLESS | phone |
| `audio_quality_cellular` | phone | choice | `LOSSLESS` | LOW, MEDIUM, HIGH, LOSSLESS | phone |
| `upgrade_length_slack_seconds` | phone | int | `2` | 0–10 | phone |
| `audio_quality_download` | phone | choice | `LOSSLESS` | STANDARD, HIGH, LOSSLESS | phone |
| `crossfade_seconds` | phone, TV, web | int | `0` | 0–12 | phone, TV, web |
| `smart_fade_enabled` | phone, TV | bool | `false` |  | phone, TV |
| `sleep_timer_fade_out` | phone | bool | `true` |  | phone |
| `automix_performance_mode` | phone | choice | `BALANCED` | EFFICIENT, BALANCED, PERFORMANCE | phone |
| `skip_silence` | phone, TV | bool | `false` |  | phone, TV |
| `output_pcm_mode` | phone | choice | `PCM_16` | PCM_16, FLOAT_32 | phone |
| `prefer_usb_dac` | phone, TV | bool | `false` |  | phone, TV |
| `bit_perfect_mode` | phone | choice | `OFF` | OFF, USB_DIRECT, DAP_EXCLUSIVE, USB_ANDROID | phone |
| `usb_allow_fixed_volume` | phone | bool | `false` |  | phone |
| `convert_for_limited_dac` | phone | bool | `false` |  | phone |
| `loudness_normalization` | phone, TV | bool | `true` |  | phone, TV |
| `loudness_off_on_speaker` | phone | bool | `true` |  | phone |
| `dolby_atmos` | phone | bool | `true` |  | phone |
| `direct_source_stream` | phone | bool | `false` |  | phone |
| `youtube_premium_audio` | phone, web | bool | `false` |  | elsewhere in app, web |
| `spatial_audio` | phone, TV | bool | `false` |  | phone, TV |
| `spatial_mode` | phone | choice | `Widen` | Widen, Crossfeed, Speakers | phone |
| `spatial_amount` | phone | float | `1.0` | 0–1 | phone |
| `spatial_crossfeed_cutoff` | phone | float | `700.0` | 300–2000 | phone |
| `spatial_crossfeed_feed` | phone | float | `4.5` | 1–15 | phone |
| `spatial_speaker_angle` | phone | float | `30.0` | 5–90 | phone |
| `audio_8d_enabled` | phone | bool | `false` |  | TV |
| `audio_8d_speed` | phone | float | `0.15` | 0.05–0.5 | phone |
| `audio_8d_depth` | phone | float | `0.85` | 0–1 | phone |
| `audio_reverb_enabled` | phone | bool | `false` |  | TV |
| `audio_reverb_mix` | phone | float | `0.5` | 0–1 | elsewhere in app |
| `audio_reverb_room_size` | phone | float | `0.55` | 0–1 | phone |
| `audio_reverb_damping` | phone | float | `0.45` | 0–1 | phone |
| `audio_reverb_wet` | phone | float | `0.6` | 0–1 | phone |
| `audio_reverb_dry` | phone | float | `1.0` | 0–1 | phone |
| `audio_reverb_width` | phone | float | `1.0` | 0–1 | phone |
| `audio_reverb_pre_delay` | phone | float | `12.0` | 0–150 | phone |
| `audio_reverb_low_cut` | phone | float | `180.0` | 10–2000 | phone |
| `equalizer_enabled` | phone, TV | bool | `false` |  | TV |
| `equalizer_mode` | phone | choice | `DYNAMIC` | DYNAMIC, MANUAL | phone |
| `equalizer_tone_x` | phone | int | `0` | -5–5 | phone |
| `equalizer_tone_y` | phone | int | `0` | -5–5 | phone |
| `equalizer_balance` | phone | float | `0.0` | -1–1 | elsewhere in app |
| `equalizer_bands` | phone, TV | float list | `[0.0,0.0,0.0,0.0,0.0,0.0,0.0]` | 7 values, -12–12 | phone, TV |
| `karaoke_vocal_level` | phone, web | float | `0.2` | 0–1 | phone, web |
| `karaoke_drums_level` | phone | float | `1.0` | 0–1 | phone |
| `karaoke_bass_level` | phone | float | `1.0` | 0–1 | phone |
| `karaoke_other_level` | phone | float | `1.0` | 0–1 | phone |
| `autoplay` | phone, TV, web | bool | `true` |  | TV, web |
| `auto_play_on_bluetooth_connection` | phone | bool | `false` |  | phone |
| `shuffle_enabled` | phone, web | bool | `false` |  | elsewhere in app, web |
| `repeat_mode` | phone, TV, web | int | `0` | 0–2 | TV, web |
| `stop_on_task_removed` | phone | bool | `true` |  | phone |
| `dont_repeat_suggestions` | phone | bool | `false` |  | phone |
| `prefer_music_only` | phone, web | bool | `false` |  | phone, web |
| `smart_version_alignment` | phone | bool | `true` |  | phone |
| `filter_non_music_audio` | phone | bool | `true` |  | phone |
| `discord_show_audio_quality` | phone | bool | `true` |  | elsewhere in app |
| `tv_sound_check` | TV | bool | `true` |  | TV |
| `tv_video_auto_1080p` | TV | bool | `true` |  | TV |

## Lyrics (10)

| Key | Platform | Type | Default | Range / options | UI |
|---|---|---|---|---|---|
| `hide_lyrics_preview` | phone | bool | `false` |  | phone |
| `lyrics_card_logo` | phone | bool | `true` |  | elsewhere in app |
| `lyrics_blur` | phone | bool | `true` |  | phone |
| `lyrics_offset_ms` | phone | int | `0` | -5000–5000 | elsewhere in app |
| `translation_language` | phone | text | `""` | up to 16 characters | elsewhere in app |
| `synced_lyrics` | phone, TV | bool | `true` |  | phone, TV |
| `lyrics_sources` | phone, TV, web | choice set | `["LRC_RED","BINI_LYRICS","BETTER_LYRICS","BETTER_LYRICS_PORTATO","LYRICS_PLUS","UNISON","YOUTUBE_TRANSCRIPT","YOUTUBE_MUSIC","KUGOU","NETEASE","LRCLIB","GENIUS"]` | LRC_RED, BINI_LYRICS, BETTER_LYRICS, BETTER_LYRICS_PORTATO, LYRICS_PLUS, UNISON, YOUTUBE_TRANSCRIPT, YOUTUBE_MUSIC, KUGOU, NETEASE, LRCLIB, GENIUS | phone, TV, web |
| `lyrics_source_order` | phone, TV, web | ordered choices | `["LRC_RED","BINI_LYRICS","BETTER_LYRICS","BETTER_LYRICS_PORTATO","LYRICS_PLUS","UNISON","YOUTUBE_TRANSCRIPT","YOUTUBE_MUSIC","KUGOU","NETEASE","LRCLIB","GENIUS"]` | LRC_RED, BINI_LYRICS, BETTER_LYRICS, BETTER_LYRICS_PORTATO, LYRICS_PLUS, UNISON, YOUTUBE_TRANSCRIPT, YOUTUBE_MUSIC, KUGOU, NETEASE, LRCLIB, GENIUS | phone, TV, web |
| `prioritize_syllable_sync` | phone, TV, web | bool | `false` |  | TV, web |
| `tv_lyrics_canvas` | TV | bool | `true` |  | TV |

## Signatures (2)

| Key | Platform | Type | Default | Range / options | UI |
|---|---|---|---|---|---|
| `signature_api_enabled` | phone, web | bool | `false` |  | phone, web |
| `signature_api_url` | phone, web | text | `""` | up to 500 characters, https only | phone, web |

## Advanced (30)

| Key | Platform | Type | Default | Range / options | UI |
|---|---|---|---|---|---|
| `wifi_only_downloads` | phone | bool | `true` |  | phone |
| `export_downloads` | phone | bool | `false` |  | phone |
| `sync_downloaded_playlists` | phone | bool | `false` |  | phone |
| `download_liked_songs` | phone | bool | `false` |  | phone |
| `audio_cache_limit_bytes` | phone | bytes | `536870912` | ≥ 536870912, 0 = unlimited | phone |
| `replay_genres` | phone | bool | `true` |  | phone |
| `lastfm_enabled` | phone | bool | `false` |  | elsewhere in app |
| `lastfm_scrobble_enabled` | phone | bool | `false` |  | elsewhere in app |
| `lastfm_now_playing` | phone | bool | `false` |  | elsewhere in app |
| `lastfm_primary_artist_only` | phone | bool | `false` |  | elsewhere in app |
| `scrobble_min_duration` | phone | int | `30` | 0–300 | elsewhere in app |
| `scrobble_delay_percent` | phone | float | `0.5` | 0.1–1 | elsewhere in app |
| `scrobble_delay_seconds` | phone | int | `180` | 30–600 | elsewhere in app |
| `listenbrainz_enabled` | phone | bool | `false` |  | elsewhere in app |
| `listenbrainz_primary_artist_only` | phone | bool | `false` |  | elsewhere in app |
| `resonance_enabled` | phone | bool | `false` |  | elsewhere in app |
| `resonance_primary_artist_only` | phone | bool | `false` |  | elsewhere in app |
| `resonance_threshold_percent` | phone | int | `45` | 10–100 | elsewhere in app |
| `discord_rpc_enabled` | phone, TV | bool | `true` |  | TV |
| `discord_use_details` | phone, web | bool | `false` |  | elsewhere in app, web |
| `discord_advanced_mode` | phone | bool | `false` |  | elsewhere in app |
| `discord_status` | phone, web | choice | `online` | online, idle, dnd | elsewhere in app, web |
| `discord_activity_type` | phone, web | choice | `listening` | playing, listening, watching, competing | elsewhere in app, web |
| `discord_activity_name` | phone, web | text | `""` | up to 128 characters | elsewhere in app, web |
| `discord_button_1_text` | phone, web | text | `""` | up to 32 characters | elsewhere in app, web |
| `discord_button_1_visible` | phone, web | bool | `true` |  | elsewhere in app, web |
| `discord_button_2_text` | phone, web | text | `""` | up to 32 characters | elsewhere in app, web |
| `discord_button_2_visible` | phone, web | bool | `true` |  | elsewhere in app, web |
| `tv_add_playlist_songs_to_library` | TV | bool | `true` |  | TV |
| `tv_add_favorite_songs_to_library` | TV | bool | `true` |  | TV |

## Sources and addons

Source choices live in `SourceRegistry` (its own store), not `AppSettings`. Profiles carry one switch per built-in source that can be turned off (`source_enabled.JIOSAAVN`, `source_enabled.NETEASE`): YouTube is always on, and the order of built-in sources is fixed by kind. Addon and module URLs are excluded, because an addon manifest URL can embed an access key.

## Excluded: secret (8)

`proxy_password`, `lastfm_session_key`, `lastfm_api_key`, `lastfm_secret`, `listenbrainz_token`, `resonance_api_key`, `spotify_spdc_token`, `tv_profile_pin_`

## Excluded: account/connection (device-bound) (20)

`local_music_folder_uri`, `webdav_url`, `webdav_username`, `smb_host`, `smb_share`, `smb_base_path`, `smb_username`, `proxy_enabled`, `proxy_protocol`, `proxy_host`, `proxy_port`, `proxy_username`, `lastfm_username`, `lastfm_endpoint`, `resonance_server`, `resonance_username`, `discord_username`, `discord_name`, `discord_avatar`, `tv_nickname`

## Excluded: internal state (14)

`audio_quality`, `equalizer_focused`, `onboarding_complete`, `legacy_mesh_gradient`, `last_player_screen`, `lyrics_sources_seen`, `detail_song_sorts`, `pinned_playlists`, `discord_info_dismissed`, `last_version_code`, `tv_font_family`, `tv_setup_version`, `tv_nav_layout`, `playback_speed` (stored, but no screen sets it)

## Web, desktop and extension

| Platform | Store | Settings | Profile mapping |
|---|---|---|---|
| Web app (and Electron desktop, which runs it) | `localStorage` `ciel:player` | shuffle, repeat, autoplay, volume, muted, crossfadeSec, automix, automixBars, showNerdStats, preferMusicOnly | shuffle_enabled, repeat_mode, autoplay, crossfade_seconds, show_nerd_stats, prefer_music_only; volume/muted/automix stay local |
| Web app | `ciel:theme`, `ciel:fs-theme`, `ciel:fs-panel` | theme, full-screen theme and panel | theme → theme_mode; the full-screen pair stays web-only |
| Web app | `ciel:lyrics` | lyric source order, disabled sources, preferSyllables | lyrics_source_order, lyrics_sources, prioritize_syllable_sync (web ids such as `lrc-red` map to `LRC_RED`; NetEase has no web provider and is skipped) |
| Web app | `ciel:video-quality`, `ciel:youtube-premium-audio`, `ciel:karaoke-level`, `ciel:original-version` | video quality, premium audio, karaoke level | youtube_premium_audio, karaoke_vocal_level; video quality stays web-only |
| Web app | `ciel:spotify`, `ciel:apple`, `ciel:signature`, `ciel:discord` stores | canvas, motion art, signatures, Discord presence | animated_canvas (sets both Spotify Canvas and Apple motion art), signature_api_enabled/url, discord_status, discord_activity_type, discord_use_details, discord_activity_name, discord_button_* ; tokens excluded; Discord's web-only "invisible" status stays local |
| Electron desktop | `ciel-desktop.json` | closeToTray | desktop-only, not in profiles |
| Browser extension | extension storage | Discord bridge on/off | none beyond the web app's discord_* keys |

The web editor lives under Settings → Account & Integrations → Customization: export and import a file, reset a section or everything, and sync with the Ciel account (the phone's rule: the account's copy wins on the first sync, local edits are pushed with the other devices' keys kept). Reduce motion is not a web setting: the web app follows the system's `prefers-reduced-motion`.

## Donor-only options

Settings that exist only in the donor archives were reviewed and are not part of profiles: the `Ciel-source (2).zip` configurable glass renderer (Phase 4 kept the canonical glass, whose tuning is listed above), and the `Ciel-by-haze.zip` adaptive-mix options (PolyForm Shield, never imported).
