package app.mamenglish.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mamenglish.R
import app.mamenglish.ui.theme.Feedback

/**
 * One option of a multiple-choice question. Tapping only selects it; the answer is graded when
 * the learner presses [SubmitAnswerButton], so a slip of the finger can be corrected. After
 * grading, the correct option turns green and a wrong pick turns red.
 */
@Composable
fun AnswerOption(
    selected: Boolean,
    answered: Boolean,
    isCorrect: Boolean,
    isChosen: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(
        when {
            answered && isCorrect -> Feedback.correct
            answered && isChosen -> Feedback.wrong
            !answered && selected -> scheme.primary
            else -> scheme.outlineVariant
        },
        label = "optionBorder",
    )
    val thick = (answered && (isCorrect || isChosen)) || (!answered && selected)
    OutlinedCard(
        onClick = onSelect,
        enabled = !answered,
        border = BorderStroke(if (thick) 2.dp else 1.dp, borderColor),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (!answered && selected) scheme.primaryContainer.copy(alpha = 0.55f) else scheme.surface,
            disabledContainerColor = scheme.surface,
            disabledContentColor = scheme.onSurface,
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            },
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            content()
            when {
                answered && isCorrect -> Icon(Icons.Rounded.CheckCircle, null, tint = Feedback.correct)
                answered && isChosen -> Icon(Icons.Rounded.Cancel, null, tint = Feedback.wrong)
                !answered -> Icon(
                    if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) scheme.primary else scheme.outline,
                )
            }
        }
    }
}

/** Grades the selected option. Disabled until something is selected. */
@Composable
fun SubmitAnswerButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, label: Int = R.string.action_check) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(label))
    }
}
