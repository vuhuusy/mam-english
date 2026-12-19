package app.mamenglish.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.mamenglish.R
import app.mamenglish.ui.dictionary.DictEntryScreen
import app.mamenglish.ui.dictionary.DictionaryScreen
import app.mamenglish.ui.ipa.IpaScreen
import app.mamenglish.ui.ipa.ContrastScreen
import app.mamenglish.ui.ipa.ListeningDrillScreen
import app.mamenglish.ui.ipa.MinimalPairsScreen
import app.mamenglish.ui.ipa.PhonemeScreen
import app.mamenglish.ui.ipa.VowelChartScreen
import app.mamenglish.ui.ipa.WordExplorerScreen
import app.mamenglish.ui.lesson.LessonScreen
import app.mamenglish.ui.path.PathScreen
import app.mamenglish.ui.review.ReviewScreen
import app.mamenglish.ui.settings.SettingsScreen
import app.mamenglish.data.vocab.VocabGroup
import app.mamenglish.ui.vocab.VocabCollectionScreen
import app.mamenglish.ui.vocab.VocabPracticeScreen
import app.mamenglish.ui.vocab.VocabSearchScreen
import app.mamenglish.ui.vocab.VocabStatsScreen
import app.mamenglish.ui.vocab.WordDetailScreen
import app.mamenglish.ui.vocab.VocabListScreen
import app.mamenglish.widget.DeepLink
import app.mamenglish.ui.vocab.VocabScreen
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Serializable object PathRoute
@Serializable object ReviewRoute
@Serializable object VocabRoute
@Serializable object IpaRoute
@Serializable object DictionaryRoute
@Serializable object SettingsRoute
@Serializable object AssessmentRoute
@Serializable object MinimalPairsRoute
@Serializable data class PhonemeRoute(val symbol: String)
@Serializable object VowelChartRoute
@Serializable data class ContrastRoute(val id: String)

/** Listening drill: [contrast] limits it to one contrast; [focus] is a comma-separated list of sounds to favour. */
@Serializable data class DrillRoute(val contrast: String = "", val focus: String = "")
@Serializable data class WordExplorerRoute(val word: String = "")
@Serializable data class LessonRoute(val lessonId: String)

/** One vocabulary category at a level, e.g. ("B2", "domain", "business"). */
@Serializable data class VocabListRoute(val level: String, val group: String, val key: String)

/** A vocabulary item's detail page; id may be "t:<word>" to look the word up by spelling. */
@Serializable data class VocabItemRoute(val id: String)
/** Mixed practice for up to 10 vocabulary ids (comma-separated). */
@Serializable data class VocabPracticeRoute(val ids: String)
@Serializable object VocabSearchRoute
@Serializable object VocabStatsRoute
@Serializable data class VocabCollectionRoute(val kind: String)

/** Offline dictionary entry, by headword id (from search) or by word (synonym / lemma links). */
@Serializable data class DictEntryRoute(val id: Long = -1, val word: String = "")

internal data class TopLevel(val route: Any, val routeClass: KClass<*>, val icon: ImageVector, val label: Int)

internal val topLevels = listOf(
    TopLevel(PathRoute, PathRoute::class, Icons.Rounded.Route, R.string.tab_learn),
    TopLevel(VocabRoute, VocabRoute::class, Icons.Rounded.Translate, R.string.tab_vocab),
    TopLevel(ReviewRoute, ReviewRoute::class, Icons.Rounded.Style, R.string.tab_review),
    TopLevel(IpaRoute, IpaRoute::class, Icons.Rounded.GraphicEq, R.string.tab_ipa),
    TopLevel(DictionaryRoute, DictionaryRoute::class, Icons.AutoMirrored.Rounded.MenuBook, R.string.tab_dictionary),
)

@Composable
fun MamNavHost(deepLink: Pair<String, String?>? = null, onDeepLinkHandled: () -> Unit = {}) {
    val nav = rememberNavController()

    LaunchedEffect(deepLink) {
        val (dest, item) = deepLink ?: return@LaunchedEffect
        val target: Any? = when (dest) {
            DeepLink.LEARN -> PathRoute
            DeepLink.REVIEW -> ReviewRoute
            DeepLink.VOCAB -> VocabRoute
            DeepLink.DICTIONARY -> DictionaryRoute
            DeepLink.ITEM -> item?.let { VocabItemRoute(it) }
            else -> null
        }
        if (target != null) {
            nav.currentBackStackEntryFlow.first() // wait until NavHost has set the graph
            nav.navigate(target) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = target !is VocabItemRoute }
                launchSingleTop = true
            }
        }
        onDeepLinkHandled()
    }
    val backStack by nav.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val showBottomBar = topLevels.any { t -> destination?.hierarchy?.any { it.hasRoute(t.routeClass) } == true }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                MamBottomBar(
                    isSelected = { t -> destination?.hierarchy?.any { it.hasRoute(t.routeClass) } == true },
                    onSelect = { t ->
                        nav.navigate(t.route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = PathRoute,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable<PathRoute> {
                PathScreen(
                    onOpenLesson = { nav.navigate(LessonRoute(it)) },
                    onOpenReview = { nav.navigate(ReviewRoute) { launchSingleTop = true } },
                    onOpenSettings = { nav.navigate(SettingsRoute) },
                    onOpenSounds = { focus -> nav.navigate(DrillRoute(focus = focus)) },
                    onOpenWeakWords = { nav.navigate(VocabCollectionRoute("Weak")) },
                )
            }
            composable<ReviewRoute> { ReviewScreen() }
            composable<VocabRoute> {
                VocabScreen(
                    onOpenCategory = { level, group, key -> nav.navigate(VocabListRoute(level, group.key, key)) },
                    onOpenCollection = { kind -> nav.navigate(VocabCollectionRoute(kind)) },
                    onOpenSearch = { nav.navigate(VocabSearchRoute) },
                    onOpenStats = { nav.navigate(VocabStatsRoute) },
                )
            }
            composable<VocabItemRoute> {
                WordDetailScreen(
                    onBack = nav::navigateUp,
                    onOpenDictionary = { w -> nav.navigate(DictEntryRoute(word = w)) },
                    onOpenList = { level, topic -> nav.navigate(VocabListRoute(level, VocabGroup.TOPIC.key, topic)) },
                    onPractice = { ids -> nav.navigate(VocabPracticeRoute(ids)) },
                    onOpenItem = { id -> nav.navigate(VocabItemRoute(id)) },
                    onOpenWord = { w -> nav.navigate(VocabItemRoute("t:$w")) },
                )
            }
            composable<VocabPracticeRoute> { VocabPracticeScreen(onClose = nav::navigateUp) }
            composable<VocabSearchRoute> {
                VocabSearchScreen(
                    onBack = nav::navigateUp,
                    onOpenItem = { nav.navigate(VocabItemRoute(it)) },
                    onOpenDictionary = { w -> nav.navigate(DictEntryRoute(word = w)) },
                )
            }
            composable<VocabStatsRoute> { VocabStatsScreen(onBack = nav::navigateUp) }
            composable<VocabCollectionRoute> {
                VocabCollectionScreen(
                    onBack = nav::navigateUp,
                    onOpenItem = { nav.navigate(VocabItemRoute(it)) },
                    onOpenWord = { w -> nav.navigate(VocabItemRoute("t:$w")) },
                    onPractice = { ids -> nav.navigate(VocabPracticeRoute(ids)) },
                )
            }
            composable<VocabListRoute> {
                VocabListScreen(
                    onBack = nav::navigateUp,
                    onStudy = { nav.navigate(LessonRoute(it)) },
                    onOpenItem = { nav.navigate(VocabItemRoute(it)) },
                    onPractice = { ids -> nav.navigate(VocabPracticeRoute(ids)) },
                )
            }
            composable<IpaRoute> {
                IpaScreen(
                    onOpenMinimalPairs = { nav.navigate(MinimalPairsRoute) },
                    onOpenPhoneme = { nav.navigate(PhonemeRoute(it)) },
                    onOpenDrill = { focus -> nav.navigate(DrillRoute(focus = focus)) },
                    onOpenVowelChart = { nav.navigate(VowelChartRoute) },
                    onOpenExplorer = { nav.navigate(WordExplorerRoute()) },
                )
            }
            composable<PhonemeRoute> {
                PhonemeScreen(
                    onBack = nav::navigateUp,
                    onOpenPhoneme = { nav.navigate(PhonemeRoute(it)) },
                    onOpenContrast = { nav.navigate(ContrastRoute(it)) },
                    onPractice = { focus -> nav.navigate(DrillRoute(focus = focus)) },
                )
            }
            composable<VowelChartRoute> { VowelChartScreen(onBack = nav::navigateUp, onOpenPhoneme = { nav.navigate(PhonemeRoute(it)) }) }
            composable<ContrastRoute> {
                ContrastScreen(
                    onBack = nav::navigateUp,
                    onOpenPhoneme = { nav.navigate(PhonemeRoute(it)) },
                    onDrill = { id -> nav.navigate(DrillRoute(contrast = id)) },
                )
            }
            composable<DrillRoute> { ListeningDrillScreen(onClose = nav::navigateUp, onOpenPhoneme = { nav.navigate(PhonemeRoute(it)) }) }
            composable<WordExplorerRoute> { WordExplorerScreen(onBack = nav::navigateUp, onOpenPhoneme = { nav.navigate(PhonemeRoute(it)) }) }
            composable<DictionaryRoute> {
                DictionaryScreen(
                    onOpenEntry = { nav.navigate(DictEntryRoute(id = it)) },
                    onOpenWord = { nav.navigate(DictEntryRoute(word = it)) },
                )
            }
            composable<SettingsRoute> { SettingsScreen(onBack = nav::navigateUp, onOpenAssessment = { nav.navigate(AssessmentRoute) }) }
            composable<AssessmentRoute> { app.mamenglish.ui.onboarding.AssessmentScreen(onBack = nav::navigateUp) }
            composable<MinimalPairsRoute> {
                MinimalPairsScreen(
                    onBack = nav::navigateUp,
                    onOpenContrast = { nav.navigate(ContrastRoute(it)) },
                    onDrill = { nav.navigate(DrillRoute()) },
                )
            }
            composable<LessonRoute> { LessonScreen(onClose = nav::navigateUp) }
            composable<DictEntryRoute> {
                DictEntryScreen(onBack = nav::navigateUp, onOpenWord = { w -> nav.navigate(DictEntryRoute(word = w)) })
            }
        }
    }
}

/**
 * The five top-level tabs. Labels stay on one line. When the widest label would not fit in a
 * tab's share of the width (narrow phone, large font), only the selected tab shows its label —
 * Material's fallback — instead of every label being cut to "Rev…". Label growth is capped at
 * 1.5× so the one visible label stays whole.
 */
@Composable
internal fun MamBottomBar(isSelected: (TopLevel) -> Boolean, onSelect: (TopLevel) -> Unit) {
    val labels = topLevels.map { stringResource(it.label) }
    val density = LocalDensity.current
    val base = MaterialTheme.typography.labelMedium
    val style = if (density.fontScale > MAX_LABEL_SCALE) base.copy(fontSize = base.fontSize * (MAX_LABEL_SCALE / density.fontScale)) else base
    val measurer = rememberTextMeasurer()
    val widest = remember(labels, style, density) { labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width } }
    BoxWithConstraints {
        // M3 puts 8dp between items; keep a little slack so a label never touches the next one.
        val perTab = with(density) { ((maxWidth - 8.dp * (topLevels.size - 1)) / topLevels.size).toPx() - 8.dp.toPx() }
        val showAll = widest <= perTab
        NavigationBar {
            topLevels.forEachIndexed { i, t ->
                NavigationBarItem(
                    selected = isSelected(t),
                    onClick = { onSelect(t) },
                    icon = { Icon(t.icon, contentDescription = if (showAll) null else labels[i]) },
                    label = { Text(labels[i], style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                    alwaysShowLabel = showAll,
                )
            }
        }
    }
}

private const val MAX_LABEL_SCALE = 1.5f
