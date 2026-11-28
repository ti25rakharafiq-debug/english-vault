package com.englishvault.offline

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

object WidgetSyncHelper {

    const val EXTRA_WIDGET_ACTION = "ev_widget_action"
    const val ACTION_SPEAK_WOTD = "speak_wotd"
    const val ACTION_QUICK_QUIZ = "quick_quiz"
    const val ACTION_OPEN_TRANSLATE = "open_translate"
    const val ACTION_OPEN_TUTOR = "open_tutor"

    fun makeActionPendingIntent(ctx: Context, action: String, reqCode: Int): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_WIDGET_ACTION, action)
        }
        return PendingIntent.getActivity(
            ctx,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun updateAllWidgets(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val db = EnglishLexiconDb(ctx)
        val wotd = db.getWordOfTheDay()
        val streak = db.getStat("streak", "1").toIntOrNull() ?: 1
        val xp = db.getStat("xp", "290").toIntOrNull() ?: 290
        val level = (xp / 300) + 1
        val mastered = db.getMasteredCount()

        // Update 1x1
        val ids1 = mgr.getAppWidgetIds(ComponentName(ctx, Widget1x1Provider::class.java))
        for (id in ids1) {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_ev_1x1).apply {
                setTextViewText(R.id.tv_w1_word, wotd.english)
                setTextViewText(R.id.tv_w1_meaning, wotd.indonesian.substringBefore("/").trim())
                setOnClickPendingIntent(R.id.widget_root_1x1, makeActionPendingIntent(ctx, ACTION_SPEAK_WOTD, 101))
            }
            mgr.updateAppWidget(id, rv)
        }

        // Update 2x1
        val ids2 = mgr.getAppWidgetIds(ComponentName(ctx, Widget2x1Provider::class.java))
        for (id in ids2) {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_ev_2x1).apply {
                setTextViewText(R.id.tv_w2_streak, "🔥 $streak Hari Beruntun")
                setTextViewText(R.id.tv_w2_mastered, "✓ $mastered kata hafal • Lv $level")
                setOnClickPendingIntent(R.id.btn_w2_quiz, makeActionPendingIntent(ctx, ACTION_QUICK_QUIZ, 201))
                setOnClickPendingIntent(R.id.widget_root_2x1, makeActionPendingIntent(ctx, ACTION_QUICK_QUIZ, 202))
            }
            mgr.updateAppWidget(id, rv)
        }

        // Update 4x2
        val ids4 = mgr.getAppWidgetIds(ComponentName(ctx, Widget4x2Provider::class.java))
        for (id in ids4) {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_ev_4x2).apply {
                setTextViewText(R.id.tv_w3_badge, "📖 KATA HARI INI • ${wotd.level} • ${wotd.pos.uppercase()}")
                setTextViewText(R.id.tv_w3_stats, "🔥 ${streak}d  •  ✓ $mastered")
                setTextViewText(R.id.tv_w3_word, "${wotd.english} — ${wotd.indonesian}")
                setTextViewText(R.id.tv_w3_example, "\"${wotd.exampleEn}\"")
                setOnClickPendingIntent(R.id.btn_w3_audio, makeActionPendingIntent(ctx, ACTION_SPEAK_WOTD, 401))
                setOnClickPendingIntent(R.id.btn_w3_translate, makeActionPendingIntent(ctx, ACTION_OPEN_TRANSLATE, 402))
                setOnClickPendingIntent(R.id.btn_w3_tutor, makeActionPendingIntent(ctx, ACTION_OPEN_TUTOR, 403))
            }
            mgr.updateAppWidget(id, rv)
        }
    }
}

class Widget1x1Provider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetSyncHelper.updateAllWidgets(context)
    }
}

class Widget2x1Provider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetSyncHelper.updateAllWidgets(context)
    }
}

class Widget4x2Provider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetSyncHelper.updateAllWidgets(context)
    }
}
