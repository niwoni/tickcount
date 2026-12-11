package io.github.zzpby.tickcount.ui.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import io.github.zzpby.tickcount.R
import io.github.zzpby.tickcount.data.CountdownEvent
import io.github.zzpby.tickcount.data.EventStore
import io.github.zzpby.tickcount.data.SettingsStore
import io.github.zzpby.tickcount.domain.UPCOMING_WIDGET_ROWS
import io.github.zzpby.tickcount.domain.daysFromToday
import io.github.zzpby.tickcount.domain.widgetListCountdowns
import io.github.zzpby.tickcount.domain.upcomingRowsFor
import java.time.LocalDate

private const val TAG = "TickCountWidget"

/**
 * The sizes the layout is drawn at before a setting is applied.
 *
 * The same numbers live in `styles.xml` and `widget_upcoming.xml`, which is what the
 * launcher inflates for the first picture of a new widget; from then on this widget sends
 * them itself, scaled by the text-size choice. Keep the two in step.
 */
private const val HEADER_TEXT_SP = 14f
private const val TITLE_TEXT_SP = 12f
private const val DAYS_TEXT_SP = 12f
private const val EMPTY_TEXT_SP = 12f
private const val ACTION_TEXT_SP = 12f

/**
 * The list widget: what is coming next, one row each.
 *
 * Where the other widget follows a single countdown to the second, this one answers the
 * other question a home screen asks — what have I got coming — and answers it in whole
 * days, which is all a row has room for and all that changes overnight. Nothing here ticks
 * by itself, so the half-hourly update the framework already provides is enough.
 *
 * Rows are addressed by id rather than built by an adapter, because [RemoteViews] has no
 * recycling: the layout holds the maximum number of rows and each update hides the ones
 * this widget has no room for.
 */
object UpcomingWidgets {

    private val rowIds = intArrayOf(
        R.id.upcoming_row_1,
        R.id.upcoming_row_2,
        R.id.upcoming_row_3,
        R.id.upcoming_row_4,
        R.id.upcoming_row_5,
        R.id.upcoming_row_6,
        R.id.upcoming_row_7,
        R.id.upcoming_row_8,
        R.id.upcoming_row_9,
        R.id.upcoming_row_10,
        R.id.upcoming_row_11,
        R.id.upcoming_row_12,
        R.id.upcoming_row_13,
        R.id.upcoming_row_14,
        R.id.upcoming_row_15,
        R.id.upcoming_row_16,
        R.id.upcoming_row_17,
        R.id.upcoming_row_18,
        R.id.upcoming_row_19,
        R.id.upcoming_row_20,
    )

    private val titleIds = intArrayOf(
        R.id.upcoming_title_1,
        R.id.upcoming_title_2,
        R.id.upcoming_title_3,
        R.id.upcoming_title_4,
        R.id.upcoming_title_5,
        R.id.upcoming_title_6,
        R.id.upcoming_title_7,
        R.id.upcoming_title_8,
        R.id.upcoming_title_9,
        R.id.upcoming_title_10,
        R.id.upcoming_title_11,
        R.id.upcoming_title_12,
        R.id.upcoming_title_13,
        R.id.upcoming_title_14,
        R.id.upcoming_title_15,
        R.id.upcoming_title_16,
        R.id.upcoming_title_17,
        R.id.upcoming_title_18,
        R.id.upcoming_title_19,
        R.id.upcoming_title_20,
    )

    private val daysIds = intArrayOf(
        R.id.upcoming_days_1,
        R.id.upcoming_days_2,
        R.id.upcoming_days_3,
        R.id.upcoming_days_4,
        R.id.upcoming_days_5,
        R.id.upcoming_days_6,
        R.id.upcoming_days_7,
        R.id.upcoming_days_8,
        R.id.upcoming_days_9,
        R.id.upcoming_days_10,
        R.id.upcoming_days_11,
        R.id.upcoming_days_12,
        R.id.upcoming_days_13,
        R.id.upcoming_days_14,
        R.id.upcoming_days_15,
        R.id.upcoming_days_16,
        R.id.upcoming_days_17,
        R.id.upcoming_days_18,
        R.id.upcoming_days_19,
        R.id.upcoming_days_20,
    )

    private val actionIds = intArrayOf(
        R.id.upcoming_action_1,
        R.id.upcoming_action_2,
        R.id.upcoming_action_3,
        R.id.upcoming_action_4,
        R.id.upcoming_action_5,
        R.id.upcoming_action_6,
        R.id.upcoming_action_7,
        R.id.upcoming_action_8,
        R.id.upcoming_action_9,
        R.id.upcoming_action_10,
        R.id.upcoming_action_11,
        R.id.upcoming_action_12,
        R.id.upcoming_action_13,
        R.id.upcoming_action_14,
        R.id.upcoming_action_15,
        R.id.upcoming_action_16,
        R.id.upcoming_action_17,
        R.id.upcoming_action_18,
        R.id.upcoming_action_19,
        R.id.upcoming_action_20,
    )

    /** The quieter text: the heading, the day counts and the empty message. */
    private val headerIds = intArrayOf(
        R.id.upcoming_header_project,
        R.id.upcoming_header_note,
        R.id.upcoming_header_days,
    )

    private val secondaryIds = daysIds + actionIds + headerIds + intArrayOf(
        R.id.upcoming_empty,
    )

    init {
        // The layout and these arrays have to agree, or a row is drawn into nothing.
        check(rowIds.size == UPCOMING_WIDGET_ROWS && titleIds.size == rowIds.size &&
            daysIds.size == rowIds.size) { "the list widget's rows are out of step" }
    }

    /** Every placed instance, for when the app's own data changed underneath. */
    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(
            ComponentName(context, UpcomingWidgetProvider::class.java)
        )
        ids.forEach { update(context, it) }
    }

    fun update(context: Context, appWidgetId: Int, options: Bundle? = null) {
        try {
            draw(context, appWidgetId, options)
        } catch (error: RuntimeException) {
            // Same reasoning as the other widget: one bad draw must not leave the receiver
            // dead for every later callback.
            Log.w(TAG, "could not draw list widget $appWidgetId", error)
        }
    }

    private fun draw(context: Context, appWidgetId: Int, options: Bundle?) {
        val manager = AppWidgetManager.getInstance(context)
        val (_, heightDp) = widgetSize(manager, appWidgetId, options)
        val room = upcomingRowsFor(heightDp)

        val today = LocalDate.now()
        val next = widgetListCountdowns(EventStore(context).load(), today, UPCOMING_WIDGET_ROWS)

        val views = RemoteViews(context.packageName, R.layout.widget_upcoming_v6)
        val settings = SettingsStore(context).load()
        views.applyPalette(
            palette = widgetPalette(context, settings.widgetPanel),
            panelId = R.id.upcoming_root,
            primaryIds = titleIds,
            secondaryIds = secondaryIds,
        )

        // Sent explicitly rather than left to the styles, because the setting has to be
        // able to take them back to the sizes the layout names: an action that is never
        // sent leaves the launcher holding the previous update's size.
        val scale = settings.widgetTextSize.scale
        headerIds.forEach {
            views.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_SP, HEADER_TEXT_SP * scale)
        }
        views.setTextViewTextSize(
            R.id.upcoming_empty,
            TypedValue.COMPLEX_UNIT_SP,
            EMPTY_TEXT_SP * scale,
        )
        titleIds.forEach {
            views.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_SP, TITLE_TEXT_SP * scale)
        }
        daysIds.forEach {
            views.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_SP, DAYS_TEXT_SP * scale)
        }
        actionIds.forEach {
            views.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_SP, ACTION_TEXT_SP * scale)
        }

        rowIds.indices.forEach { index ->
            val event = next.getOrNull(index)?.takeIf { index < room }
            if (event == null) {
                views.setViewVisibility(rowIds[index], View.GONE)
                return@forEach
            }
            views.setViewVisibility(rowIds[index], View.VISIBLE)
            views.setTextViewText(titleIds[index], event.title)
            views.setTextViewText(daysIds[index], daysLabel(context, event, today))
            // Urgency ink: overdue and due-today in red, a week or less in orange.
            // Anything calmer keeps the palette colour applyPalette already sent.
            val days = daysFromToday(event.date, today)
            when {
                days <= 0L -> views.setTextColor(
                    daysIds[index], context.getColor(R.color.widget_urgent))
                days <= 7L -> views.setTextColor(
                    daysIds[index], context.getColor(R.color.widget_warning))
            }
            // The action line only takes room when the event names something to do.
            val action = event.action.trim()
            views.setTextViewText(actionIds[index], action)
            views.setViewVisibility(
                actionIds[index], if (action.isEmpty()) View.GONE else View.VISIBLE)
            // A request code per row as well as per widget: reusing one would leave every
            // row holding whichever countdown was written into it last.
            views.setOnClickPendingIntent(
                rowIds[index],
                openApp(context, appWidgetId * rowIds.size + index, event.id),
            )
        }

        views.setViewVisibility(
            R.id.upcoming_empty,
            if (next.isEmpty()) View.VISIBLE else View.GONE,
        )
        manager.updateAppWidget(appWidgetId, views)
    }

    /**
     * "12 days left", "Tomorrow", or the word for today — and the time of day after it when
     * the countdown names one.
     *
     * A row has no clock of its own, so the time of day is the only way it can say that a
     * countdown is set to half past nine rather than to the whole day.
     */
    private fun daysLabel(context: Context, event: CountdownEvent, today: LocalDate): String {
        val days = daysFromToday(event.date, today)
        if (days < 0L) {
            val overdue = -days
            return context.resources.getQuantityString(
                R.plurals.widget_days_overdue,
                overdue.toInt(),
                overdue.toInt(),
            )
        }
        val day = when (days) {
            0L -> context.getString(R.string.widget_today)
            1L -> context.getString(R.string.widget_tomorrow)
            else -> context.resources.getQuantityString(
                R.plurals.widget_days_left,
                days.toInt(),
                days.toInt(),
            )
        }

        val time = event.time ?: return day
        return context.getString(
            R.string.text_with_time,
            day,
            time.format(widgetFormatter(context, R.string.time_format)),
        )
    }
}
