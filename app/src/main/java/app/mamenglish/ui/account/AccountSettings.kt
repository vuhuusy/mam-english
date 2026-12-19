package app.mamenglish.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mamenglish.R
import app.mamenglish.container
import app.mamenglish.data.account.LearnerProfile
import app.mamenglish.data.account.LearningGoal
import app.mamenglish.data.account.ProfileRepository
import app.mamenglish.data.account.Session
import app.mamenglish.data.account.SessionManager
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.ui.onboarding.levelBadge
import app.mamenglish.ui.onboarding.levelName
import app.mamenglish.ui.theme.Space
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock

class AccountViewModel(
    private val session: SessionManager,
    private val profiles: ProfileRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    val sessionState: StateFlow<Session> = session.session
    val profile: StateFlow<LearnerProfile> = profiles.profile.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LearnerProfile())

    suspend fun hasUnsyncedWork() = session.hasUnsyncedWork()

    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }

    fun setGoal(goal: LearningGoal) = viewModelScope.launch { profiles.update(clock.millis()) { it.copy(goal = goal) } }

    fun setMinutes(minutes: Int) = viewModelScope.launch {
        val p = profiles.update(clock.millis()) { it.copy(dailyMinutes = minutes) }
        settings.setNewPerSession(p.newPerSession)
        settings.setReviewSessionSize(p.dailyTarget.coerceIn(10, 80))
    }

    /** Clearing the level sends the app shell back to the placement test; goal and minutes stay. */
    fun retakeTest() = viewModelScope.launch { profiles.update(clock.millis()) { it.copy(level = null) } }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { AccountViewModel(it.session, it.profile, it.settings, it.clock) } }
        }
    }
}

/** Account and learning-plan sections at the top of Settings. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountSettings(onOpenAssessment: () -> Unit = {}, vm: AccountViewModel = viewModel(factory = AccountViewModel.Factory)) {
    val session by vm.sessionState.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var confirmSignOut by remember { mutableStateOf<Boolean?>(null) } // null = closed, value = has unsynced work
    var confirmRetake by remember { mutableStateOf(false) }
    val user = (session as? Session.Ready)?.user

    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        if (user != null) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.fillMaxWidth().padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(user.name ?: stringResource(R.string.account_title), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        user.email?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(stringResource(R.string.account_synced), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(Space.sm))
                    OutlinedButton(onClick = { scope.launch { confirmSignOut = vm.hasUnsyncedWork() } }) {
                        Text(stringResource(R.string.account_sign_out))
                    }
                }
            }
        }

        Column {
            Text(stringResource(R.string.plan_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(Space.xs))
            profile.level?.let { lv ->
                Text(
                    stringResource(R.string.plan_level, levelBadge(lv), stringResource(levelName(lv))),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(Space.sm))
            Text(stringResource(R.string.plan_goal), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                listOf(
                    LearningGoal.COMMUNICATION to R.string.goal_communication,
                    LearningGoal.TRAVEL to R.string.goal_travel,
                    LearningGoal.WORK to R.string.goal_work,
                    LearningGoal.IELTS to R.string.goal_ielts,
                ).forEach { (g, label) ->
                    FilterChip(selected = profile.goal == g, onClick = { vm.setGoal(g) }, label = { Text(stringResource(label)) })
                }
            }
            Spacer(Modifier.height(Space.sm))
            Text(stringResource(R.string.plan_minutes), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                listOf(5, 10, 15, 20).forEach { m ->
                    FilterChip(selected = profile.dailyMinutes == m, onClick = { vm.setMinutes(m) }, label = { Text(stringResource(R.string.onb_minutes_option, m)) })
                }
            }
            if (profile.level != null) TextButton(onClick = onOpenAssessment) { Text(stringResource(R.string.assess_open)) }
            TextButton(onClick = { confirmRetake = true }) { Text(stringResource(R.string.plan_retake)) }
        }
    }

    confirmSignOut?.let { unsynced ->
        AlertDialog(
            onDismissRequest = { confirmSignOut = null },
            title = { Text(stringResource(R.string.account_sign_out_title)) },
            text = { Text(stringResource(if (unsynced) R.string.account_sign_out_unsynced else R.string.account_sign_out_body)) },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = null; vm.signOut() }) { Text(stringResource(R.string.account_sign_out)) }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (confirmRetake) {
        AlertDialog(
            onDismissRequest = { confirmRetake = false },
            title = { Text(stringResource(R.string.plan_retake)) },
            text = { Text(stringResource(R.string.plan_retake_body)) },
            confirmButton = { TextButton(onClick = { confirmRetake = false; vm.retakeTest() }) { Text(stringResource(R.string.onb_test_start)) } },
            dismissButton = { TextButton(onClick = { confirmRetake = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

