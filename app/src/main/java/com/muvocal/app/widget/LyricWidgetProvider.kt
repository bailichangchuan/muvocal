package com.muvocal.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.muvocal.app.MainActivity
import com.muvocal.app.R
import com.muvocal.app.data.Song
import com.muvocal.app.playback.PlaybackService

/**
 * 桌面歌词小组件：显示当前歌词行与曲目信息，支持上一首 / 播放暂停 / 下一首与点击打开应用。
 * 无播放任务时点控制键不会残留后台服务（由 PlaybackService 满足前台契约后安全停止）。
 */
class LyricWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val line = prefs.getString(KEY_LINE, null) ?: WidgetTextFormatter.DEFAULT_LINE
        val subtitle = prefs.getString(KEY_SUBTITLE, null) ?: WidgetTextFormatter.DEFAULT_SUBTITLE
        val playing = prefs.getBoolean(KEY_PLAYING, false)
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildViews(context, line, subtitle, playing))
        }
    }

    companion object {
        private const val PREFS_NAME = "muvocal_widget_state"
        private const val KEY_LINE = "line"
        private const val KEY_SUBTITLE = "subtitle"
        private const val KEY_PLAYING = "playing"

        private const val REQ_OPEN = 100
        private const val REQ_PREV = 101
        private const val REQ_TOGGLE = 102
        private const val REQ_NEXT = 103

        @JvmStatic
        @JvmOverloads
        fun pushState(
            context: Context,
            lyricLine: String?,
            song: Song?,
            isPlaying: Boolean,
        ) {
            val appContext = context.applicationContext
            val primary = WidgetTextFormatter.primaryLine(lyricLine, song?.name)
            val subtitle = WidgetTextFormatter.subtitle(song?.name, song?.artist)
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val unchanged = prefs.getString(KEY_LINE, null) == primary &&
                prefs.getString(KEY_SUBTITLE, null) == subtitle &&
                prefs.getBoolean(KEY_PLAYING, false) == isPlaying
            if (unchanged) return

            prefs.edit()
                .putString(KEY_LINE, primary)
                .putString(KEY_SUBTITLE, subtitle)
                .putBoolean(KEY_PLAYING, isPlaying)
                .apply()

            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, LyricWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildViews(appContext, primary, subtitle, isPlaying)
            for (id in ids) {
                manager.updateAppWidget(id, views)
            }
        }

        private fun buildViews(
            context: Context,
            line: String,
            subtitle: String,
            isPlaying: Boolean,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_lyric)
            views.setTextViewText(R.id.widget_lyric_line, line)
            views.setTextViewText(R.id.widget_song_info, subtitle)
            views.setImageViewResource(
                R.id.widget_btn_play,
                if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            views.setContentDescription(
                R.id.widget_btn_play,
                context.getString(if (isPlaying) R.string.widget_action_pause else R.string.widget_action_play),
            )

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(
                    context,
                    REQ_OPEN,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                servicePendingIntent(context, REQ_PREV, PlaybackService.ACTION_PREVIOUS),
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play,
                servicePendingIntent(context, REQ_TOGGLE, PlaybackService.ACTION_TOGGLE),
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                servicePendingIntent(context, REQ_NEXT, PlaybackService.ACTION_NEXT),
            )
            return views
        }

        private fun servicePendingIntent(context: Context, requestCode: Int, action: String): PendingIntent {
            val intent = Intent(context, PlaybackService::class.java).setAction(action)
            return PendingIntent.getForegroundService(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
