package com.pedro.surco.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.widget.RemoteViews
import com.pedro.surco.MainActivity
import com.pedro.surco.R
import com.pedro.surco.SurcoApp
import com.pedro.surco.data.PlaybackPrefs
import com.pedro.surco.data.SavedPlayback
import com.pedro.surco.data.formatDuration
import java.io.File
import kotlin.math.min

/** Widget grande (4×2): carátula, título, progreso y tres controles. */
class SurcoWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetRenderer.update(context, appWidgetManager, appWidgetIds, WidgetSize.LARGE)
    }

    override fun onEnabled(context: Context) {
        WidgetRenderer.updateAll(context)
    }
}

/** Widget compacto (3×2): carátula menor y controles sin barra de progreso. */
class SurcoWidgetSmallProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetRenderer.update(context, appWidgetManager, appWidgetIds, WidgetSize.SMALL)
    }

    override fun onEnabled(context: Context) {
        WidgetRenderer.updateAll(context)
    }
}

/** Widget botón (1×1): carátula circular que reproduce o pausa. */
class SurcoWidgetTinyProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetRenderer.update(context, appWidgetManager, appWidgetIds, WidgetSize.TINY)
    }

    override fun onEnabled(context: Context) {
        WidgetRenderer.updateAll(context)
    }
}

internal enum class WidgetSize { LARGE, SMALL, TINY }

internal object WidgetRenderer {

    fun update(context: Context, manager: AppWidgetManager, ids: IntArray, size: WidgetSize) {
        if (ids.isEmpty()) return
        val saved = readSaved(context)
        val density = context.resources.displayMetrics.density
        val art = loadRoundedArt(saved.artPath, (92 * density).toInt().coerceIn(96, 384), 18f * density)
        for (widgetId in ids) {
            manager.updateAppWidget(widgetId, buildViews(context, saved, art, size))
        }
    }

    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return
        update(appContext, manager, manager.getAppWidgetIds(ComponentName(appContext, SurcoWidgetProvider::class.java)), WidgetSize.LARGE)
        update(appContext, manager, manager.getAppWidgetIds(ComponentName(appContext, SurcoWidgetSmallProvider::class.java)), WidgetSize.SMALL)
        update(appContext, manager, manager.getAppWidgetIds(ComponentName(appContext, SurcoWidgetTinyProvider::class.java)), WidgetSize.TINY)
    }

    private fun readSaved(context: Context): SavedPlayback {
        val app = context.applicationContext as? SurcoApp
        return app?.playbackPrefs?.load() ?: PlaybackPrefs(context.applicationContext).load()
    }

    private fun buildViews(context: Context, saved: SavedPlayback, art: Bitmap?, size: WidgetSize): RemoteViews {
        val hasTrack = saved.currentTitle.isNotBlank()
        val hasQueue = saved.queueIds.isNotEmpty()
        val title = if (hasTrack) saved.currentTitle else context.getString(R.string.widget_no_playback)
        val artist = if (hasTrack) {
            saved.currentArtist.ifBlank { "Artista desconocido" }
        } else {
            context.getString(R.string.widget_idle_hint)
        }

        if (size == WidgetSize.TINY) {
            val views = RemoteViews(context.packageName, R.layout.widget_surco_tiny)
            if (art != null) views.setImageViewBitmap(R.id.widget_tiny_art, art)
            views.setImageViewResource(
                R.id.widget_tiny_icon,
                if (saved.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            views.setOnClickPendingIntent(
                R.id.widget_root,
                if (hasQueue) serviceIntent(context, WidgetAuth.ACTION_TOGGLE, 204) else openAppIntent(context),
            )
            return views
        }

        val layout = if (size == WidgetSize.SMALL) R.layout.widget_surco_small else R.layout.widget_surco
        val views = RemoteViews(context.packageName, layout)
        views.setTextViewText(R.id.widget_title, title)
        views.setTextViewText(R.id.widget_artist, artist)
        if (art != null) {
            views.setImageViewBitmap(R.id.widget_art, art)
        } else {
            views.setImageViewResource(R.id.widget_art, R.drawable.ic_widget_placeholder)
        }
        if (size == WidgetSize.LARGE) {
            val duration = saved.durationMs.coerceAtLeast(0L)
            val position = if (hasTrack && duration > 0L) saved.positionMs.coerceIn(0L, duration) else 0L
            val progress = if (hasTrack && duration > 0L) ((position * 1000L) / duration).toInt() else 0
            views.setProgressBar(R.id.widget_progress, 1000, progress.coerceIn(0, 1000), false)
            views.setTextViewText(
                R.id.widget_time,
                if (hasTrack && duration > 0L) "${formatDuration(position)} / ${formatDuration(duration)}" else "",
            )
        }
        views.setImageViewResource(
            R.id.widget_play_icon,
            if (saved.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
        views.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
        // Sin cola guardada no hay nada que reanudar: el botón central abre la app.
        views.setOnClickPendingIntent(
            R.id.widget_play,
            if (hasQueue) serviceIntent(context, WidgetAuth.ACTION_TOGGLE, 201) else openAppIntent(context),
        )
        views.setOnClickPendingIntent(R.id.widget_next, serviceIntent(context, WidgetAuth.ACTION_NEXT, 202))
        views.setOnClickPendingIntent(R.id.widget_prev, serviceIntent(context, WidgetAuth.ACTION_PREVIOUS, 203))
        return views
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            200,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun serviceIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, PlaybackService::class.java)
            .setAction(action)
            .putExtra(WidgetAuth.EXTRA_TOKEN, WidgetAuth.token(context))
        return PendingIntent.getForegroundService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    // La carátula se decodificaba en cada refresco del ticker (cada 2 segundos) y tres veces
    // por actualización completa (un tamaño por proveedor). Se conserva la última ya
    // redondeada y se reutiliza mientras el archivo no cambie.
    private var cachedArtKey: String? = null
    private var cachedArt: Bitmap? = null

    @Synchronized
    fun loadRoundedArt(path: String?, sizePx: Int, radiusPx: Float): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.isFile) return null
        val key = "$path|${file.lastModified()}|${file.length()}|$sizePx|$radiusPx"
        if (key == cachedArtKey) cachedArt?.let { return it }
        val decodedArt = decodeRoundedArt(path, sizePx, radiusPx)
        val previous = cachedArt
        cachedArtKey = key.takeIf { decodedArt != null }
        cachedArt = decodedArt
        if (decodedArt != null && previous != null && previous !== decodedArt) previous.recycle()
        return decodedArt
    }

    private fun decodeRoundedArt(path: String, sizePx: Int, radiusPx: Float): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= sizePx) sample *= 2
            val decoded = BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            ) ?: return null

            val side = min(decoded.width, decoded.height)
            val left = (decoded.width - side) / 2
            val top = (decoded.height - side) / 2
            val square = if (decoded.width == side && decoded.height == side) {
                decoded
            } else {
                Bitmap.createBitmap(decoded, left, top, side, side)
            }
            val scaled = Bitmap.createScaledBitmap(square, sizePx, sizePx, true)
            val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            paint.shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
            canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
            if (scaled !== decoded) scaled.recycle()
            if (square !== decoded) square.recycle()
            decoded.recycle()
            output
        }.getOrNull()
    }
}
