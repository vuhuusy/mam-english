package app.mamenglish.ui.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mamenglish.MamApp
import app.mamenglish.R
import app.mamenglish.data.account.LearnerProfile
import app.mamenglish.domain.placement.Assessor
import app.mamenglish.domain.placement.Skill
import app.mamenglish.ui.theme.Space

/** The placement assessment and roadmap, reopened from Settings; recomputed from the saved profile. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssessmentScreen(onBack: () -> Unit) {
    val container = (LocalContext.current.applicationContext as MamApp).container
    val profile by container.profile.profile.collectAsStateWithLifecycle(initialValue = LearnerProfile())
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.assess_screen_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val level = profile.level
            if (level == null) {
                Text(stringResource(R.string.assess_none), Modifier.padding(Space.screen))
                return@Box
            }
            val skills = remember(profile.skillLevels) {
                profile.skillLevels.mapNotNull { (k, v) -> Skill.entries.firstOrNull { it.name == k }?.let { it to v } }.toMap()
            }
            val a = remember(profile) {
                Assessor.assess(level, skills, profile.vocabSize ?: 0, profile.grammarGaps, profile.dailyMinutes, profile.newPerSession)
            }
            val score = if (profile.placementAnswered != null && profile.placementCorrect != null) TestScore(profile.placementCorrect!!, profile.placementAnswered!!) else null
            AssessmentReport(
                a, profile.goal, profile.dailyMinutes, profile.newPerSession, score,
                Modifier.widthIn(max = Space.maxContent).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.screen),
            )
        }
    }
}
