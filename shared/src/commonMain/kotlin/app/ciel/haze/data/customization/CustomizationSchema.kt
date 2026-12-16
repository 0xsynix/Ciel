package app.ciel.haze.data.customization

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/** Where a setting is edited; each has its own reset. */
enum class Section { Appearance, Layout, IconsMotion, Audio, Lyrics, Signatures, Sources, Advanced }

/**
 * Where a setting exists. A profile carries every key; each app applies its own.
 */
enum class Platform { Phone, Tv, Web }

/** What a value may be. Bounds are the clamps the apps apply (see docs/CUSTOMIZATION.md). */
sealed interface Kind {
    data object Bool : Kind
    data class IntIn(val min: Int, val max: Int) : Kind
    data class FloatIn(val min: Float, val max: Float) : Kind
    /** Bytes, at least [min]; 0 means unlimited when [zeroAllowed]. */
    data class LongMin(val min: Long, val zeroAllowed: Boolean) : Kind
    data class Choice(val options: List<String>) : Kind
    data class Text(val maxLength: Int, val httpsOnly: Boolean = false) : Kind
    data class FloatList(val size: Int, val min: Float, val max: Float) : Kind
    /** Options in an order the listener chose; [set] means order carries no meaning. */
    data class ChoiceList(val options: List<String>, val set: Boolean) : Kind
}

/** One customizable setting. [key] is the SharedPreferences key the Android apps already use. */
data class Field(
    val key: String,
    val section: Section,
    val kind: Kind,
    val default: JsonElement,
    val platforms: Set<Platform>,
)

/**
 * Every setting a customization profile carries: the `profile` rows of
 * docs/CUSTOMIZATION.md (InventoryCoverageTest keeps the two equal), plus the
 * built-in sources. Secrets, account details and internal state are absent on
 * purpose, so no profile can carry them.
 */
object CustomizationSchema {
    const val VERSION = 1

    private val PHONE = setOf(Platform.Phone)
    private val PHONE_TV = setOf(Platform.Phone, Platform.Tv)
    private val PHONE_WEB = setOf(Platform.Phone, Platform.Web)
    private val TV = setOf(Platform.Tv)

    private val AUDIO_QUALITY = listOf("LOW", "MEDIUM", "HIGH", "LOSSLESS")
    private val LOCAL_SORT = listOf("TITLE_ASC", "TITLE_DESC", "DATE_ADDED", "DATE_MODIFIED")
    private val VIEW = listOf("LIST", "GRID")
    /**
     * Built-in sources that can be switched off. YouTube is always on, the order is
     * fixed by kind, and addons and modules are excluded (their URLs can embed keys).
     */
    val SOURCE_KINDS = listOf("JIOSAAVN", "NETEASE")
    val LYRICS_SOURCES = listOf(
        // LyricsSource.offered: the hidden SIMP_MUSIC and MEGALOBIZ are never offered.
        "LRC_RED", "BINI_LYRICS", "BETTER_LYRICS", "BETTER_LYRICS_PORTATO", "LYRICS_PLUS", "UNISON",
        "YOUTUBE_TRANSCRIPT", "YOUTUBE_MUSIC", "KUGOU", "NETEASE", "LRCLIB", "GENIUS",
    )

    private val list = mutableListOf<Field>()
    private fun bool(key: String, s: Section, default: Boolean, p: Set<Platform> = PHONE) { list += Field(key, s, Kind.Bool, JsonPrimitive(default), p) }
    private fun int(key: String, s: Section, default: Int, min: Int, max: Int, p: Set<Platform> = PHONE) { list += Field(key, s, Kind.IntIn(min, max), JsonPrimitive(default), p) }
    private fun float(key: String, s: Section, default: Float, min: Float, max: Float, p: Set<Platform> = PHONE) { list += Field(key, s, Kind.FloatIn(min, max), JsonPrimitive(default), p) }
    private fun choice(key: String, s: Section, default: String, options: List<String>, p: Set<Platform> = PHONE) { list += Field(key, s, Kind.Choice(options), JsonPrimitive(default), p) }
    private fun text(key: String, s: Section, default: String, max: Int, p: Set<Platform> = PHONE, https: Boolean = false) { list += Field(key, s, Kind.Text(max, https), JsonPrimitive(default), p) }

    init {
        val ap = Section.Appearance; val la = Section.Layout; val mo = Section.IconsMotion; val au = Section.Audio
        val ly = Section.Lyrics; val si = Section.Signatures; val so = Section.Sources; val ad = Section.Advanced

        // Appearance
        choice("theme_mode", ap, "DARK", listOf("SYSTEM", "LIGHT", "DARK"), PHONE_WEB)
        choice("app_font", ap, "DEFAULT", listOf("DEFAULT", "LEGACY"))
        choice("player_theme", ap, "DEFAULT", listOf("DEFAULT", "LEGACY", "SIMPLE"))
        listOf("hide_volume_bar", "hide_player_handle", "hide_status_bar_in_player", "hide_song_status", "square_video_thumbnails",
            "disable_blend_effects", "progressive_blur", "disable_artist_video",
            "canvas_over_cellular", "disable_spotify_canvas", "full_bleed_detail_artwork", "show_total_duration",
        ).forEach { bool(it, ap, false) }
        text("canvas_order", ap, "COMMUNITY,APPLE,TIDAL,SPOTIFY", 64)
        bool("home_studio_button", ap, true); bool("home_recognition_button", ap, false)
        bool("search_popup", ap, true)
        bool("reduce_dynamic_blur", ap, false, PHONE_TV)
        bool("liquid_glass", ap, true); bool("glass_performance", ap, true)
        bool("glass_chromatic_aberration", ap, true); bool("glass_depth_effect", ap, true)
        bool("animated_canvas", ap, true, PHONE_WEB); bool("spotify_canvas_auto_hide", ap, true); bool("full_bleed_artwork", ap, true)
        float("glass_blur_dp", ap, 4f, 0f, 40f); float("glass_lens_height", ap, 0.5f, 0f, 1f); float("glass_lens_amount", ap, 0.5f, 0f, 1f)
        float("glass_vibrancy", ap, 1f, 0f, 3f); float("glass_surface_opacity", ap, 0.4f, 0f, 1f); float("glass_highlight_opacity", ap, 1f, 0f, 1f)
        choice("tv_theme", ap, "dynamic_artwork", listOf("dynamic_artwork", "midnight", "pure_black"), TV)
        float("tv_ui_scale", ap, 1f, 0.8f, 1.4f, TV)
        bool("tv_liquid_glass", ap, true, TV)
        float("tv_blur_intensity", ap, 0.85f, 0f, 1f, TV)
        choice("tv_player_style", ap, "DEFAULT", listOf("DEFAULT", "AMOLED"), TV)

        // Layout
        listOf("show_nerd_stats", "show_listen_together_button", "show_queue_history", "swipe_to_play_next", "hide_recents",
            "hide_home_videos", "hide_top_picks", "home_speed_dial", "netease_features", "karaoke_feature", "hide_home_chips",
            "hide_home_moods", "show_cache_folder",
        ).forEach { bool(it, la, false, if (it == "show_nerd_stats") PHONE_WEB else PHONE) }
        bool("show_best_part", la, true)
        text("home_layout", la, "", 8_000)
        choice("local_music_sort", la, "TITLE_ASC", LOCAL_SORT); choice("downloaded_music_sort", la, "TITLE_ASC", LOCAL_SORT)
        choice("library_sort", la, "DEFAULT", listOf("DEFAULT", "TITLE_ASC", "TITLE_DESC"))
        choice("local_music_view_type", la, "LIST", VIEW); choice("downloaded_music_view_type", la, "LIST", VIEW)

        // Icons and motion
        bool("reduce_animation", mo, false, PHONE_TV)
        bool("haptic_feedback_enabled", mo, true); bool("keep_screen_on", mo, false); bool("high_performance_mode", mo, false)
        bool("automix_art_transition", mo, false); bool("automix_mini_art_transition", mo, false)
        int("performance_refresh_rate", mo, 120, 50, 240)
        choice("tv_refresh_rate", mo, "SYSTEM_AUTO", listOf("SYSTEM_AUTO", "SMOOTH_60", "ULTRA_120"), TV)

        // Audio and playback
        choice("audio_quality_wifi", au, "LOSSLESS", AUDIO_QUALITY); choice("audio_quality_cellular", au, "LOSSLESS", AUDIO_QUALITY)
        choice("audio_quality_download", au, "LOSSLESS", listOf("STANDARD", "HIGH", "LOSSLESS"))
        int("upgrade_length_slack_seconds", au, 2, 0, 10)
        int("crossfade_seconds", au, 0, 0, 12, PHONE_WEB)
        listOf("smart_fade_enabled", "skip_silence", "prefer_usb_dac", "usb_allow_fixed_volume", "convert_for_limited_dac",
            "direct_source_stream", "spatial_audio", "audio_8d_enabled", "audio_reverb_enabled", "equalizer_enabled",
            "auto_play_on_bluetooth_connection", "dont_repeat_suggestions",
        ).forEach { bool(it, au, false) }
        bool("shuffle_enabled", au, false, PHONE_WEB); bool("prefer_music_only", au, false, PHONE_WEB)
        bool("youtube_premium_audio", au, false, PHONE_WEB)
        listOf("sleep_timer_fade_out", "loudness_normalization", "loudness_off_on_speaker", "dolby_atmos", "stop_on_task_removed",
            "smart_version_alignment", "filter_non_music_audio", "discord_show_audio_quality",
        ).forEach { bool(it, au, true) }
        bool("autoplay", au, true, PHONE_WEB)
        int("repeat_mode", au, 0, 0, 2, PHONE_WEB)
        choice("automix_performance_mode", au, "BALANCED", listOf("EFFICIENT", "BALANCED", "PERFORMANCE"))
        choice("output_pcm_mode", au, "PCM_16", listOf("PCM_16", "FLOAT_32"))
        choice("bit_perfect_mode", au, "OFF", listOf("OFF", "USB_DIRECT", "DAP_EXCLUSIVE", "USB_ANDROID"))
        choice("spatial_mode", au, "Widen", listOf("Widen", "Crossfeed", "Speakers"))
        float("spatial_amount", au, 1f, 0f, 1f); float("spatial_crossfeed_cutoff", au, 700f, 300f, 2000f)
        float("spatial_crossfeed_feed", au, 4.5f, 1f, 15f); float("spatial_speaker_angle", au, 30f, 5f, 90f)
        float("audio_8d_speed", au, 0.15f, 0.05f, 0.5f); float("audio_8d_depth", au, 0.85f, 0f, 1f)
        float("audio_reverb_mix", au, 0.5f, 0f, 1f); float("audio_reverb_room_size", au, 0.55f, 0f, 1f)
        float("audio_reverb_damping", au, 0.45f, 0f, 1f); float("audio_reverb_wet", au, 0.6f, 0f, 1f)
        float("audio_reverb_dry", au, 1f, 0f, 1f); float("audio_reverb_width", au, 1f, 0f, 1f)
        float("audio_reverb_pre_delay", au, 12f, 0f, 150f); float("audio_reverb_low_cut", au, 180f, 10f, 2000f)
        choice("equalizer_mode", au, "DYNAMIC", listOf("DYNAMIC", "MANUAL"))
        int("equalizer_tone_x", au, 0, -5, 5); int("equalizer_tone_y", au, 0, -5, 5)
        float("equalizer_balance", au, 0f, -1f, 1f)
        list += Field("equalizer_bands", au, Kind.FloatList(7, -12f, 12f), JsonArray(List(7) { JsonPrimitive(0f) }), PHONE)
        float("karaoke_vocal_level", au, 0.2f, 0f, 1f, PHONE_WEB); float("karaoke_drums_level", au, 1f, 0f, 1f)
        float("karaoke_bass_level", au, 1f, 0f, 1f); float("karaoke_other_level", au, 1f, 0f, 1f)
        bool("tv_sound_check", au, true, TV); bool("tv_video_auto_1080p", au, true, TV)

        // Lyrics
        bool("synced_lyrics", ly, true); bool("lyrics_blur", ly, true); bool("lyrics_card_logo", ly, true)
        bool("hide_lyrics_preview", ly, false); bool("prioritize_syllable_sync", ly, false, PHONE_WEB)
        int("lyrics_offset_ms", ly, 0, -5_000, 5_000)
        text("translation_language", ly, "", 16)
        list += Field("lyrics_sources", ly, Kind.ChoiceList(LYRICS_SOURCES, set = true), JsonArray(LYRICS_SOURCES.map(::JsonPrimitive)), PHONE_WEB)
        list += Field("lyrics_source_order", ly, Kind.ChoiceList(LYRICS_SOURCES, set = false), JsonArray(LYRICS_SOURCES.map(::JsonPrimitive)), PHONE_WEB)
        bool("tv_lyrics_canvas", ly, true, TV)

        // Signatures
        bool("signature_api_enabled", si, false, PHONE_WEB)
        text("signature_api_url", si, "", 500, PHONE_WEB, https = true)

        // Sources (SourceRegistry's own store): switches only, both off until chosen
        SOURCE_KINDS.forEach { bool("source_enabled.$it", so, false) }

        // Advanced: downloads, cache, scrobbling, Discord, library
        bool("wifi_only_downloads", ad, true); bool("export_downloads", ad, false); bool("sync_downloaded_playlists", ad, false)
        bool("download_liked_songs", ad, false); bool("replay_genres", ad, true)
        list += Field("audio_cache_limit_bytes", ad, Kind.LongMin(512L * 1024 * 1024, zeroAllowed = true), JsonPrimitive(512L * 1024 * 1024), PHONE)
        listOf("lastfm_enabled", "lastfm_scrobble_enabled", "lastfm_now_playing", "lastfm_primary_artist_only", "listenbrainz_enabled",
            "listenbrainz_primary_artist_only", "resonance_enabled", "resonance_primary_artist_only", "discord_advanced_mode",
        ).forEach { bool(it, ad, false) }
        bool("discord_use_details", ad, false, PHONE_WEB)
        int("scrobble_min_duration", ad, 30, 0, 300); float("scrobble_delay_percent", ad, 0.5f, 0.1f, 1f)
        int("scrobble_delay_seconds", ad, 180, 30, 600); int("resonance_threshold_percent", ad, 45, 10, 100)
        bool("discord_rpc_enabled", ad, true)
        choice("discord_status", ad, "online", listOf("online", "idle", "dnd"), PHONE_WEB)
        choice("discord_activity_type", ad, "listening", listOf("playing", "listening", "watching", "competing"), PHONE_WEB)
        text("discord_activity_name", ad, "", 128, PHONE_WEB); text("discord_button_1_text", ad, "", 32, PHONE_WEB); text("discord_button_2_text", ad, "", 32, PHONE_WEB)
        bool("discord_button_1_visible", ad, true, PHONE_WEB); bool("discord_button_2_visible", ad, true, PHONE_WEB)
        bool("tv_add_playlist_songs_to_library", ad, true, TV); bool("tv_add_favorite_songs_to_library", ad, true, TV)
    }

    /**
     * Shared settings the TV app can also change (its screens call their setters;
     * CustomizationUiCoverageTest checks that). The rest of the phone's stay off TV.
     */
    private val ALSO_ON_TV = setOf(
        "animated_canvas", "show_nerd_stats", "netease_features", "crossfade_seconds", "smart_fade_enabled", "skip_silence",
        "prefer_usb_dac", "spatial_audio", "equalizer_enabled", "equalizer_bands", "loudness_normalization", "autoplay",
        "repeat_mode", "synced_lyrics", "prioritize_syllable_sync", "lyrics_sources", "lyrics_source_order", "discord_rpc_enabled",
    )

    val fields: List<Field> = list.map { if (it.key in ALSO_ON_TV) it.copy(platforms = it.platforms + Platform.Tv) else it }
    private val byKey = fields.associateBy { it.key }

    fun field(key: String): Field? = byKey[key]
    fun section(s: Section): List<Field> = fields.filter { it.section == s }
}
