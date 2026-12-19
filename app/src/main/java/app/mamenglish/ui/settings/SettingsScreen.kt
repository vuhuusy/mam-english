package app.mamenglish.ui.settings

import app.mamenglish.platform.AppLocale
import app.mamenglish.platform.AppLanguage
import android.content.ContextWrapper
import android.content.Context
import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import app.mamenglish.ui.lesson.LessonViewModel
import app.mamenglish.ui.review.ReviewViewModel
import android.text.format.Formatter
import app.mamenglish.ui.dictionary.openUrl
import androidx.compose.material3.AlertDialog
import app.mamenglish.ui.account.AccountSettings
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mamenglish.data.dictionary.pack.DictionaryPackManager
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mamenglish.BuildConfig
import app.mamenglish.R
import app.mamenglish.widget.updateStudyWidgets
import app.mamenglish.MamApp
import app.mamenglish.container
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.data.settings.Accent
import app.mamenglish.data.settings.MusicTrack
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.settings.ThemeMode
import app.mamenglish.ui.components.LocalSettings
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class SettingsViewModel(
    private val repo: SettingsRepository,
    private val packs: DictionaryPackManager,
) : ViewModel() {
    val pack: StateFlow<DictionaryPackManager.State> = packs.state

    fun deletePack() = packs.delete()

    private fun save(block: suspend (SettingsRepository) -> Unit) {
        viewModelScope.launch { block(repo) }
    }

    fun setLang(v: ExplainLang) = save { it.setExplainLang(v) }
    fun setAccent(v: Accent) = save { it.setAccent(v) }
    fun setRate(v: Float) = save { it.setSpeechRate(v) }
    fun setReviewSize(v: Int) = save { it.setReviewSessionSize(v) }
    fun setNewPerSession(v: Int) = save { it.setNewPerSession(v) }
    fun setRetention(v: Float) = save { it.setDesiredRetention(v) }
    fun setTheme(v: ThemeMode) = save { it.setThemeMode(v) }
    fun setDynamic(v: Boolean) = save { it.setDynamicColor(v) }
    fun setMusic(v: Boolean) = save { it.setMusicEnabled(v) }
    fun setMusicTrack(v: MusicTrack) = save { it.setMusicTrack(v) }
    fun setMusicVolume(v: Float) = save { it.setMusicVolume(v) }
    fun setSoundEffects(v: Boolean) = save { it.setSoundEffects(v) }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { SettingsViewModel(it.settings, it.dictionaryPack) } }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)) {
    val s = LocalSettings.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            AccountSettings()
            // Interface language (Android resources) is separate from the explanation language below,
            // which only chooses Vietnamese or English for meanings and tips in learning content.
            val activity = LocalContext.current.findActivity()
            val appLang = remember(activity) { activity?.let { AppLocale.current(it) } ?: AppLanguage.EN }
            Section(stringResource(R.string.settings_app_lang), stringResource(R.string.settings_app_lang_body)) {
                Segmented(
                    // Language names are shown in their own language so either can always be found.
                    options = listOf(AppLanguage.VI to "Tiếng Việt", AppLanguage.EN to "English"),
                    selected = appLang,
                    onSelect = { lang ->
                        activity?.let { a ->
                            // Re-render home-screen widgets in the new language (outlives the activity).
                            val app = a.applicationContext
                            AppLocale.set(a, lang) // stores the choice first, then applies/recreates
                            (a.application as MamApp).container.appScope.launch { updateStudyWidgets(app) }
                        }
                    },
                )
            }
            Section(stringResource(R.string.settings_explain_lang), stringResource(R.string.settings_explain_lang_body)) {
                Segmented(
                    options = listOf(ExplainLang.VI to "Tiếng Việt", ExplainLang.EN to "English"),
                    selected = s.explainLang,
                    onSelect = vm::setLang,
                )
            }
            Section(stringResource(R.string.settings_accent), null) {
                Segmented(
                    options = listOf(Accent.US to stringResource(R.string.accent_us), Accent.UK to stringResource(R.string.accent_uk)),
                    selected = s.accent,
                    onSelect = vm::setAccent,
                )
            }
            Section(stringResource(R.string.settings_speech_rate, s.speechRate), null) {
                SettingSlider(s.speechRate, 0.5f..1.2f, steps = 6, onCommit = vm::setRate)
            }
            Section(stringResource(R.string.settings_new_per_session), stringResource(R.string.settings_new_per_session_body)) {
                ChoiceChips(LessonViewModel.NEW_PER_SESSION_CHOICES, s.newPerSession, { "$it" }, vm::setNewPerSession)
            }
            Section(stringResource(R.string.settings_review_size), stringResource(R.string.settings_review_size_body)) {
                val all = stringResource(R.string.review_size_all)
                ChoiceChips(ReviewViewModel.SESSION_SIZES, s.reviewSessionSize, { if (it == 0) all else "$it" }, vm::setReviewSize)
            }
            Section(
                stringResource(R.string.settings_retention, (s.desiredRetention * 100).roundToInt()),
                stringResource(R.string.settings_retention_body),
            ) {
                SettingSlider(s.desiredRetention, 0.8f..0.95f, steps = 14, onCommit = vm::setRetention)
            }
            SoundSection(vm)
            Section(stringResource(R.string.settings_theme), null) {
                Segmented(
                    options = listOf(
                        ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                        ThemeMode.LIGHT to stringResource(R.string.theme_light),
                        ThemeMode.DARK to stringResource(R.string.theme_dark),
                    ),
                    selected = s.themeMode,
                    onSelect = vm::setTheme,
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_dynamic_color)) },
                    trailingContent = { Switch(checked = s.dynamicColor, onCheckedChange = vm::setDynamic) },
                )
            }
            DictionaryPackSection(vm)
            MethodsCard()
            LicenseCard()
            Text(
                stringResource(R.string.app_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundSection(vm: SettingsViewModel) {
    val s = LocalSettings.current
    Section(stringResource(R.string.settings_sound), stringResource(R.string.settings_sound_body)) {
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_music)) },
            trailingContent = { Switch(checked = s.musicEnabled, onCheckedChange = vm::setMusic) },
        )
        if (s.musicEnabled) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MusicTrack.entries.forEach { track ->
                    FilterChip(
                        selected = s.musicTrack == track,
                        onClick = { vm.setMusicTrack(track) },
                        label = { Text(stringResource(musicTrackLabel(track))) },
                    )
                }
            }
            Text(
                stringResource(R.string.settings_music_volume, (s.musicVolume * 100).roundToInt()),
                style = MaterialTheme.typography.labelLarge,
            )
            SettingSlider(s.musicVolume, 0.05f..1f, steps = 18, onCommit = vm::setMusicVolume)
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_sfx)) },
            supportingContent = { Text(stringResource(R.string.settings_sfx_body)) },
            trailingContent = { Switch(checked = s.soundEffects, onCheckedChange = vm::setSoundEffects) },
        )
    }
}

fun musicTrackLabel(track: MusicTrack) = when (track) {
    MusicTrack.LOFI -> R.string.music_lofi
    MusicTrack.PIANO -> R.string.music_piano
    MusicTrack.AMBIENT -> R.string.music_ambient
}

@Composable
private fun DictionaryPackSection(vm: SettingsViewModel) {
    val state by vm.pack.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    Section(stringResource(R.string.settings_dictionary), null) {
        when (val s = state) {
            is DictionaryPackManager.State.Ready -> {
                val info = s.info
                Text(
                    stringResource(
                        R.string.settings_dictionary_ready,
                        info.headwords,
                        info.sentences,
                        Formatter.formatShortFileSize(LocalContext.current, info.sizeBytes),
                        info.version,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(stringResource(R.string.settings_dictionary_sources), style = MaterialTheme.typography.labelLarge)
                info.sources.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                OutlinedButton(onClick = { confirm = true }) { Text(stringResource(R.string.settings_dictionary_delete)) }
            }
            is DictionaryPackManager.State.Working -> Text(stringResource(R.string.pack_installing))
            else -> Text(stringResource(R.string.settings_dictionary_missing), style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.settings_dictionary_delete)) },
            text = { Text(stringResource(R.string.settings_dictionary_delete_body)) },
            confirmButton = {
                TextButton(onClick = { confirm = false; vm.deletePack() }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun Section(title: String, body: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        body?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceChips(options: List<Int>, selected: Int, label: (Int) -> String, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { n -> FilterChip(selected = n == selected, onClick = { onSelect(n) }, label = { Text(label(n)) }) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
            ) { Text(label) }
        }
    }
}

/** Slider that writes to DataStore only when the drag ends, not on every frame. */
@Composable
private fun SettingSlider(value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onCommit: (Float) -> Unit) {
    var local by remember(value) { mutableFloatStateOf(value) }
    Slider(
        value = local,
        onValueChange = { local = it },
        onValueChangeFinished = { onCommit(local) },
        valueRange = range,
        steps = steps,
    )
}

@Composable
private fun LicenseCard() {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.settings_license), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.settings_license_body), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { openUrl(context, Uri.parse(SOURCE_URL)) }) {
            Text(stringResource(R.string.settings_license_source))
        }
    }
}

private const val SOURCE_URL = "https://github.com/vuhuusy/mam-english/blob/main/NOTICE.md"

@Composable
private fun MethodsCard() {
    val items = R.array.methods
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.settings_methods), style = MaterialTheme.typography.titleMedium)
            androidx.compose.ui.res.stringArrayResource(items).forEach {
                Text("• $it", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
