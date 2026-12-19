package app.mamenglish.ui.components

import android.content.res.Resources
import app.mamenglish.R
import kotlin.math.ceil

/**
 * "in 5 minutes" / "sau 5 phút" from the app's own resources. android.text.format.DateUtils formats
 * with the device language, which would ignore the in-app language choice.
 */
fun formatDue(res: Resources, dueAtMs: Long, nowMs: Long): String {
    val minutes = ceil((dueAtMs - nowMs) / 60_000.0).toLong()
    return when {
        minutes <= 0 -> res.getString(R.string.due_now)
        minutes < 60 -> res.getQuantityString(R.plurals.due_in_minutes, minutes.toInt(), minutes.toInt())
        minutes < 48 * 60 -> (minutes / 60).toInt().let { res.getQuantityString(R.plurals.due_in_hours, it, it) }
        else -> (minutes / (24 * 60)).toInt().let { res.getQuantityString(R.plurals.due_in_days, it, it) }
    }
}
