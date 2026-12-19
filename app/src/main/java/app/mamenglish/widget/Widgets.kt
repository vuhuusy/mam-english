package app.mamenglish.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.mamenglish.R
import app.mamenglish.ui.components.formatDue
import app.mamenglish.platform.AppLocale
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.ui.theme.DarkColors
import app.mamenglish.ui.theme.LightColors

/** Brand colours for widgets (follows light/dark mode; not wallpaper colours, to stay recognisable). */
private val WidgetColors = ColorProviders(light = LightColors, dark = DarkColors)

/**
 * Localized resources for widget text. Widgets render in the app process from a non-activity context,
 * so the in-app language is applied explicitly; the context is rebuilt when widgets are refreshed
 * (e.g. after a language change).
 */
private val LocalStrings = staticCompositionLocalOf<Context> { error("no strings") }

@Composable
private fun Localized(context: Context, content: @Composable () -> Unit) {
    val refresh = currentState(REFRESH) ?: 0
    val res = remember(refresh) { AppLocale.localized(context) }
    CompositionLocalProvider(LocalStrings provides res) { content() }
}

@Composable
private fun WidgetSurface(modifier: GlanceModifier = GlanceModifier, content: @Composable () -> Unit) {
    GlanceTheme(colors = WidgetColors) {
        Column(
            modifier = modifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(20.dp).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

private fun open(context: Context, dest: String, item: String? = null) = actionStartActivity(DeepLink.intent(context, dest, item))

// ------------------------------------------------------------------------------------------- review

class ReviewWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetData.stats(context)
        provideContent {
            // A running session doesn't re-run provideGlance on update(), so reload when the refresh token changes.
            val refresh = currentState(REFRESH) ?: 0
            var stats by remember { mutableStateOf(initial) }
            LaunchedEffect(refresh) { if (refresh != 0) stats = WidgetData.stats(context) }
            Localized(context) { ReviewContent(stats) }
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
    }
}

@Composable
private fun ReviewContent(s: WidgetStats) {
    val context = LocalContext.current
    val res = LocalStrings.current
    val wide = LocalSize.current.width >= ReviewWidget.WIDE.width
    WidgetSurface(GlanceModifier.clickable(open(context, DeepLink.REVIEW))) {
        Text(
            res.resources.getQuantityString(R.plurals.widget_streak, s.streak, s.streak),
            style = TextStyle(color = GlanceTheme.colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    s.due.toString(),
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 36.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    res.getString(if (s.due > 0) R.string.widget_due else R.string.widget_none_due),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp),
                    maxLines = 2,
                )
                if (s.due == 0 && s.nextDue != null) {
                    Text(
                        formatDue(res.resources, s.nextDue.toEpochMilli(), System.currentTimeMillis()),
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                    )
                }
            }
            if (wide) {
                Spacer(GlanceModifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        res.getString(R.string.widget_learned, s.learned, s.cards),
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                    )
                    Spacer(GlanceModifier.height(6.dp))
                    Button(
                        text = res.getString(if (s.due > 0) R.string.action_review_now else R.string.widget_learn_new),
                        onClick = open(context, if (s.due > 0) DeepLink.REVIEW else DeepLink.VOCAB),
                    )
                }
            }
        }
    }
}

class ReviewWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ReviewWidget()
}

// ------------------------------------------------------------------------------------------- word of the day

private val WORD_OFFSET = intPreferencesKey("word_offset")

class WordWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs: Preferences = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val initialOffset = prefs[WORD_OFFSET] ?: 0
        val initial = WidgetData.wordOfDay(context, initialOffset)
        provideContent {
            val offset = currentState(WORD_OFFSET) ?: 0
            val refresh = currentState(REFRESH) ?: 0
            var word by remember { mutableStateOf(initial) }
            LaunchedEffect(offset, refresh) {
                if (offset != initialOffset || refresh != 0) word = WidgetData.wordOfDay(context, offset)
            }
            Localized(context) { WordContent(word) }
        }
    }
}

class NextWordAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { prefs -> prefs[WORD_OFFSET] = (prefs[WORD_OFFSET] ?: 0) + 1 }
        WordWidget().update(context, glanceId)
    }
}

@Composable
private fun WordContent(w: WordOfDay?) {
    val context = LocalContext.current
    val res = LocalStrings.current
    if (w == null) {
        WidgetSurface { Text(res.getString(R.string.widget_word_loading), style = TextStyle(color = GlanceTheme.colors.onSurface)) }
        return
    }
    val item = w.item
    val meaning = if (w.lang == ExplainLang.VI) item.meaningVi else item.meaningEn.ifBlank { item.meaningVi }
    WidgetSurface(GlanceModifier.clickable(open(context, DeepLink.ITEM, item.id))) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                res.getString(R.string.widget_word_title, item.level),
                style = TextStyle(color = GlanceTheme.colors.secondary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                res.getString(R.string.widget_next_word),
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.clickable(actionRunCallback<NextWordAction>()).padding(4.dp),
            )
        }
        Text(
            item.text,
            style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 26.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        if (item.ipa.isNotBlank()) {
            Text(item.ipa, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.height(4.dp))
        Text(meaning, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp), maxLines = 2)
        if (item.exampleEn.isNotBlank()) {
            Text(
                "“${item.exampleEn}”",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                maxLines = 2,
            )
        }
    }
}

class WordWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WordWidget()
}

// ------------------------------------------------------------------------------------------- shortcuts

class ShortcutsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Localized(context) { ShortcutsContent() } }
    }
}

@Composable
private fun ShortcutsContent() {
    val context = LocalContext.current
    val res = LocalStrings.current
    WidgetSurface {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Shortcut("📘", res.getString(R.string.tab_learn), open(context, DeepLink.LEARN), GlanceModifier.defaultWeight())
            Shortcut("🔁", res.getString(R.string.tab_review), open(context, DeepLink.REVIEW), GlanceModifier.defaultWeight())
            Shortcut("🔤", res.getString(R.string.tab_vocab), open(context, DeepLink.VOCAB), GlanceModifier.defaultWeight())
            Shortcut("🔎", res.getString(R.string.tab_dictionary), open(context, DeepLink.DICTIONARY), GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun Shortcut(icon: String, label: String, action: androidx.glance.action.Action, modifier: GlanceModifier) {
    Column(modifier = modifier.clickable(action).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, style = TextStyle(fontSize = 22.sp))
        Text(label, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
    }
}

class ShortcutsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ShortcutsWidget()
}

/** Bumped to make running widget sessions reload their data. */
private val REFRESH = intPreferencesKey("refresh")

/** Refresh widgets after study activity or a language change. */
suspend fun updateStudyWidgets(context: Context) {
    val manager = GlanceAppWidgetManager(context)
    for (widget in listOf(ReviewWidget(), WordWidget(), ShortcutsWidget())) {
        for (id in manager.getGlanceIds(widget.javaClass)) {
            updateAppWidgetState(context, id) { it[REFRESH] = ((it[REFRESH] ?: 0) + 1) % 1_000_000 }
            widget.update(context, id)
        }
    }
}
