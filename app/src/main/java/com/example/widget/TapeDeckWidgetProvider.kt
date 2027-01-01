package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews
import androidx.media3.common.Player
import com.example.MainActivity
import com.example.R
import com.example.playback.TapeDeckPlaybackService

/**
 * Compact cassette-themed home screen widget for TapeDeck playback controls.
 * Displays the active tape shell color, title, artist, playback status, and
 * direct Previous / Play-Pause / Next controls wired to [TapeDeckPlaybackService].
 */
class TapeDeckWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        TapeDeckWidgetUpdater.updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        TapeDeckWidgetUpdater.updateAll(context)
    }
}

data class WidgetSnapshot(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val accentColorArgb: Int,
    val hasTrack: Boolean,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

object TapeDeckWidgetUpdater {
    const val ACTION_PLAY_PAUSE = "com.example.action.WIDGET_PLAY_PAUSE"
    const val ACTION_NEXT = "com.example.action.WIDGET_NEXT"
    const val ACTION_PREV = "com.example.action.WIDGET_PREV"

    const val EXTRA_CASSETTE_COLOR_HEX = "com.example.extra.CASSETTE_COLOR_HEX"

    private const val PREFS_NAME = "tapedeck_widget_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_IS_PLAYING = "is_playing"
    private const val KEY_ACCENT_COLOR = "accent_color"
    private const val KEY_HAS_TRACK = "has_track"
    private const val KEY_POSITION_MS = "position_ms"
    private const val KEY_DURATION_MS = "duration_ms"

    private const val DEFAULT_ACCENT_COLOR = 0xFFE88D4F.toInt()

    fun hasLargeWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, TapeDeckLargeWidgetProvider::class.java)
        return manager.getAppWidgetIds(component).isNotEmpty()
    }

    fun updateFromPlayer(context: Context, player: Player) {
        val currentItem = player.currentMediaItem
        val meta = currentItem?.mediaMetadata
        val rawTitle = meta?.title?.toString()?.trim().orEmpty()
        val rawArtist = meta?.artist?.toString()?.trim().orEmpty()
        val colorHex = meta?.extras?.getLong(EXTRA_CASSETTE_COLOR_HEX, 0L) ?: 0L
        val resolvedColor = if (colorHex != 0L) colorHex.toInt() else DEFAULT_ACCENT_COLOR
        val hasTrack = currentItem != null && rawTitle.isNotEmpty()
        val dur = if (hasTrack && player.duration > 0L) player.duration else 0L
        val pos = if (hasTrack) player.currentPosition.coerceAtLeast(0L) else 0L

        val snapshot = WidgetSnapshot(
            title = if (hasTrack) rawTitle else context.getString(R.string.widget_empty_title),
            artist = if (hasTrack) {
                rawArtist.ifEmpty { context.getString(R.string.app_name) }
            } else {
                context.getString(R.string.widget_empty_subtitle)
            },
            isPlaying = hasTrack && player.isPlaying,
            accentColorArgb = resolvedColor,
            hasTrack = hasTrack,
            positionMs = if (dur > 0L) pos.coerceAtMost(dur) else pos,
            durationMs = dur
        )
        saveSnapshot(context, snapshot)
        updateAll(context, snapshot)
    }

    fun updateFromTrack(
        context: Context,
        title: String,
        artist: String,
        cassetteColorHex: Long,
        isPlaying: Boolean,
        positionMs: Long = 0L,
        durationMs: Long = 0L
    ) {
        val snapshot = WidgetSnapshot(
            title = title.ifBlank { context.getString(R.string.widget_empty_title) },
            artist = artist.ifBlank { context.getString(R.string.app_name) },
            isPlaying = isPlaying,
            accentColorArgb = cassetteColorHex.toInt(),
            hasTrack = true,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L)
        )
        saveSnapshot(context, snapshot)
        updateAll(context, snapshot)
    }

    fun updateEmpty(context: Context) {
        val snapshot = WidgetSnapshot(
            title = context.getString(R.string.widget_empty_title),
            artist = context.getString(R.string.widget_empty_subtitle),
            isPlaying = false,
            accentColorArgb = DEFAULT_ACCENT_COLOR,
            hasTrack = false,
            positionMs = 0L,
            durationMs = 0L
        )
        saveSnapshot(context, snapshot)
        updateAll(context, snapshot)
    }

    fun updateAll(context: Context, snapshot: WidgetSnapshot = loadSnapshot(context)) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val compactIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, TapeDeckWidgetProvider::class.java)
        )
        if (compactIds.isNotEmpty()) {
            updateWidgets(context, appWidgetManager, compactIds, snapshot)
        }
        val largeIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, TapeDeckLargeWidgetProvider::class.java)
        )
        if (largeIds.isNotEmpty()) {
            updateLargeWidgets(context, appWidgetManager, largeIds, snapshot)
        }
    }

    internal fun updateWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        snapshot: WidgetSnapshot = loadSnapshot(context)
    ) {
        val views = buildCompactRemoteViews(context, snapshot)
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, views)
        }
    }

    internal fun updateLargeWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        snapshot: WidgetSnapshot = loadSnapshot(context)
    ) {
        val views = buildLargeRemoteViews(context, snapshot)
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, views)
        }
    }

    private fun buildCompactRemoteViews(context: Context, snapshot: WidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_tape_deck)
        val accent = snapshot.accentColorArgb or 0xFF000000.toInt()
        val readableStatusColor = ensureReadableOnDark(accent)
        val iconOnAccent = if (isLightColor(accent)) 0xFF111318.toInt() else 0xFFFFFFFF.toInt()

        val statusText = resolveStatusText(context, snapshot)

        views.setTextViewText(R.id.widget_status_label, statusText)
        views.setTextColor(R.id.widget_status_label, readableStatusColor)
        views.setInt(
            R.id.widget_led_dot,
            "setColorFilter",
            if (snapshot.isPlaying) readableStatusColor else 0xFF474E5D.toInt()
        )
        views.setTextViewText(R.id.widget_title, snapshot.title)
        views.setTextViewText(R.id.widget_subtitle, snapshot.artist)

        views.setInt(R.id.widget_cassette_bg_tint, "setColorFilter", accent)
        views.setImageViewResource(
            R.id.widget_play_key_bg,
            if (snapshot.isPlaying) R.drawable.widget_piano_play_active_bg else R.drawable.widget_piano_play_cream_bg
        )
        views.setImageViewResource(
            R.id.widget_btn_play_pause,
            if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )
        views.setInt(
            R.id.widget_btn_play_pause,
            "setColorFilter",
            if (snapshot.isPlaying) 0xFFF5F2EA.toInt() else 0xFF14161B.toInt()
        )

        val openAppPendingIntent = createOpenAppPendingIntent(context)
        views.setOnClickPendingIntent(R.id.widget_cassette_container, openAppPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_info_container, openAppPendingIntent)

        views.setOnClickPendingIntent(
            R.id.widget_btn_prev,
            createServiceActionPendingIntent(context, ACTION_PREV, requestCode = 101)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_play_pause,
            createServiceActionPendingIntent(context, ACTION_PLAY_PAUSE, requestCode = 102)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_next,
            createServiceActionPendingIntent(context, ACTION_NEXT, requestCode = 103)
        )

        return views
    }

    private fun buildLargeRemoteViews(context: Context, snapshot: WidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_tape_deck_large)
        val accent = snapshot.accentColorArgb or 0xFF000000.toInt()
        val readableStatusColor = ensureReadableOnDark(accent)
        val progress = snapshot.progressFraction

        views.setTextViewText(R.id.widget_large_status_label, resolveStatusText(context, snapshot))
        views.setTextColor(
            R.id.widget_large_status_label,
            if (snapshot.isPlaying) readableStatusColor else 0xFFB8BFCC.toInt()
        )
        views.setInt(
            R.id.widget_large_led_dot,
            "setColorFilter",
            if (snapshot.isPlaying) readableStatusColor else 0xFF474E5D.toInt()
        )
        views.setTextViewText(
            R.id.widget_large_time_label,
            "${formatTime(snapshot.positionMs)} / ${formatTime(snapshot.durationMs)}"
        )

        // Differential reel angles based on elapsed time and spool radii (fuller spool turns slower)
        val sec = snapshot.positionMs / 1000f
        val leftRadiusRatio = 0.37f - 0.16f * progress
        val rightRadiusRatio = 0.21f + 0.16f * progress
        val leftAngleDeg = (-(sec * 92f * (0.29f / leftRadiusRatio)) % 360f + 360f) % 360f
        val rightAngleDeg = (-(sec * 92f * (0.29f / rightRadiusRatio)) % 360f + 360f) % 360f

        views.setImageViewBitmap(
            R.id.widget_large_cassette_window,
            CassetteWidgetRenderer.renderMiniCassettePlayerBitmap(
                title = snapshot.title,
                artist = snapshot.artist,
                accentArgb = accent,
                progress = progress,
                leftAngleDeg = leftAngleDeg,
                rightAngleDeg = rightAngleDeg
            )
        )
        views.setImageViewBitmap(
            R.id.widget_large_progress_bar,
            CassetteWidgetRenderer.renderProgressBarBitmap(
                accentArgb = accent,
                progress = progress
            )
        )

        views.setImageViewResource(
            R.id.widget_large_play_key_bg,
            if (snapshot.isPlaying) R.drawable.widget_piano_play_active_bg else R.drawable.widget_piano_play_cream_bg
        )
        views.setImageViewResource(
            R.id.widget_large_btn_play_pause,
            if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )
        views.setInt(
            R.id.widget_large_btn_play_pause,
            "setColorFilter",
            if (snapshot.isPlaying) 0xFFF5F2EA.toInt() else 0xFF14161B.toInt()
        )

        val openAppPendingIntent = createOpenAppPendingIntent(context)
        views.setOnClickPendingIntent(R.id.widget_large_cassette_window, openAppPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_large_info_container, openAppPendingIntent)

        views.setOnClickPendingIntent(
            R.id.widget_large_btn_prev,
            createServiceActionPendingIntent(context, ACTION_PREV, requestCode = 201)
        )
        views.setOnClickPendingIntent(
            R.id.widget_large_btn_play_pause,
            createServiceActionPendingIntent(context, ACTION_PLAY_PAUSE, requestCode = 202)
        )
        views.setOnClickPendingIntent(
            R.id.widget_large_btn_next,
            createServiceActionPendingIntent(context, ACTION_NEXT, requestCode = 203)
        )

        return views
    }

    private fun resolveStatusText(context: Context, snapshot: WidgetSnapshot): String = when {
        snapshot.isPlaying -> context.getString(R.string.widget_status_playing)
        snapshot.hasTrack -> context.getString(R.string.widget_status_paused)
        else -> context.getString(R.string.widget_status_ready)
    }

    private fun createOpenAppPendingIntent(context: Context): PendingIntent {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createServiceActionPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, TapeDeckPlaybackService::class.java).apply {
            this.action = action
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(context, requestCode, intent, flags)
        } else {
            PendingIntent.getService(context, requestCode, intent, flags)
        }
    }

    private fun saveSnapshot(context: Context, snapshot: WidgetSnapshot) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_TITLE, snapshot.title)
            .putString(KEY_ARTIST, snapshot.artist)
            .putBoolean(KEY_IS_PLAYING, snapshot.isPlaying)
            .putInt(KEY_ACCENT_COLOR, snapshot.accentColorArgb)
            .putBoolean(KEY_HAS_TRACK, snapshot.hasTrack)
            .putLong(KEY_POSITION_MS, snapshot.positionMs)
            .putLong(KEY_DURATION_MS, snapshot.durationMs)
            .apply()
    }

    private fun loadSnapshot(context: Context): WidgetSnapshot {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hasTrack = prefs.getBoolean(KEY_HAS_TRACK, false)
        return WidgetSnapshot(
            title = prefs.getString(KEY_TITLE, null)
                ?: context.getString(R.string.widget_empty_title),
            artist = prefs.getString(KEY_ARTIST, null)
                ?: context.getString(R.string.widget_empty_subtitle),
            isPlaying = hasTrack && prefs.getBoolean(KEY_IS_PLAYING, false),
            accentColorArgb = prefs.getInt(KEY_ACCENT_COLOR, DEFAULT_ACCENT_COLOR),
            hasTrack = hasTrack,
            positionMs = if (hasTrack) prefs.getLong(KEY_POSITION_MS, 0L) else 0L,
            durationMs = if (hasTrack) prefs.getLong(KEY_DURATION_MS, 0L) else 0L
        )
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
        val mins = totalSec / 60
        val secs = totalSec % 60
        return String.format("%02d:%02d", mins, secs)
    }

    private fun isLightColor(argb: Int): Boolean {
        val r = Color.red(argb) / 255.0
        val g = Color.green(argb) / 255.0
        val b = Color.blue(argb) / 255.0
        val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return luminance > 0.56
    }

    private fun ensureReadableOnDark(argb: Int): Int {
        val r = Color.red(argb)
        val g = Color.green(argb)
        val b = Color.blue(argb)
        val luminance = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
        if (luminance >= 0.40) return argb
        val lift = 0.45f
        return Color.rgb(
            (r + (255 - r) * lift).toInt().coerceIn(0, 255),
            (g + (255 - g) * lift).toInt().coerceIn(0, 255),
            (b + (255 - b) * lift).toInt().coerceIn(0, 255)
        )
    }
}
