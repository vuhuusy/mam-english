package app.mamenglish.ui.account

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mamenglish.R
import app.mamenglish.data.account.SignInException
import app.mamenglish.data.account.SignInFailure
import app.mamenglish.ui.path.LeafShape
import app.mamenglish.ui.theme.MamTheme
import app.mamenglish.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * First screen for a signed-out learner. One action. When Firebase isn't configured the screen
 * says so (and, in debug builds only, offers to continue without an account).
 */
@Composable
fun SignInScreen(
    configured: Boolean,
    allowGuest: Boolean,
    onSignIn: suspend (Activity) -> Unit,
    onGuest: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<SignInFailure?>(null) }

    CenteredPage {
        BrandMark()
        Spacer(Modifier.height(Space.xl))
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(Space.sm))
        Text(
            stringResource(R.string.signin_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.xxl))
        if (configured) {
            Button(
                onClick = {
                    val activity = context.findActivity() ?: return@Button
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            onSignIn(activity)
                        } catch (e: SignInException) {
                            if (e.reason != SignInFailure.Cancelled) error = e.reason
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Icon(Icons.Rounded.AccountCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.padding(start = Space.sm))
                Text(stringResource(R.string.signin_google))
            }
            Spacer(Modifier.height(Space.md))
            Text(
                stringResource(R.string.signin_why),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            error?.let { reason ->
                Spacer(Modifier.height(Space.lg))
                Text(
                    stringResource(
                        when (reason) {
                            SignInFailure.NoGoogleAccount -> R.string.signin_err_no_account
                            SignInFailure.Network -> R.string.signin_err_network
                            else -> R.string.signin_err_generic
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        } else {
            Text(
                stringResource(R.string.signin_not_configured),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            if (allowGuest) {
                Spacer(Modifier.height(Space.lg))
                OutlinedButton(onClick = onGuest) { Text(stringResource(R.string.signin_guest_debug)) }
            }
        }
    }
}

/** Shown while this account's progress is merged in for the first time on this device. */
@Composable
fun RestoreScreen(failed: Boolean, onRetry: () -> Unit, onContinueOffline: () -> Unit) {
    CenteredPage {
        if (!failed) {
            CircularProgressIndicator()
            Spacer(Modifier.height(Space.xl))
            Text(stringResource(R.string.restore_loading), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        } else {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(Space.lg))
            Text(stringResource(R.string.restore_failed_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(Space.sm))
            Text(
                stringResource(R.string.restore_failed_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Space.xl))
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.action_again)) }
            TextButton(onClick = onContinueOffline) { Text(stringResource(R.string.restore_continue_offline)) }
        }
    }
}

@Composable
internal fun CenteredPage(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = Space.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { content() }
        }
    }
}

/** Two leaves on a stem: the sprout from the Home path, as the app's mark. */
@Composable
private fun BrandMark() {
    val g = MamTheme.growth
    Box(Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Box(Modifier.size(40.dp).clip(LeafShape).background(g.leaf))
    }
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
