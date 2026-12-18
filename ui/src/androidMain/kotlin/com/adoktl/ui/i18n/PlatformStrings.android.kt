package com.adoktl.ui.i18n

import android.content.Context
import android.content.res.Configuration
import com.adoktl.resources.I18nLocaleFolders
import com.adoktl.resources.ResourcePackManager
import com.adoktl.resources.ResourceSource
import java.util.Locale

object AndroidI18nBridge {
    @Volatile
    private var appContext: Context? = null

    fun configure(context: Context) {
        appContext = context.applicationContext
    }

    internal fun contextOrNull(): Context? = appContext
}

actual fun loadFullStringsForLanguage(resolvedLanguageCode: String): Map<String, String> {
    val folders = I18nLocaleFolders.foldersForLanguageTag(resolvedLanguageCode)

    // External `.adoktl.xz` override always takes highest priority if installed
    val state = ResourcePackManager.state.value
    if (state.hasExternalOverride || state.source == ResourceSource.EXTERNAL) {
        for (folder in folders) {
            val extMap = ResourcePackManager.loadI18nStrings(folder)
            if (extMap.isNotEmpty()) return extMap
        }
        return ResourcePackManager.loadI18nStrings("values")
    }

    // Read compiled strings from Android resources.arsc (supports XAPK language splits natively)
    val ctx = AndroidI18nBridge.contextOrNull()
    if (ctx != null) {
        val localizedCtx = createLocaleContext(ctx, resolvedLanguageCode)
        val res = localizedCtx.resources
        val pkg = localizedCtx.packageName
        val map = LinkedHashMap<String, String>(ALL_UI_STRING_KEYS.size)
        for (key in ALL_UI_STRING_KEYS) {
            val id = res.getIdentifier(key, "string", pkg)
            if (id != 0) {
                runCatching { res.getString(id) }.getOrNull()?.let { map[key] = it }
            }
        }
        if (map.isNotEmpty()) return map
    }

    // Fallback to i18n bundled inside `.adoktl.xz`
    for (folder in folders) {
        val loaded = ResourcePackManager.loadI18nStrings(folder)
        if (loaded.isNotEmpty()) return loaded
    }
    return ResourcePackManager.loadI18nStrings("values")
}

private fun createLocaleContext(ctx: Context, languageCode: String): Context {
    val norm = I18nLocaleFolders.normalizeLanguageTag(languageCode)
    val locale = when {
        norm.equals("zh-CN", ignoreCase = true) -> Locale.SIMPLIFIED_CHINESE
        norm.equals("en", ignoreCase = true) -> Locale.ENGLISH
        else -> Locale.forLanguageTag(norm)
    }
    val config = Configuration(ctx.resources.configuration)
    config.setLocale(locale)
    return ctx.createConfigurationContext(config)
}

private val ALL_UI_STRING_KEYS = listOf(
    "app_name", "app_title",
    "open_level", "open_level_subtitle", "welcome_subtitle", "recent_charts", "recent_charts_empty",
    "resource_badge_bundled", "resource_badge_external",
    "select_level_title", "choose_adofai_prompt", "pick_adofai_hint", "levels_found_count", "choose_another_file",
    "unknown_level", "open_another_level", "show_timeline", "hide_timeline", "collapse_timeline", "expand_timeline",
    "fullscreen", "exit_fullscreen",
    "state_preview", "state_playing", "state_paused", "state_finished", "state_dead",
    "fps_unit", "bpm_unit", "multi_planet_badge", "tile_counter", "preview_hint", "reset_camera",
    "judge_perfect", "judge_early_perfect", "judge_late_perfect", "judge_early", "judge_late",
    "judge_too_early", "judge_missed", "judge_fail", "judge_auto",
    "tap_or_space_to_start", "level_complete", "score_label", "max_combo_label",
    "loading_level", "load_failed", "preparing", "progress_label", "loading_tip",
    "stage_preparing", "stage_reading_file", "stage_inspecting_archive", "stage_extracting_zip",
    "stage_decompressing_ilytx", "stage_parsing_level", "stage_building_timeline",
    "stage_loading_music", "stage_loading_hitsounds", "stage_synthesizing_hitsounds",
    "stage_decoding_textures", "stage_uploading_textures", "stage_initializing_preview",
    "stage_ready", "stage_failed", "stage_waiting_texture_decision",
    "vram_warning_title", "vram_warning_body_intro", "vram_warning_mem_both",
    "vram_warning_mem_ram", "vram_warning_compress_tip", "vram_warning_cap_note",
    "vram_compress_continue", "vram_keep_original",
    "detail_no_audio", "detail_tiles", "detail_hits", "detail_images",
    "resize_timeline", "play", "pause", "stop_to_preview", "previous_tile", "next_tile",
    "mode_manual", "mode_auto", "follow_playhead", "zoom_out", "zoom_fit", "zoom_in",
    "lane_time", "lane_audio", "lane_flow", "lane_camera", "lane_track", "lane_fx",
    "apply", "section_general", "color_mode_label", "color_mode_system", "color_mode_light", "color_mode_dark",
    "dynamic_color_title", "dynamic_color_subtitle", "amoled_dark_title", "amoled_dark_subtitle",
    "theme_preset_label", "theme_preset_ocean", "theme_preset_sakura", "theme_preset_forest",
    "theme_preset_amber", "theme_preset_slate",
    "section_rendering", "renderer_backend", "renderer_auto", "renderer_opengl",
    "render_pipeline", "pipeline_sync", "pipeline_async", "target_framerate",
    "framerate_auto", "framerate_unlimited",
    "section_visual_trail", "planet_trail_title", "planet_trail_subtitle",
    "trail_sampling", "trail_sampling_bpm", "trail_sampling_fixed",
    "fps_hud_title", "fps_hud_subtitle",
    "section_audio_loading", "hitsounds_title", "hitsounds_subtitle",
    "ogg_compression_title", "ogg_compression_subtitle", "chart_loader", "loader_sync", "loader_async",
    "section_resources", "resource_status_title", "resource_status_external",
    "resource_status_bundled", "resource_status_missing", "resource_clear_override", "resource_clear_override_desc",
    "section_about", "version_title", "channel_stable", "channel_beta", "channel_alpha",
    "variant_full", "variant_base", "check_updates_title", "check_updates_idle_beta",
    "check_updates_idle_stable", "check_updates_checking", "check_updates_uptodate",
    "check_updates_available", "check_updates_open_release", "check_updates_failed",
    "zip_dialog_title", "zip_dialog_hint", "import_error_title", "zip_no_levels_error"
)
