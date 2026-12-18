package app.mamenglish.widget

import android.content.Context
import android.util.Log
import app.mamenglish.AppContainer
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Duration

/**
 * Keeps home-screen widgets in step with study activity while the app process is alive.
 * Between sessions the widgets refresh themselves via updatePeriodMillis (due counts, date roll-over).
 */
@OptIn(FlowPreview::class)
fun startWidgetSync(context: Context, c: AppContainer) {
    val app = context.applicationContext
    c.appScope.launch {
        val since = c.clock.instant().minus(Duration.ofDays(2))
        combine(
            c.study.observeActivitySince(since).map { it.size },
            c.study.observeCardCount(),
            c.settings.settings.map { it.explainLang },
        ) { reviews, cards, lang -> Triple(reviews, cards, lang) }
            .distinctUntilChanged()
            .drop(1) // the initial value reflects what widgets already show
            .debounce(1_500)
            .collectLatest {
                runCatching { updateStudyWidgets(app) }.onFailure { Log.w("MamWidgets", "widget update failed", it) }
            }
    }
}
